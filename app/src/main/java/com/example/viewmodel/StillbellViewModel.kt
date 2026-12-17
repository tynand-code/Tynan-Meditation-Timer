package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.ExternalAudioController
import com.example.audio.SingingBowlSynthesizer
import com.example.chime.MindfulChimeScheduler
import com.example.data.ChimeScheduleConfig
import com.example.data.LocalPrefsStore
import com.example.data.MeditationRepository
import com.example.data.MeditationSession
import com.example.data.StreakCalculator
import com.example.data.StreakSummary
import com.example.data.ThemeMode
import com.example.data.UserProfile
import com.example.data.YtMusicLink
import com.example.dnd.DoNotDisturbController
import com.example.service.CompletedSessionEvent
import com.example.service.MeditationTimerBus
import com.example.service.MeditationTimerService
import com.example.service.TimerPhase
import com.example.service.TimerRuntimeState
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

class StillbellViewModel(
    private val appContext: Context,
    private val repository: MeditationRepository,
    private val localPrefsStore: LocalPrefsStore,
    private val dndController: DoNotDisturbController,
    private val currentUserId: String,
    private val displayName: String?
) : ViewModel() {

    val profileState: StateFlow<DataUiState<UserProfile>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, DataUiState<UserProfile>> { profile ->
            val resolved = profile ?: UserProfile(userId = currentUserId, displayName = displayName)
            DataUiState.Success(resolved)
        }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing user profile", rootError)
            emit(DataUiState.Error(rootError.message ?: "Unable to sync preferences"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = DataUiState.Loading
        )

    val sessionsState: StateFlow<DataUiState<List<MeditationSession>>> = repository.observeSessions(currentUserId)
        .map<List<MeditationSession>, DataUiState<List<MeditationSession>>> { DataUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing meditation sessions", rootError)
            emit(DataUiState.Error(rootError.message ?: "Unable to load meditation history"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = DataUiState.Loading
        )

    val streakSummary: StateFlow<StreakSummary> = sessionsState
        .map { state ->
            when (state) {
                is DataUiState.Success -> StreakCalculator.compute(state.data)
                else -> StreakCalculator.compute(emptyList())
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = StreakCalculator.compute(emptyList())
        )

    val timerState: StateFlow<TimerRuntimeState> = MeditationTimerBus.state

    val nextChimeEpochMillis: StateFlow<Long> = localPrefsStore.nextChimeEpochMillis
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = 0L
        )

    private val _selectedMinutes = MutableStateFlow(20)
    val selectedMinutes: StateFlow<Int> = _selectedMinutes.asStateFlow()

    private val _dndAccessGranted = MutableStateFlow(dndController.isAccessGranted())
    val dndAccessGranted: StateFlow<Boolean> = _dndAccessGranted.asStateFlow()

    private val _ytMusicLaunchedForNextSession = MutableStateFlow(false)
    val ytMusicLaunchedForNextSession: StateFlow<Boolean> = _ytMusicLaunchedForNextSession.asStateFlow()

    private val _completedBanner = MutableStateFlow<CompletedSessionEvent?>(null)
    val completedBanner: StateFlow<CompletedSessionEvent?> = _completedBanner.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var hasSyncedInitialDuration = false
    private var lastScheduledConfig: ChimeScheduleConfig? = null

    init {
        viewModelScope.launch {
            val initResult = repository.ensureUserProfile(currentUserId, displayName)
            if (initResult.isFailure) {
                _snackbarMessage.value = "Could not initialize cloud profile. Check connection."
            }
        }

        // Sync initial duration & cloud chime schedule to local scheduler
        viewModelScope.launch {
            profileState.collect { state ->
                if (state is DataUiState.Success) {
                    val profile = state.data
                    if (!hasSyncedInitialDuration) {
                        hasSyncedInitialDuration = true
                        val preferred = profile.preferredDurationMinutes.toInt().coerceIn(1, 240)
                        _selectedMinutes.value = preferred
                        if (!timerState.value.isSessionActive) {
                            MeditationTimerBus.resetToIdle(preferred)
                        }
                    }
                    val cloudChime = profile.toChimeConfig()
                    if (cloudChime != lastScheduledConfig) {
                        lastScheduledConfig = cloudChime
                        val localConfig = localPrefsStore.getChimeConfig()
                        if (localConfig != cloudChime) {
                            MindfulChimeScheduler.syncAndSchedule(appContext, cloudChime)
                        }
                    }
                }
            }
        }

        // Observe timer completion events from foreground service
        viewModelScope.launch {
            MeditationTimerBus.completionEvent.collect { event ->
                if (event != null) {
                    _completedBanner.value = event
                    _ytMusicLaunchedForNextSession.value = false
                    if (!event.recordedInService) {
                        val saveResult = repository.recordSession(
                            userId = currentUserId,
                            durationMinutes = event.durationMinutes,
                            targetMinutes = event.targetMinutes,
                            dateKey = event.dateKey,
                            usedYouTubeMusic = event.usedYouTubeMusic,
                            usedDoNotDisturb = event.usedDoNotDisturb
                        )
                        if (saveResult.isFailure) {
                            _snackbarMessage.value = "Session finished, but cloud sync failed."
                        }
                    }
                    MeditationTimerBus.consumeCompletion(event.eventId)
                }
            }
        }
    }

    fun refreshDndAccessStatus() {
        _dndAccessGranted.value = dndController.isAccessGranted()
    }

    fun openDndSettings(context: Context) {
        dndController.openDndAccessSettings(context)
    }

    fun selectDuration(minutes: Int) {
        val clamped = minutes.coerceIn(1, 240)
        _selectedMinutes.value = clamped
        if (!timerState.value.isSessionActive) {
            MeditationTimerBus.resetToIdle(clamped)
        }
        updateProfileFields(mapOf("preferredDurationMinutes" to clamped.toLong()))
    }

    fun setThemeMode(mode: ThemeMode) {
        updateProfileFields(mapOf("themeMode" to mode.name))
    }

    fun setKeepScreenOn(enabled: Boolean) {
        updateProfileFields(mapOf("keepScreenOn" to enabled))
    }

    fun setAutoDoNotDisturb(enabled: Boolean) {
        updateProfileFields(mapOf("autoDoNotDisturb" to enabled))
    }

    fun setAutoPauseExternalAudio(enabled: Boolean) {
        updateProfileFields(mapOf("autoPauseExternalAudio" to enabled))
    }

    fun launchYouTubeMusic(context: Context, playlistUrl: String? = null) {
        val launched = ExternalAudioController.launchYouTubeMusic(context, playlistUrl)
        if (launched) {
            _ytMusicLaunchedForNextSession.value = true
            if (timerState.value.isSessionActive) {
                MeditationTimerService.sendAction(appContext, MeditationTimerService.ACTION_MARK_YT_MUSIC_USED)
            }
        } else {
            _snackbarMessage.value = "YouTube Music could not be opened on this device."
        }
    }

    fun addYouTubeMusicLink(label: String, rawUrl: String) {
        val cleanLabel = label.trim().take(60)
        val cleanUrl = rawUrl.trim().take(300)
        if (cleanLabel.isEmpty()) {
            _snackbarMessage.value = "Please enter a label for this playlist."
            return
        }
        if (!cleanUrl.startsWith("https://") && !cleanUrl.startsWith("http://")) {
            _snackbarMessage.value = "Link must start with https://"
            return
        }
        val currentLinks = currentProfile().ytMusicLinks
        if (currentLinks.size >= 10) {
            _snackbarMessage.value = "You can save up to 10 YouTube Music links."
            return
        }
        val updated = (currentLinks + YtMusicLink(label = cleanLabel, url = cleanUrl))
            .map { it.toMap() }
        updateProfileFields(mapOf("ytMusicLinks" to updated))
    }

    fun removeYouTubeMusicLink(index: Int) {
        val currentLinks = currentProfile().ytMusicLinks
        if (index !in currentLinks.indices) return
        val updated = currentLinks.filterIndexed { i, _ -> i != index }.map { it.toMap() }
        updateProfileFields(mapOf("ytMusicLinks" to updated))
    }

    fun startMeditation(useDnd: Boolean) {
        val profile = currentProfile()
        val minutes = _selectedMinutes.value.coerceIn(1, 240)
        MeditationTimerService.start(
            context = appContext,
            durationMinutes = minutes,
            autoPauseAudio = profile.autoPauseExternalAudio,
            autoDoNotDisturb = useDnd,
            usedYouTubeMusic = _ytMusicLaunchedForNextSession.value
        )
    }

    fun pauseMeditation() {
        MeditationTimerService.sendAction(appContext, MeditationTimerService.ACTION_PAUSE)
    }

    fun resumeMeditation() {
        MeditationTimerService.sendAction(appContext, MeditationTimerService.ACTION_RESUME)
    }

    fun stopMeditationEarly() {
        _ytMusicLaunchedForNextSession.value = false
        MeditationTimerService.sendAction(appContext, MeditationTimerService.ACTION_STOP)
    }

    fun dismissCompletedBanner() {
        _completedBanner.value = null
        if (timerState.value.phase == TimerPhase.COMPLETED) {
            MeditationTimerBus.resetToIdle(_selectedMinutes.value)
        }
    }

    fun previewSingingBowl() {
        SingingBowlSynthesizer.playOpeningBowl()
    }

    fun previewDaytimeChime(silentVibration: Boolean) {
        if (silentVibration) {
            SingingBowlSynthesizer.triggerMindfulVibration(appContext)
        } else {
            SingingBowlSynthesizer.playMindfulChime()
        }
    }

    fun updateChimeSchedule(config: ChimeScheduleConfig) {
        val safeMin = config.minIntervalMinutes.coerceIn(5, 240)
        val safeMax = config.maxIntervalMinutes.coerceIn(safeMin.coerceAtLeast(10), 360)
        val safeStart = config.startHour.coerceIn(0, 22)
        val safeEnd = config.endHour.coerceIn(safeStart + 1, 23)

        val normalized = ChimeScheduleConfig(
            enabled = config.enabled,
            minIntervalMinutes = safeMin,
            maxIntervalMinutes = safeMax,
            startHour = safeStart,
            endHour = safeEnd,
            silentVibration = config.silentVibration
        )
        lastScheduledConfig = normalized

        viewModelScope.launch {
            MindfulChimeScheduler.syncAndSchedule(appContext, normalized)
            val result = repository.updatePreferences(
                currentUserId,
                mapOf(
                    "chimeEnabled" to normalized.enabled,
                    "chimeMinIntervalMinutes" to normalized.minIntervalMinutes.toLong(),
                    "chimeMaxIntervalMinutes" to normalized.maxIntervalMinutes.toLong(),
                    "chimeStartHour" to normalized.startHour.toLong(),
                    "chimeEndHour" to normalized.endHour.toLong(),
                    "chimeSilentVibration" to normalized.silentVibration
                )
            )
            if (result.isFailure) {
                _snackbarMessage.value = "Saved chime schedule locally; cloud sync will retry."
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            val result = repository.deleteSession(currentUserId, sessionId)
            if (result.isFailure) {
                _snackbarMessage.value = "Could not delete session."
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    private fun currentProfile(): UserProfile {
        return (profileState.value as? DataUiState.Success)?.data
            ?: UserProfile(userId = currentUserId, displayName = displayName)
    }

    private fun updateProfileFields(fields: Map<String, Any>) {
        viewModelScope.launch {
            val result = repository.updatePreferences(currentUserId, fields)
            if (result.isFailure) {
                _snackbarMessage.value = "Could not save change to cloud."
            }
        }
    }

    private companion object {
        const val TAG = "StillbellVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
