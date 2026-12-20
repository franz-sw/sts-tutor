package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.core.usage.domain.UsageRepository
import de.franzsw.ststutor.livetutor.di.livetutorModule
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
    includes(settingsModule, livetutorModule, vocabularyModule)
    single<ProviderCatalog> {
        RegistryProviderCatalog(providerRegistry = get())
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
        object : TutorUsagePort {
            override fun observeDailyUsageSeconds(modelName: String): Flow<Long> =
                usageRepository.observeUsage()
                    .map { entries ->
                        entries.firstOrNull { it.modelName == modelName }?.dailySeconds ?: 0L
                    }
                    .distinctUntilChanged()

            override suspend fun addUsage(modelName: String, seconds: Long) {
                usageRepository.addUsage(modelName = modelName, seconds = seconds)
            }
        }
    }
}

private fun VocabularyItem.toTutorEntry(): TutorVocabularyEntry = TutorVocabularyEntry(
    id = id,
    term = term,
    explanation = explanation,
    practiceCount = practiceCount,
    targetCount = TutorVocabularyEntry.DEFAULT_TARGET_COUNT,
)
