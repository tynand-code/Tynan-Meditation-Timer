package com.example.chime

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.audio.SingingBowlSynthesizer
import com.example.data.LocalPrefsStore
import com.example.service.MeditationTimerBus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MindfulChimeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val config = LocalPrefsStore(appContext).getChimeConfig()
                if (!config.enabled) return@launch

                // Do not interrupt an active meditation sit; simply roll the next daytime chime
                val timerActive = MeditationTimerBus.state.value.isSessionActive
                if (!timerActive && MindfulChimeScheduler.isWithinDaytimeWindow(config)) {
                    postMindfulNotification(appContext)
                    if (config.silentVibration) {
                        SingingBowlSynthesizer.triggerMindfulVibration(appContext)
                    } else {
                        SingingBowlSynthesizer.playMindfulChimeBlocking()
                    }
                }

                // Immediately roll and schedule the next randomized daytime chime
                MindfulChimeScheduler.scheduleNext(appContext, config)
            } catch (e: Exception) {
                Log.w(TAG, "Error handling mindful chime alarm", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun postMindfulNotification(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHIME_CHANNEL_ID,
                context.getString(R.string.notif_chime_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_chime_channel_desc)
                setSound(null, null) // Singing bowl / tactile pattern is delivered directly
                enableVibration(false)
            }
            nm.createNotificationChannel(channel)
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            context,
            7722,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHIME_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(context.getString(R.string.notif_chime_title))
            .setContentText(context.getString(R.string.notif_chime_body))
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(context.getString(R.string.notif_chime_body))
            )
            .setAutoCancel(true)
            .setSilent(true)
            .setContentIntent(contentPending)
            .build()

        nm.notify(CHIME_NOTIFICATION_ID, notification)
    }

    private companion object {
        const val TAG = "MindfulChimeRcv"
        const val CHIME_CHANNEL_ID = "stillbell_mindful_chimes"
        const val CHIME_NOTIFICATION_ID = 4202
    }
}
