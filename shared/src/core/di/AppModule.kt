package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.chat.di.chatModule
import de.franzsw.ststutor.chat.domain.ChatAudioStorage
import de.franzsw.ststutor.chat.domain.ChatSessionRepository
import de.franzsw.ststutor.chat.domain.ChatSessionVocabulary
import de.franzsw.ststutor.chat.domain.ChatSettings
import de.franzsw.ststutor.chat.domain.ChatSettingsPort
import de.franzsw.ststutor.chat.domain.ChatUsagePort
import de.franzsw.ststutor.chat.domain.ChatVocabularyEntry
import de.franzsw.ststutor.chat.domain.ChatVocabularyPort
import de.franzsw.ststutor.core.pricing.OpenRouterModelCache
import de.franzsw.ststutor.core.pricing.OpenRouterModelCatalogClient
import de.franzsw.ststutor.core.presentation.platform.ToastManager
import de.franzsw.ststutor.core.usage.domain.UsageRepository
import de.franzsw.ststutor.livetutor.di.livetutorModule
import de.franzsw.ststutor.livetutor.domain.SessionSummaryRepository
import de.franzsw.ststutor.livetutor.domain.TutorPracticeOutcome
import de.franzsw.ststutor.livetutor.domain.TutorSessionSettings
import de.franzsw.ststutor.livetutor.domain.TutorSessionVocabulary
import de.franzsw.ststutor.livetutor.domain.TutorSettingsPort
import de.franzsw.ststutor.livetutor.domain.TutorUsagePort
import de.franzsw.ststutor.livetutor.domain.TutorVocabularyEntry
import de.franzsw.ststutor.livetutor.domain.TutorVocabularyPort
import de.franzsw.ststutor.settings.di.settingsModule
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import de.franzsw.ststutor.settings.domain.SettingsRepository
import de.franzsw.ststutor.vocabulary.di.vocabularyModule
import de.franzsw.ststutor.vocabulary.domain.ChatHistoryPort
import de.franzsw.ststutor.vocabulary.domain.ChatHistorySession
import de.franzsw.ststutor.vocabulary.domain.LiveHistoryPort
import de.franzsw.ststutor.vocabulary.domain.LiveHistorySummary
import de.franzsw.ststutor.vocabulary.domain.TargetLanguageProvider
import de.franzsw.ststutor.vocabulary.domain.VocabularyItem
import de.franzsw.ststutor.vocabulary.domain.VocabularyRepository
import de.franzsw.ststutor.vocabulary.domain.VocabularyStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.koin.dsl.module

val appModule = module {
    includes(settingsModule, livetutorModule, chatModule, vocabularyModule)
    single { ToastManager() }
    single {
        OpenRouterModelCatalogClient(
            httpClient = get(),
            cache = getOrNull<OpenRouterModelCache>() ?: de.franzsw.ststutor.core.pricing.InMemoryOpenRouterModelCache(),
        )
    }
    single<ProviderCatalog> {
        RegistryProviderCatalog(
            providerRegistry = get(),
            openRouterCatalogClient = getOrNull(),
            httpClient = getOrNull(),
            credentialStore = getOrNull(),
        )
    }
    single<TargetLanguageProvider> {
        val settingsRepository: SettingsRepository = get()
        object : TargetLanguageProvider {
            override val targetLanguage = settingsRepository.settingsState
                .map { it.settings.targetLanguage }
                .distinctUntilChanged()
        }
    }
    single<TutorSettingsPort> {
        val settingsRepository: SettingsRepository = get()
        val credentialStore: SecureCredentialStore = get()
        object : TutorSettingsPort {
            override suspend fun getCurrentSettings(): TutorSessionSettings {
                val settings = settingsRepository.settingsState.first().settings
                val apiKey = credentialStore.getApiKey(settings.providerId)
                return TutorSessionSettings(
                    targetLanguage = settings.targetLanguage,
                    userLanguage = settings.userLanguage,
                    cefrLevelCode = settings.cefrLevel.code,
                    providerId = settings.providerId,
                    modelName = settings.modelName,
                    apiKey = apiKey,
                    additionalSystemPrompt = settings.additionalSystemPrompt,
                    includeVocabularyInSession = settings.includeVocabularyInSession,
                    useAdditionalSystemPrompt = settings.useAdditionalSystemPrompt,
                    summarizationModelName = settings.summarizationModelName,
                    summarizationSystemPrompt = settings.summarizationSystemPrompt,
                )
            }

            override fun observeSettings(): Flow<TutorSessionSettings> =
                settingsRepository.settingsState
                    .map { state ->
                        val settings = state.settings
                        val apiKey = if (state.hasApiKey) {
                            credentialStore.getApiKey(settings.providerId)
                        } else {
                            null
                        }
                        TutorSessionSettings(
                            targetLanguage = settings.targetLanguage,
                            userLanguage = settings.userLanguage,
                            cefrLevelCode = settings.cefrLevel.code,
                            providerId = settings.providerId,
                            modelName = settings.modelName,
                            apiKey = apiKey,
                            additionalSystemPrompt = settings.additionalSystemPrompt,
                            includeVocabularyInSession = settings.includeVocabularyInSession,
                            useAdditionalSystemPrompt = settings.useAdditionalSystemPrompt,
                            summarizationModelName = settings.summarizationModelName,
                            summarizationSystemPrompt = settings.summarizationSystemPrompt,
                        )
                    }
                    .distinctUntilChanged()

            override suspend fun updateIncludeVocabularyInSession(enabled: Boolean) {
                settingsRepository.updateIncludeVocabularyInSession(enabled)
            }

            override suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean) {
                settingsRepository.updateUseAdditionalSystemPrompt(enabled)
            }
        }
    }
    single<TutorVocabularyPort> {
        val vocabularyRepository: VocabularyRepository = get()
        object : TutorVocabularyPort {
            override suspend fun getSessionVocabulary(targetLanguage: String): TutorSessionVocabulary {
                val sessionVocab = vocabularyRepository.getWordsForSession(targetLanguage = targetLanguage)
                return TutorSessionVocabulary(
                    activeTargeting = sessionVocab.activeTargeting.map { it.toTutorEntry() },
                    maintenanceDue = sessionVocab.maintenanceDue.map { it.toTutorEntry() },
                )
            }

            override suspend fun addUnknownWord(
                term: String,
                targetLanguage: String,
                userLanguage: String,
                explanation: String,
            ): TutorVocabularyEntry =
                vocabularyRepository.addUnknownWord(
                    term = term,
                    targetLanguage = targetLanguage,
                    userLanguage = userLanguage,
                    explanation = explanation,
                ).toTutorEntry()

            override suspend fun recordPracticeByTerm(
                term: String,
                targetLanguage: String,
                contextNote: String?,
            ): TutorPracticeOutcome? {
                val normalized = term.trim().lowercase()
                val existing = vocabularyRepository.observeVocabulary(targetLanguage)
                    .first()
                    .firstOrNull { it.normalizedTerm == normalized }
                    ?: return null
                val updated = vocabularyRepository.recordPractice(
                    vocabularyItemId = existing.id,
                    contextNote = contextNote,
                ) ?: return null
                return TutorPracticeOutcome(
                    term = updated.term,
                    practiceCount = updated.practiceCount,
                    targetCount = TutorVocabularyEntry.DEFAULT_TARGET_COUNT,
                    movedToMaintenance = updated.status == VocabularyStatus.MAINTENANCE,
                )
            }
        }
    }
    single<TutorUsagePort> {
        val usageRepository: UsageRepository = get()
        val settingsRepository: SettingsRepository = get()
        val catalogClient: OpenRouterModelCatalogClient? = getOrNull()
        object : TutorUsagePort {
            override fun observeDailyUsageSeconds(modelName: String): Flow<Long> =
                observeDailyUsage(modelName).map { it.seconds }.distinctUntilChanged()

            override fun observeDailyUsage(modelName: String): Flow<de.franzsw.ststutor.core.usage.domain.UsageMetrics> =
                usageRepository.observeUsage()
                    .map { entries ->
                        entries.firstOrNull {
                            it.category == de.franzsw.ststutor.core.usage.domain.UsageCategory.STS &&
                                it.modelName == modelName
                        }?.daily ?: de.franzsw.ststutor.core.usage.domain.UsageMetrics()
                    }
                    .distinctUntilChanged()

            override suspend fun addUsage(modelName: String, seconds: Long) {
                usageRepository.addUsage(modelName = modelName, seconds = seconds)
            }

            override suspend fun recordStsUsage(
                modelName: String,
                metrics: de.franzsw.ststutor.core.usage.domain.UsageMetrics,
            ) {
                usageRepository.recordUsage(
                    category = de.franzsw.ststutor.core.usage.domain.UsageCategory.STS,
                    modelName = modelName,
                    metrics = metrics,
                )
            }

            override suspend fun computeStsCostUsd(
                providerId: String,
                modelName: String,
                metrics: de.franzsw.ststutor.core.usage.domain.UsageMetrics,
                reportedCostUsd: Double?,
            ): Double? {
                val customPricing = settingsRepository.customModels.first()
                    .firstOrNull {
                        it.providerId == providerId &&
                            it.role == de.franzsw.ststutor.settings.domain.ModelRole.VOICE &&
                            it.id == modelName
                    }?.pricing
                val cachedPricing = catalogClient?.getCachedPricing(modelName)
                return de.franzsw.ststutor.core.pricing.CostCalculator.calculateCostUsd(
                    modelId = modelName,
                    metrics = metrics,
                    reportedCostUsd = reportedCostUsd,
                    customPricing = customPricing,
                    cachedOpenRouterPricing = cachedPricing,
                )
            }
        }
    }
    single<ChatUsagePort> {
        val usageRepository: UsageRepository = get()
        val settingsRepository: SettingsRepository = get()
        val catalogClient: OpenRouterModelCatalogClient? = getOrNull()
        object : ChatUsagePort {
            override fun observeDailyUsage(): Flow<de.franzsw.ststutor.core.usage.domain.UsageMetrics> =
                usageRepository.observeUsage()
                    .map { entries ->
                        entries
                            .filter {
                                it.category == de.franzsw.ststutor.core.usage.domain.UsageCategory.STT ||
                                    it.category == de.franzsw.ststutor.core.usage.domain.UsageCategory.TTS ||
                                    it.category == de.franzsw.ststutor.core.usage.domain.UsageCategory.CHAT_AGENT
                            }
                            .fold(de.franzsw.ststutor.core.usage.domain.UsageMetrics()) { acc, entry ->
                                acc + entry.daily
                            }
                    }
                    .distinctUntilChanged()

            override suspend fun computeAndRecord(
                category: de.franzsw.ststutor.core.usage.domain.UsageCategory,
                providerId: String,
                modelName: String,
                metrics: de.franzsw.ststutor.core.usage.domain.UsageMetrics,
                reportedCostUsd: Double?,
            ): de.franzsw.ststutor.core.usage.domain.UsageMetrics {
                val role = when (category) {
                    de.franzsw.ststutor.core.usage.domain.UsageCategory.STT ->
                        de.franzsw.ststutor.settings.domain.ModelRole.CHAT_STT
                    de.franzsw.ststutor.core.usage.domain.UsageCategory.TTS ->
                        de.franzsw.ststutor.settings.domain.ModelRole.CHAT_TTS
                    else ->
                        de.franzsw.ststutor.settings.domain.ModelRole.CHAT_AGENT
                }
                val customPricing = settingsRepository.customModels.first()
                    .firstOrNull {
                        it.providerId == providerId && it.role == role && it.id == modelName
                    }?.pricing
                val cachedPricing = catalogClient?.getCachedPricing(modelName)
                val costUsd = de.franzsw.ststutor.core.pricing.CostCalculator.calculateCostUsd(
                    modelId = modelName,
                    metrics = metrics,
                    reportedCostUsd = reportedCostUsd,
                    customPricing = customPricing,
                    cachedOpenRouterPricing = cachedPricing,
                )
                val finalMetrics = metrics.copy(costUsd = costUsd ?: 0.0)
                if (!finalMetrics.isZero) {
                    usageRepository.recordUsage(
                        category = category,
                        modelName = modelName,
                        metrics = finalMetrics,
                    )
                }
                return finalMetrics
            }
        }
    }
    single<ChatSettingsPort> {
        val settingsRepository: SettingsRepository = get()
        val credentialStore: SecureCredentialStore = get()
        object : ChatSettingsPort {
            override suspend fun getCurrentSettings(): ChatSettings {
                val state = settingsRepository.settingsState.first()
                return buildChatSettings(state, credentialStore)
            }

            override fun observeSettings(): Flow<ChatSettings> =
                settingsRepository.settingsState
                    .map { state -> buildChatSettings(state, credentialStore) }
                    .distinctUntilChanged()

            override suspend fun updateIncludeVocabulary(enabled: Boolean) {
                settingsRepository.updateChatIncludeVocabulary(enabled)
            }

            override suspend fun updateSaveSessionPermanently(enabled: Boolean) {
                settingsRepository.updateChatSaveSessionPermanently(enabled)
            }
        }
    }
    single<ChatVocabularyPort> {
        val vocabularyRepository: VocabularyRepository = get()
        object : ChatVocabularyPort {
            override suspend fun getSessionVocabulary(targetLanguage: String): ChatSessionVocabulary {
                val sessionVocab = vocabularyRepository.getWordsForSession(targetLanguage = targetLanguage)
                return ChatSessionVocabulary(
                    activeTargeting = sessionVocab.activeTargeting.map { it.toChatEntry() },
                    maintenanceDue = sessionVocab.maintenanceDue.map { it.toChatEntry() },
                )
            }

            override suspend fun addUnknownWord(
                term: String,
                targetLanguage: String,
                userLanguage: String,
                explanation: String,
            ) {
                vocabularyRepository.addUnknownWord(
                    term = term,
                    targetLanguage = targetLanguage,
                    userLanguage = userLanguage,
                    explanation = explanation,
                )
            }

            override suspend fun recordPracticeByTerm(
                term: String,
                targetLanguage: String,
                contextNote: String?,
            ) {
                val normalized = term.trim().lowercase()
                val existing = vocabularyRepository.observeVocabulary(targetLanguage)
                    .first()
                    .firstOrNull { it.normalizedTerm == normalized }
                    ?: return
                vocabularyRepository.recordPractice(
                    vocabularyItemId = existing.id,
                    contextNote = contextNote,
                )
            }
        }
    }
    single<ChatHistoryPort> {
        val chatSessionRepository: ChatSessionRepository = get()
        val chatAudioStorage: ChatAudioStorage = get()
        object : ChatHistoryPort {
            override fun observeSessions(targetLanguage: String): Flow<List<ChatHistorySession>> =
                chatSessionRepository.observeSessionsByTargetLanguage(targetLanguage)
                    .map { sessions ->
                        sessions.map { session ->
                            ChatHistorySession(
                                id = session.id,
                                title = session.title,
                                targetLanguage = session.targetLanguage,
                                createdAtEpochMs = session.createdAtEpochMs,
                                updatedAtEpochMs = session.updatedAtEpochMs,
                            )
                        }
                    }

            override suspend fun deleteSession(sessionId: String) {
                chatSessionRepository.deleteSession(sessionId)
                chatAudioStorage.deleteSessionAudio(sessionId, permanent = true)
            }

            override suspend fun deleteAllSessions(targetLanguage: String) {
                val sessionIds = chatSessionRepository.getSessionIdsByTargetLanguage(targetLanguage)
                chatSessionRepository.deleteSessionsByTargetLanguage(targetLanguage)
                sessionIds.forEach { sessionId ->
                    chatAudioStorage.deleteSessionAudio(sessionId, permanent = true)
                }
            }
        }
    }
    single<LiveHistoryPort> {
        val sessionSummaryRepository: SessionSummaryRepository = get()
        object : LiveHistoryPort {
            override fun observeSummaries(targetLanguage: String): Flow<List<LiveHistorySummary>> =
                sessionSummaryRepository.observeByTargetLanguage(targetLanguage)
                    .map { summaries ->
                        summaries.map { summary ->
                            LiveHistorySummary(
                                id = summary.id,
                                targetLanguage = summary.targetLanguage,
                                topic = summary.topic,
                                summary = summary.summary,
                                createdAtEpochMs = summary.createdAtEpochMs,
                            )
                        }
                    }

            override suspend fun deleteSummary(summaryId: String) {
                sessionSummaryRepository.deleteById(summaryId)
            }

            override suspend fun deleteAllSummaries(targetLanguage: String) {
                sessionSummaryRepository.deleteAllByTargetLanguage(targetLanguage)
            }
        }
    }
}

private suspend fun buildChatSettings(
    state: de.franzsw.ststutor.settings.domain.SettingsState,
    credentialStore: SecureCredentialStore,
): ChatSettings {
    val settings = state.settings
    val sttKey = if (state.providerKeyStatus[settings.chatSttProviderId] == true) {
        credentialStore.getApiKey(settings.chatSttProviderId)
    } else {
        null
    }
    val ttsKey = if (settings.chatTtsProviderId == settings.chatSttProviderId) {
        sttKey
    } else if (state.providerKeyStatus[settings.chatTtsProviderId] == true) {
        credentialStore.getApiKey(settings.chatTtsProviderId)
    } else {
        null
    }
    val agentKey = if (state.providerKeyStatus[settings.chatAgentProviderId] == true) {
        credentialStore.getApiKey(settings.chatAgentProviderId)
    } else {
        null
    }
    return ChatSettings(
        targetLanguage = settings.targetLanguage,
        userLanguage = settings.userLanguage,
        cefrLevelCode = settings.cefrLevel.code,
        sttProviderId = settings.chatSttProviderId,
        sttModelName = settings.chatSttModelName,
        sttApiKey = sttKey,
        ttsProviderId = settings.chatTtsProviderId,
        ttsModelName = settings.chatTtsModelName,
        ttsVoiceId = settings.chatTtsVoiceId,
        ttsApiKey = ttsKey,
        agentProviderId = settings.chatAgentProviderId,
        agentModelName = settings.chatAgentModelName,
        agentApiKey = agentKey,
        autoPlayReplies = settings.chatAutoPlayReplies,
        includeVocabulary = settings.chatIncludeVocabulary,
        saveSessionPermanently = settings.chatSaveSessionPermanently,
        additionalSystemPrompt = settings.chatAdditionalSystemPrompt,
        isReadyForChat = state.isReadyForChat,
    )
}

private fun VocabularyItem.toChatEntry(): ChatVocabularyEntry = ChatVocabularyEntry(
    term = term,
    explanation = explanation,
    practiceCount = practiceCount,
)

private fun VocabularyItem.toTutorEntry(): TutorVocabularyEntry = TutorVocabularyEntry(
    id = id,
    term = term,
    explanation = explanation,
    practiceCount = practiceCount,
    targetCount = TutorVocabularyEntry.DEFAULT_TARGET_COUNT,
)
