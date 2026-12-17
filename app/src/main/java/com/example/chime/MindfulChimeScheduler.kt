package com.example.chime

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.ChimeScheduleConfig
import com.example.data.LocalPrefsStore
import java.util.Calendar
import kotlin.random.Random

object MindfulChimeScheduler {
    private const val TAG = "ChimeScheduler"
    private const val REQUEST_CODE = 7721

    suspend fun syncAndSchedule(context: Context, config: ChimeScheduleConfig) {
        val prefs = LocalPrefsStore(context)
        prefs.saveChimeConfig(config)
        if (!config.enabled) {
            cancel(context)
            return
        }
        scheduleNext(context, config)
    }

    suspend fun scheduleNext(
        context: Context,
        config: ChimeScheduleConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        if (!config.enabled) {
            cancel(context)
            return 0L
        }

        val nextMillis = computeNextChimeEpochMillis(config, nowMillis)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pendingIntent = buildPendingIntent(context)

        if (alarmManager != null) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        nextMillis,
                        pendingIntent
                    )
                } else {
                    alarmManager.set(AlarmManager.RTC_WAKEUP, nextMillis, pendingIntent)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to schedule random mindful chime alarm", e)
            }
        }

        LocalPrefsStore(context).saveNextChimeEpochMillis(nextMillis)
        return nextMillis
    }

    suspend fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val pendingIntent = buildPendingIntent(context)
        alarmManager?.cancel(pendingIntent)
        LocalPrefsStore(context).saveNextChimeEpochMillis(0L)
    }

    fun isWithinDaytimeWindow(
        config: ChimeScheduleConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return hour in config.startHour until config.endHour
    }

    /**
     * Picks a random timestamp within [minIntervalMinutes, maxIntervalMinutes] from now,
     * constrained strictly inside [startHour:00, endHour:00] local daytime hours.
     */
    fun computeNextChimeEpochMillis(
        config: ChimeScheduleConfig,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val minMin = config.minIntervalMinutes.coerceIn(5, 240)
        val maxMin = config.maxIntervalMinutes.coerceIn(minMin, 360)
        val startHour = config.startHour.coerceIn(0, 22)
        val endHour = config.endHour.coerceIn(startHour + 1, 23)

        val randomDelayMinutes = if (maxMin == minMin) {
            minMin
        } else {
            Random.nextInt(minMin, maxMin + 1)
        }
        val randomJitterSeconds = Random.nextInt(0, 60)
        val delayMillis = randomDelayMinutes * 60_000L + randomJitterSeconds * 1_000L

        val candidate = Calendar.getInstance().apply {
            timeInMillis = nowMillis + delayMillis
        }

        val windowStartToday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, startHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val windowEndToday = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, endHour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val windowSpanMinutes = ((endHour - startHour) * 60).coerceAtLeast(15)
        val cappedOffsetMinutes = randomDelayMinutes.coerceAtMost((windowSpanMinutes - 5).coerceAtLeast(5))

        return when {
            candidate.before(windowStartToday) -> {
                windowStartToday.timeInMillis + cappedOffsetMinutes * 60_000L
            }
            !candidate.before(windowEndToday) -> {
                val tomorrowStart = (windowStartToday.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
                tomorrowStart.timeInMillis + cappedOffsetMinutes * 60_000L
            }
            else -> candidate.timeInMillis
        }
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, MindfulChimeReceiver::class.java)
        return PendingIntent.getBroadcast(
            context.applicationContext,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
