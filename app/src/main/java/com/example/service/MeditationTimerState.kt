package com.example.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

enum class TimerPhase {
    IDLE,
    RUNNING,
    PAUSED,
    COMPLETED
}

data class TimerRuntimeState(
    val phase: TimerPhase = TimerPhase.IDLE,
    val totalMillis: Long = 20L * 60_000L,
    val remainingMillis: Long = 20L * 60_000L,
    val targetMinutes: Int = 20,
    val dndActive: Boolean = false,
    val usedYouTubeMusic: Boolean = false,
    val autoPauseExternalAudio: Boolean = true
) {
    val progress: Float
        get() = if (totalMillis <= 0L) 0f
        else (1f - (remainingMillis.toFloat() / totalMillis.toFloat())).coerceIn(0f, 1f)

    val isSessionActive: Boolean
        get() = phase == TimerPhase.RUNNING || phase == TimerPhase.PAUSED
}

data class CompletedSessionEvent(
    val eventId: Long,
    val durationMinutes: Int,
    val targetMinutes: Int,
    val dateKey: String,
    val usedYouTubeMusic: Boolean,
    val usedDoNotDisturb: Boolean,
    val recordedInService: Boolean
)

object MeditationTimerBus {
    private val eventIdGen = AtomicLong(1L)

    private val _state = MutableStateFlow(TimerRuntimeState())
    val state: StateFlow<TimerRuntimeState> = _state.asStateFlow()

    private val _completionEvent = MutableStateFlow<CompletedSessionEvent?>(null)
    val completionEvent: StateFlow<CompletedSessionEvent?> = _completionEvent.asStateFlow()

    fun updateState(transform: (TimerRuntimeState) -> TimerRuntimeState) {
        _state.update(transform)
    }

    fun emitCompletion(
        durationMinutes: Int,
        targetMinutes: Int,
        dateKey: String,
        usedYouTubeMusic: Boolean,
        usedDoNotDisturb: Boolean,
        recordedInService: Boolean
    ) {
        _completionEvent.value = CompletedSessionEvent(
            eventId = eventIdGen.getAndIncrement(),
            durationMinutes = durationMinutes,
            targetMinutes = targetMinutes,
            dateKey = dateKey,
            usedYouTubeMusic = usedYouTubeMusic,
            usedDoNotDisturb = usedDoNotDisturb,
            recordedInService = recordedInService
        )
    }

    fun consumeCompletion(eventId: Long) {
        if (_completionEvent.value?.eventId == eventId) {
            _completionEvent.value = null
        }
    }

    fun resetToIdle(selectedMinutes: Int) {
        val total = selectedMinutes.coerceIn(1, 240) * 60_000L
        _state.value = TimerRuntimeState(
            phase = TimerPhase.IDLE,
            totalMillis = total,
            remainingMillis = total,
            targetMinutes = selectedMinutes
        )
    }
}
