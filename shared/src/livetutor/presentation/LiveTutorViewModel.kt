package de.franzsw.ststutor.livetutor.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.franzsw.ststutor.livetutor.domain.AudioPermissionState
import de.franzsw.ststutor.livetutor.domain.TutorConnectionState
import de.franzsw.ststutor.livetutor.domain.TutorSessionController
import de.franzsw.ststutor.livetutor.domain.TutorSessionSettings
import de.franzsw.ststutor.livetutor.domain.TutorSessionUiState
import de.franzsw.ststutor.livetutor.domain.TutorSettingsPort
import de.franzsw.ststutor.livetutor.domain.TutorUsagePort
import de.franzsw.ststutor.livetutor.domain.VocabularyActivityNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Duration.Companion.milliseconds

class LiveTutorViewModel(
    private val sessionController: TutorSessionController,
    private val settingsPort: TutorSettingsPort,
    private val usagePort: TutorUsagePort? = null,
    private val bannerAutoDismissDelayMs: Long = DEFAULT_BANNER_AUTO_DISMISS_DELAY_MS,
) : ViewModel() {

    private data class PermissionBannerState(
        val errorMessage: String? = null,
        val isPermanentlyDenied: Boolean = false,
    )

    private val dismissedIssueIds = MutableStateFlow<Set<String>>(emptySet())
    private val activeVocabularyBanner = MutableStateFlow<VocabularyActivityNotification?>(null)
    private val permissionState = MutableStateFlow(PermissionBannerState())

    private var bannerDismissJob: Job? = null
    private var lastSeenNotificationId: String? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val settingsWithDailyUsage = settingsPort.observeSettings()
        .flatMapLatest { settings ->
            val usageFlow = usagePort?.observeDailyUsageSeconds(settings.modelName) ?: flowOf(0L)
            usageFlow.map { dailySeconds -> settings to dailySeconds }
        }

    val uiState: StateFlow<LiveTutorUiState> = combine(
        sessionController.uiState,
        settingsWithDailyUsage,
        dismissedIssueIds,
        activeVocabularyBanner,
        permissionState,
    ) { sessionState, (settings, dailySeconds), dismissedIds, banner, permission ->
        val isConfigured = settings.isConfiguredForSession()
        val visibleIssues = sessionState.minorIssues
            .filterNot { it.id in dismissedIds }
            .asReversed()

        LiveTutorUiState(
            targetLanguage = settings.targetLanguage,
            userLanguage = settings.userLanguage,
            cefrLevelCode = settings.cefrLevelCode,
            modelName = settings.modelName,
            dailyUsageSeconds = dailySeconds,
            isConfigured = isConfigured,
            includeVocabularyInSession = settings.includeVocabularyInSession,
            connectionState = sessionState.connectionState,
            voiceVisualState = mapVoiceVisualState(sessionState),
            isMuted = sessionState.isMuted,
            isAssistantSpeaking = sessionState.isAssistantSpeaking,
            isUserSpeaking = sessionState.isUserSpeaking,
            visibleMinorIssues = visibleIssues,
            activeVocabularyBanner = banner,
            errorMessage = sessionState.errorMessage,
            permissionErrorMessage = permission.errorMessage,
            isPermissionPermanentlyDenied = permission.isPermanentlyDenied,
            sessionStartedAtEpochMs = sessionState.sessionStartedAtEpochMs,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LiveTutorUiState(),
    )

    init {
        viewModelScope.launch {
            sessionController.uiState
                .map { it.vocabularyNotifications }
                .distinctUntilChanged()
                .collect { notifications ->
                    val latest = notifications.lastOrNull()
                    if (latest == null) {
                        bannerDismissJob?.cancel()
                        lastSeenNotificationId = null
                        activeVocabularyBanner.value = null
                    } else if (latest.id != lastSeenNotificationId) {
                        lastSeenNotificationId = latest.id
                        activeVocabularyBanner.value = latest
                        bannerDismissJob?.cancel()
                        bannerDismissJob = viewModelScope.launch {
                            delay(bannerAutoDismissDelayMs.milliseconds)
                            activeVocabularyBanner.value = null
                        }
                    }
                }
        }
    }

    fun onAction(action: LiveTutorAction) {
        when (action) {
            is LiveTutorAction.StartSession,
            is LiveTutorAction.RetrySession,
            -> {
                permissionState.value = PermissionBannerState()
                dismissedIssueIds.value = emptySet()
                viewModelScope.launch {
                    sessionController.start()
                }
            }

            is LiveTutorAction.EndSession -> {
                viewModelScope.launch {
                    sessionController.stop()
                }
            }

            is LiveTutorAction.ToggleMute -> {
                sessionController.toggleMute()
            }

            is LiveTutorAction.InterruptAssistant -> {
                viewModelScope.launch {
                    sessionController.interruptAssistant()
                }
            }

            is LiveTutorAction.DismissMinorIssue -> {
                dismissedIssueIds.update { it + action.issueId }
            }

            is LiveTutorAction.DismissVocabularyBanner -> {
                bannerDismissJob?.cancel()
                activeVocabularyBanner.value = null
            }

            is LiveTutorAction.AudioPermissionResult -> {
                when (action.permissionState) {
                    AudioPermissionState.Granted -> {
                        permissionState.value = PermissionBannerState()
                        dismissedIssueIds.value = emptySet()
                        viewModelScope.launch {
                            sessionController.start()
                        }
                    }

                    AudioPermissionState.Denied -> {
                        permissionState.value = PermissionBannerState(
                            errorMessage = "Microphone permission is required to start a voice tutoring session.",
                            isPermanentlyDenied = false,
                        )
                    }

                    AudioPermissionState.PermanentlyDenied -> {
                        permissionState.value = PermissionBannerState(
                            errorMessage = "Microphone permission is permanently denied. Please enable it in Android app settings.",
                            isPermanentlyDenied = true,
                        )
                    }
                }
            }

            is LiveTutorAction.ClearPermissionError -> {
                permissionState.value = PermissionBannerState()
            }

            is LiveTutorAction.SetIncludeVocabularyInSession -> {
                viewModelScope.launch {
                    settingsPort.updateIncludeVocabularyInSession(action.enabled)
                }
            }
        }
    }

    fun onScreenDisposed() {
        stopSessionIfActive()
    }

    fun onAppStopped() {
        stopSessionIfActive()
    }

    override fun onCleared() {
        if (isSessionActive()) {
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                withContext(NonCancellable) {
                    sessionController.stop()
                }
            }
        }
        super.onCleared()
    }

    private fun stopSessionIfActive() {
        if (!isSessionActive()) return
        viewModelScope.launch {
            withContext(NonCancellable) {
                sessionController.stop()
            }
        }
    }

    private fun isSessionActive(): Boolean {
        val state = sessionController.uiState.value.connectionState
        return state == TutorConnectionState.CONNECTING || state == TutorConnectionState.CONNECTED
    }

    private fun TutorSessionSettings.isConfiguredForSession(): Boolean =
        targetLanguage.isNotBlank() &&
            userLanguage.isNotBlank() &&
            cefrLevelCode.isNotBlank() &&
            providerId.isNotBlank() &&
            modelName.isNotBlank() &&
            !apiKey.isNullOrBlank()

    private fun mapVoiceVisualState(sessionState: TutorSessionUiState): VoiceVisualState = when {
        sessionState.connectionState == TutorConnectionState.ERROR -> VoiceVisualState.Error
        sessionState.connectionState == TutorConnectionState.DISCONNECTED &&
            !sessionState.errorMessage.isNullOrBlank() -> VoiceVisualState.Error
        sessionState.connectionState == TutorConnectionState.CONNECTING -> VoiceVisualState.Connecting
        sessionState.connectionState == TutorConnectionState.CONNECTED -> when {
            sessionState.isUserSpeaking -> VoiceVisualState.UserSpeaking
            sessionState.isAssistantSpeaking -> VoiceVisualState.TutorSpeaking
            else -> VoiceVisualState.Listening
        }
        else -> VoiceVisualState.Idle
    }

    companion object {
        const val DEFAULT_BANNER_AUTO_DISMISS_DELAY_MS = 3_500L
    }
}
