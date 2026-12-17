package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class ThemeMode(val label: String) {
    DARK("Obsidian Dark"),
    LIGHT("Warm Linen"),
    SYSTEM("System");

    companion object {
        fun fromRaw(raw: String?): ThemeMode =
            entries.firstOrNull { it.name == raw } ?: DARK
    }
}

@Keep
@IgnoreExtraProperties
data class YtMusicLink(
    val label: String = "",
    val url: String = ""
) {
    fun toMap(): Map<String, String> = mapOf(
        "label" to label.trim().take(60),
        "url" to url.trim().take(300)
    )
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val userId: String = "",
    val displayName: String? = null,
    val preferredDurationMinutes: Long = 20L,
    val themeMode: String = ThemeMode.DARK.name,
    val keepScreenOn: Boolean = true,
    val autoDoNotDisturb: Boolean = true,
    val autoPauseExternalAudio: Boolean = true,
    val ytMusicLinks: List<YtMusicLink> = emptyList(),
    val chimeEnabled: Boolean = false,
    val chimeMinIntervalMinutes: Long = 20L,
    val chimeMaxIntervalMinutes: Long = 60L,
    val chimeStartHour: Long = 8L,
    val chimeEndHour: Long = 20L,
    val chimeSilentVibration: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedThemeMode(): ThemeMode = ThemeMode.fromRaw(themeMode)

    fun toChimeConfig(): ChimeScheduleConfig = ChimeScheduleConfig(
        enabled = chimeEnabled,
        minIntervalMinutes = chimeMinIntervalMinutes.toInt().coerceIn(5, 240),
        maxIntervalMinutes = chimeMaxIntervalMinutes.toInt().coerceIn(10, 360),
        startHour = chimeStartHour.toInt().coerceIn(0, 22),
        endHour = chimeEndHour.toInt().coerceIn(1, 23),
        silentVibration = chimeSilentVibration
    )
}

@Keep
@IgnoreExtraProperties
data class MeditationSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val durationMinutes: Long = 20L,
    val targetMinutes: Long = 20L,
    val dateKey: String = "",
    val usedYouTubeMusic: Boolean = false,
    val usedDoNotDisturb: Boolean = false,
    @ServerTimestamp val completedAt: Timestamp? = null
)

data class ChimeScheduleConfig(
    val enabled: Boolean = false,
    val minIntervalMinutes: Int = 20,
    val maxIntervalMinutes: Int = 60,
    val startHour: Int = 8,
    val endHour: Int = 20,
    val silentVibration: Boolean = false
)

data class CalendarDayStatus(
    val dateKey: String,
    val shortDayLabel: String,
    val dayOfMonth: Int,
    val practiced: Boolean,
    val isToday: Boolean
)

data class StreakSummary(
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val totalMinutes: Long = 0L,
    val totalSessions: Int = 0,
    val meditatedToday: Boolean = false,
    val recentFourteenDays: List<CalendarDayStatus> = emptyList()
)

object StreakCalculator {
    private fun dateFormatter(): SimpleDateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private fun dayLabelFormatter(): SimpleDateFormat =
        SimpleDateFormat("EEEEE", Locale.getDefault())

    fun todayDateKey(nowMillis: Long = System.currentTimeMillis()): String =
        dateFormatter().format(Date(nowMillis))

    fun compute(
        sessions: List<MeditationSession>,
        nowMillis: Long = System.currentTimeMillis()
    ): StreakSummary {
        val formatter = dateFormatter()
        val dayLabelFmt = dayLabelFormatter()

        val practicedKeys = sessions
            .mapNotNull { it.dateKey.takeIf { key -> key.length == 10 } }
            .toSet()

        val todayCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayKey = formatter.format(todayCal.time)
        val meditatedToday = practicedKeys.contains(todayKey)

        // Current streak: count backwards from today (or yesterday if not yet meditated today)
        var currentStreak = 0
        val cursor = (todayCal.clone() as Calendar)
        if (!meditatedToday) {
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }
        while (practicedKeys.contains(formatter.format(cursor.time))) {
            currentStreak++
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }

        // Longest streak across all distinct sorted date keys
        val sortedDates = practicedKeys.sorted()
        var longestStreak = 0
        var run = 0
        var prevCal: Calendar? = null
        for (key in sortedDates) {
            val parsed = runCatching { formatter.parse(key) }.getOrNull() ?: continue
            val cal = Calendar.getInstance().apply {
                time = parsed
                set(Calendar.HOUR_OF_DAY, 12)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (prevCal == null) {
                run = 1
            } else {
                val expectedNext = (prevCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
                if (formatter.format(expectedNext.time) == key) {
                    run++
                } else {
                    run = 1
                }
            }
            if (run > longestStreak) longestStreak = run
            prevCal = cal
        }

        // Build 14-day rhythm strip ending today
        val recentDays = (13 downTo 0).map { daysAgo ->
            val dayCal = (todayCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, -daysAgo)
            }
            val key = formatter.format(dayCal.time)
            CalendarDayStatus(
                dateKey = key,
                shortDayLabel = dayLabelFmt.format(dayCal.time),
                dayOfMonth = dayCal.get(Calendar.DAY_OF_MONTH),
                practiced = practicedKeys.contains(key),
                isToday = daysAgo == 0
            )
        }

        val totalMinutes = sessions.sumOf { it.durationMinutes }
        return StreakSummary(
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            totalMinutes = totalMinutes,
            totalSessions = sessions.size,
            meditatedToday = meditatedToday,
            recentFourteenDays = recentDays
        )
    }
}
