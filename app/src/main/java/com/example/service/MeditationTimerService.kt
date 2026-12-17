package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.ExternalAudioController
import com.example.audio.SingingBowlSynthesizer
import com.example.data.MeditationRepository
import com.example.data.StreakCalculator
import com.example.dnd.DoNotDisturbController
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil

class MeditationTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    private lateinit var dndController: DoNotDisturbController
    private var targetMinutes: Int = 20
    private var totalMillis: Long = 20L * 60_000L
    private var remainingMillis: Long = 20L * 60_000L
    private var endElapsedRealtime: Long = 0L
    private var autoPauseExternalAudio: Boolean = true
    private var autoDoNotDisturb: Boolean = true
    private var dndActive: Boolean = false
    private var usedYouTubeMusic: Boolean = false
    private var lastNotifiedMinute: Int = -1

    override fun onCreate() {
        super.onCreate()
        dndController = DoNotDisturbController(applicationContext)
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                targetMinutes = intent.getIntExtra(EXTRA_DURATION_MINUTES, 20).coerceIn(1, 240)
                totalMillis = targetMinutes * 60_000L
                remainingMillis = totalMillis
                autoPauseExternalAudio = intent.getBooleanExtra(EXTRA_AUTO_PAUSE_AUDIO, true)
                autoDoNotDisturb = intent.getBooleanExtra(EXTRA_AUTO_DND, true)
                usedYouTubeMusic = intent.getBooleanExtra(EXTRA_USED_YT_MUSIC, false)
                startMeditationSession()
            }
            ACTION_PAUSE -> pauseSession()
            ACTION_RESUME -> resumeSession()
            ACTION_MARK_YT_MUSIC_USED -> {
                usedYouTubeMusic = true
                MeditationTimerBus.updateState { it.copy(usedYouTubeMusic = true) }
            }
            ACTION_STOP -> stopSessionEarly()
        }
        return START_NOT_STICKY
    }

    private fun startMeditationSession() {
        tickJob?.cancel()
        lastNotifiedMinute = -1

        val initialNotification = buildNotification(
            remainingMs = remainingMillis,
            paused = false
        )
        startForegroundSafely(initialNotification)

        serviceScope.launch {
            dndActive = if (autoDoNotDisturb) {
                dndController.enableForMeditation()
            } else {
                false
            }
            SingingBowlSynthesizer.playOpeningBowl()
            endElapsedRealtime = SystemClock.elapsedRealtime() + remainingMillis

            MeditationTimerBus.updateState {
                TimerRuntimeState(
                    phase = TimerPhase.RUNNING,
                    totalMillis = totalMillis,
                    remainingMillis = remainingMillis,
                    targetMinutes = targetMinutes,
                    dndActive = dndActive,
                    usedYouTubeMusic = usedYouTubeMusic,
                    autoPauseExternalAudio = autoPauseExternalAudio
                )
            }
            launchTickLoop()
        }
    }

    private fun pauseSession() {
        if (MeditationTimerBus.state.value.phase != TimerPhase.RUNNING) return
        tickJob?.cancel()
        remainingMillis = (endElapsedRealtime - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        MeditationTimerBus.updateState {
            it.copy(phase = TimerPhase.PAUSED, remainingMillis = remainingMillis)
        }
        updateNotification(remainingMillis, paused = true)
    }

    private fun resumeSession() {
        if (MeditationTimerBus.state.value.phase != TimerPhase.PAUSED) return
        endElapsedRealtime = SystemClock.elapsedRealtime() + remainingMillis
        MeditationTimerBus.updateState {
            it.copy(phase = TimerPhase.RUNNING, remainingMillis = remainingMillis)
        }
        updateNotification(remainingMillis, paused = false)
        launchTickLoop()
    }

    private fun stopSessionEarly() {
        tickJob?.cancel()
        serviceScope.launch {
            withContext(NonCancellable) {
                dndController.restoreAfterMeditation()
            }
            MeditationTimerBus.resetToIdle(targetMinutes)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun launchTickLoop() {
        tickJob?.cancel()
        tickJob = serviceScope.launch {
            while (isActive) {
                val left = (endElapsedRealtime - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                remainingMillis = left
                MeditationTimerBus.updateState {
                    it.copy(remainingMillis = left)
                }

                val minutesRemaining = ceil(left / 60_000.0).toInt()
                if (minutesRemaining != lastNotifiedMinute) {
                    lastNotifiedMinute = minutesRemaining
                    updateNotification(left, paused = false)
                }

                if (left <= 0L) {
                    handleSessionCompleted()
                    break
                }
                delay(250L)
            }
        }
    }

    private suspend fun handleSessionCompleted() {
        withContext(NonCancellable) {
            if (autoPauseExternalAudio) {
                ExternalAudioController.pauseExternalMusic(applicationContext)
            }
            SingingBowlSynthesizer.playClosingCadence()
            dndController.restoreAfterMeditation()

            val dateKey = StreakCalculator.todayDateKey()
            val uid = Firebase.auth.currentUser?.uid
            var recorded = false
            if (!uid.isNullOrBlank()) {
                val repo = MeditationRepository(applicationContext)
                val result = repo.recordSession(
                    userId = uid,
                    durationMinutes = targetMinutes,
                    targetMinutes = targetMinutes,
                    dateKey = dateKey,
                    usedYouTubeMusic = usedYouTubeMusic,
                    usedDoNotDisturb = dndActive
                )
                recorded = result.isSuccess
            }

            MeditationTimerBus.updateState {
                it.copy(
                    phase = TimerPhase.COMPLETED,
                    remainingMillis = 0L,
                    dndActive = false
                )
            }
            MeditationTimerBus.emitCompletion(
                durationMinutes = targetMinutes,
                targetMinutes = targetMinutes,
                dateKey = dateKey,
                usedYouTubeMusic = usedYouTubeMusic,
                usedDoNotDisturb = dndActive,
                recordedInService = recorded
            )

            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    override fun onDestroy() {
        tickJob?.cancel()
        // Best-effort restore of Do Not Disturb if service is torn down unexpectedly
        CoroutineScope(Dispatchers.IO).launch {
            dndController.restoreAfterMeditation()
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startForegroundSafely(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start foreground timer service", e)
        }
    }

    private fun updateNotification(remainingMs: Long, paused: Boolean) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(remainingMs, paused))
    }

    private fun buildNotification(remainingMs: Long, paused: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleActionIntent = Intent(this, MeditationTimerService::class.java).apply {
            action = if (paused) ACTION_RESUME else ACTION_PAUSE
        }
        val togglePending = PendingIntent.getService(
            this,
            1,
            toggleActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopActionIntent = Intent(this, MeditationTimerService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            2,
            stopActionIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val minsLeft = ceil(remainingMs / 60_000.0).toInt().coerceAtLeast(0)
        val statusText = when {
            paused -> "Paused · $minsLeft min left"
            minsLeft <= 1 -> "Less than 1 min left"
            else -> "$minsLeft min left"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(statusText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPending)
            .addAction(
                0,
                if (paused) getString(R.string.timer_resume) else getString(R.string.timer_pause),
                togglePending
            )
            .addAction(0, getString(R.string.timer_end), stopPending)
            .build()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_timer_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_timer_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "MeditationTimerSvc"
        private const val CHANNEL_ID = "stillbell_meditation_timer"
        private const val NOTIFICATION_ID = 4101

        const val ACTION_START = "com.example.action.TIMER_START"
        const val ACTION_PAUSE = "com.example.action.TIMER_PAUSE"
        const val ACTION_RESUME = "com.example.action.TIMER_RESUME"
        const val ACTION_STOP = "com.example.action.TIMER_STOP"
        const val ACTION_MARK_YT_MUSIC_USED = "com.example.action.MARK_YT_MUSIC"

        const val EXTRA_DURATION_MINUTES = "extra_duration_minutes"
        const val EXTRA_AUTO_PAUSE_AUDIO = "extra_auto_pause_audio"
        const val EXTRA_AUTO_DND = "extra_auto_dnd"
        const val EXTRA_USED_YT_MUSIC = "extra_used_yt_music"

        fun start(
            context: Context,
            durationMinutes: Int,
            autoPauseAudio: Boolean,
            autoDoNotDisturb: Boolean,
            usedYouTubeMusic: Boolean
        ) {
            val intent = Intent(context, MeditationTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_DURATION_MINUTES, durationMinutes)
                putExtra(EXTRA_AUTO_PAUSE_AUDIO, autoPauseAudio)
                putExtra(EXTRA_AUTO_DND, autoDoNotDisturb)
                putExtra(EXTRA_USED_YT_MUSIC, usedYouTubeMusic)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun sendAction(context: Context, action: String) {
            val intent = Intent(context, MeditationTimerService::class.java).apply {
                this.action = action
            }
            try {
                context.startService(intent)
            } catch (e: Exception) {
                Log.w(TAG, "Unable to dispatch $action to timer service", e)
            }
        }
    }
}
