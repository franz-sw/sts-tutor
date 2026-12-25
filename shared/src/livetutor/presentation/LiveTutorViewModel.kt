package de.franzsw.ststutor.livetutor.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import de.franzsw.ststutor.livetutor.domain.AudioPermissionState
import de.franzsw.ststutor.livetutor.domain.SessionSummarizer
import de.franzsw.ststutor.livetutor.domain.SessionSummary
import de.franzsw.ststutor.livetutor.domain.SessionSummaryRepository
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
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class LiveTutorViewModel(
    private val sessionController: TutorSessionController,
    private val settingsPort: TutorSettingsPort,
    private val usagePort: TutorUsagePort? = null,
    private val summaryRepository: SessionSummaryRepository? = null,
    private val sessionSummarizer: SessionSummarizer? = null,
    private val bannerAutoDismissDelayMs: Long = DEFAULT_BANNER_AUTO_DISMISS_DELAY_MS,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val idGenerator: () -> String = { generateId() },
) : ViewModel() {

    private data class PermissionBannerState(
        val errorMessage: String? = null,
        val isPermanentlyDenied: Boolean = false,
    )

    private data class SummarizationLocalState(
        val isGenerating: Boolean = false,
        val hasSavedCurrentSession: Boolean = false,
        val errorMessage: String? = null,
        val lastSummaryUsage: UsageMetrics? = null,
    )

    private val dismissedIssueIds = MutableStateFlow<Set<String>>(emptySet())
    private val activeVocabularyBanner = MutableStateFlow<VocabularyActivityNotification?>(null)
    private val permissionState = MutableStateFlow(PermissionBannerState())
    private val summarizationState = MutableStateFlow(SummarizationLocalState())
    private val selectedPreviousSummary = MutableStateFlow<SessionSummary?>(null)
    private val isPreviousSessionSheetVisible = MutableStateFlow(false)

    private var bannerDismissJob: Job? = null
    private var lastSeenNotificationId: String? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val settingsWithDailyUsage = settingsPort.observeSettings()
        .flatMapLatest { settings ->
            val usageFlow = usagePort?.observeDailyUsage(settings.modelName) ?: flowOf(UsageMetrics())
            usageFlow.map { dailyUsage -> settings to dailyUsage }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val savedSummariesFlow = settingsPort.observeSettings()
        .map { it.targetLanguage }
        .distinctUntilChanged()
        .flatMapLatest { targetLanguage ->
            summaryRepository?.observeByTargetLanguage(targetLanguage) ?: flowOf(emptyList())
        }

    private val summaryUiContextFlow = combine(
        summarizationState,
        savedSummariesFlow,
        selectedPreviousSummary,
        isPreviousSessionSheetVisible,
    ) { sumState, savedSummaries, selectedSummary, sheetVisible ->
        SummaryUiContext(
            summarizationState = sumState,
            savedSummaries = savedSummaries,
            selectedPreviousSummary = selectedSummary,
            isPreviousSessionSheetVisible = sheetVisible,
        )
    }

    private data class SummaryUiContext(
        val summarizationState: SummarizationLocalState,
        val savedSummaries: List<SessionSummary>,
        val selectedPreviousSummary: SessionSummary?,
        val isPreviousSessionSheetVisible: Boolean,
    )

    val uiState: StateFlow<LiveTutorUiState> = combine(
        combine(
            sessionController.uiState,
            settingsWithDailyUsage,
            dismissedIssueIds,
            activeVocabularyBanner,
            permissionState,
        ) { sessionState, (settings, dailyUsage), dismissedIds, banner, permission ->
            CoreUiContext(
                sessionState = sessionState,
                settings = settings,
                dailyUsage = dailyUsage,
                dismissedIds = dismissedIds,
                banner = banner,
                permission = permission,
            )
        },
        summaryUiContextFlow,
    ) { core, summaryContext ->
        val sessionState = core.sessionState
        val settings = core.settings
        val isConfigured = settings.isConfiguredForSession()
        val visibleIssues = sessionState.minorIssues
            .filterNot { it.id in core.dismissedIds }
            .asReversed()
        val sumLocal = summaryContext.summarizationState
        val isFinalizingOrGenerating = sessionState.isFinalizingTranscript || sumLocal.isGenerating
        val showSummarize = sessionState.hasEndedSession &&
            !sumLocal.hasSavedCurrentSession &&
            (sessionState.isFinalizingTranscript || sessionState.transcript.isNotEmpty())
        val effectiveSelectedSummary = summaryContext.selectedPreviousSummary
            ?.takeIf { it.targetLanguage == settings.targetLanguage }

        LiveTutorUiState(
            targetLanguage = settings.targetLanguage,
            userLanguage = settings.userLanguage,
            cefrLevelCode = settings.cefrLevelCode,
            modelName = settings.modelName,
            dailyUsageSeconds = core.dailyUsage.seconds,
            dailyUsage = core.dailyUsage,
            liveSessionUsage = sessionState.sessionUsage,
            isConfigured = isConfigured,
            includeVocabularyInSession = settings.includeVocabularyInSession,
            useAdditionalSystemPrompt = settings.useAdditionalSystemPrompt,
            connectionState = sessionState.connectionState,
            voiceVisualState = mapVoiceVisualState(sessionState),
            isMuted = sessionState.isMuted,
            isAssistantSpeaking = sessionState.isAssistantSpeaking,
            isUserSpeaking = sessionState.isUserSpeaking,
            visibleMinorIssues = visibleIssues,
            activeVocabularyBanner = core.banner,
            errorMessage = sessionState.errorMessage,
            permissionErrorMessage = core.permission.errorMessage,
            isPermissionPermanentlyDenied = core.permission.isPermanentlyDenied,
            sessionStartedAtEpochMs = sessionState.sessionStartedAtEpochMs,
            showSummarizeSession = showSummarize,
            isSummarizing = isFinalizingOrGenerating,
            summarizationError = sumLocal.errorMessage,
            lastSummaryUsage = sumLocal.lastSummaryUsage,
            savedSummaries = summaryContext.savedSummaries,
            selectedPreviousSummary = effectiveSelectedSummary,
            isPreviousSessionSheetVisible = summaryContext.isPreviousSessionSheetVisible,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LiveTutorUiState(),
    )

    private data class CoreUiContext(
        val sessionState: TutorSessionUiState,
        val settings: TutorSessionSettings,
        val dailyUsage: UsageMetrics,
        val dismissedIds: Set<String>,
        val banner: VocabularyActivityNotification?,
        val permission: PermissionBannerState,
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
                startSessionWithSelectedContext()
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
                        startSessionWithSelectedContext()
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

            is LiveTutorAction.SetUseAdditionalSystemPrompt -> {
                viewModelScope.launch {
                    settingsPort.updateUseAdditionalSystemPrompt(action.enabled)
                }
            }

            is LiveTutorAction.SummarizeSession -> {
                summarizeCurrentSession()
            }

            is LiveTutorAction.OpenPreviousSessionSheet -> {
                isPreviousSessionSheetVisible.value = true
            }

            is LiveTutorAction.DismissPreviousSessionSheet -> {
                isPreviousSessionSheetVisible.value = false
            }

            is LiveTutorAction.SelectPreviousSummary -> {
                selectedPreviousSummary.value = action.summary
                isPreviousSessionSheetVisible.value = false
            }

            is LiveTutorAction.ClearPreviousSummary -> {
                selectedPreviousSummary.value = null
            }
        }
    }

    private fun startSessionWithSelectedContext() {
        permissionState.value = PermissionBannerState()
        dismissedIssueIds.value = emptySet()
        summarizationState.value = SummarizationLocalState()
        isPreviousSessionSheetVisible.value = false
        viewModelScope.launch {
            val settings = settingsPort.getCurrentSettings()
            val previousSummaryText = selectedPreviousSummary.value
                ?.takeIf { it.targetLanguage == settings.targetLanguage }
                ?.summary
            sessionController.start(previousSessionSummary = previousSummaryText)
        }
    }

    private fun summarizeCurrentSession() {
        val currentSumState = summarizationState.value
        val sessionState = sessionController.uiState.value
        if (currentSumState.isGenerating || sessionState.isFinalizingTranscript) return

        val summarizer = sessionSummarizer ?: return
        val repository = summaryRepository ?: return

        if (sessionState.transcript.isEmpty()) {
            summarizationState.update {
                it.copy(errorMessage = "No conversation transcript available to summarize.")
            }
            return
        }

        summarizationState.update {
            it.copy(isGenerating = true, errorMessage = null)
        }

        viewModelScope.launch {
            val settings = settingsPort.getCurrentSettings()
            val result = summarizer.summarize(
                transcript = sessionState.transcript,
                targetLanguage = settings.targetLanguage,
                providerId = settings.providerId,
                modelName = settings.summarizationModelName,
                apiKey = settings.apiKey.orEmpty(),
                summarizationSystemPrompt = settings.summarizationSystemPrompt,
            )
            result.fold(
                onSuccess = { content ->
                    repository.save(
                        SessionSummary(
                            id = idGenerator(),
                            targetLanguage = settings.targetLanguage,
                            topic = content.topic,
                            summary = content.summary,
                            createdAtEpochMs = nowEpochMs(),
                        ),
                    )
                    summarizationState.value = SummarizationLocalState(
                        isGenerating = false,
                        hasSavedCurrentSession = true,
                        errorMessage = null,
                        lastSummaryUsage = content.usage,
                    )
                },
                onFailure = { error ->
                    summarizationState.update {
                        it.copy(
                            isGenerating = false,
                            errorMessage = error.message ?: "Failed to generate session summary.",
                        )
                    }
                },
            )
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

        @OptIn(ExperimentalUuidApi::class)
        private fun generateId(): String = Uuid.random().toString()
    }
}
