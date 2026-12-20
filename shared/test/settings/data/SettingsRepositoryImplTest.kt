package de.franzsw.ststutor.settings.data

import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import de.franzsw.ststutor.settings.domain.ProviderModelOption
import de.franzsw.ststutor.settings.domain.ProviderOption
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsRepositoryImplTest {

    private class FakeSettingsLocalDataSource : SettingsLocalDataSource {
        private val state = MutableStateFlow(AppSettings())
        private val history = MutableStateFlow<List<PromptHistoryEntry>>(emptyList())
        override val settings: Flow<AppSettings> = state
        override val promptHistory: Flow<List<PromptHistoryEntry>> = history

        override suspend fun updateTargetLanguage(language: String) {
            state.update { it.copy(targetLanguage = language) }
        }

        override suspend fun updateUserLanguage(language: String) {
            state.update { it.copy(userLanguage = language) }
        }

        override suspend fun updateCefrLevel(level: CefrLevel) {
            state.update { it.copy(cefrLevel = level) }
        }

        override suspend fun updateProviderId(providerId: String) {
            state.update { it.copy(providerId = providerId) }
        }

        override suspend fun updateModelName(modelName: String) {
            state.update { it.copy(modelName = modelName) }
        }

        override suspend fun updateAdditionalSystemPrompt(prompt: String) {
            state.update { it.copy(additionalSystemPrompt = prompt) }
        }

        override suspend fun resetAdditionalSystemPrompt() {
            updateAdditionalSystemPrompt(AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT)
        }

        override suspend fun savePromptHistory(entries: List<PromptHistoryEntry>) {
            history.value = entries
        }

        override suspend fun updateIncludeVocabularyInSession(enabled: Boolean) {
            state.update { it.copy(includeVocabularyInSession = enabled) }
        }

        override suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean) {
            state.update { it.copy(useAdditionalSystemPrompt = enabled) }
        }

        override suspend fun updateSummarizationModelName(modelName: String) {
            state.update { it.copy(summarizationModelName = modelName) }
        }
    }

    private class FakeSecureCredentialStore : SecureCredentialStore {
        private val keys = MutableStateFlow<Map<String, String>>(emptyMap())

        override suspend fun saveApiKey(providerId: String, apiKey: String) {
            keys.update { it + (providerId to apiKey) }
        }

        override suspend fun getApiKey(providerId: String): String? = keys.value[providerId]

        override suspend fun clearApiKey(providerId: String) {
            keys.update { it - providerId }
        }

        override suspend fun hasApiKey(providerId: String): Boolean = !keys.value[providerId].isNullOrBlank()

        override fun observeHasKey(providerId: String): Flow<Boolean> =
            keys.map { !it[providerId].isNullOrBlank() }
    }

    @Test
    fun settingsStateBecomesReadyWhenApiKeyIsSavedAndDropsWhenCleared() = runTest {
        val localDataSource = FakeSettingsLocalDataSource()
        val credentialStore = FakeSecureCredentialStore()
        val repository = SettingsRepositoryImpl(localDataSource, credentialStore)

        val initial = repository.settingsState.first()
        assertFalse(initial.hasApiKey)
        assertFalse(initial.isReadyForSession)

        repository.saveApiKey(AppSettings.DEFAULT_PROVIDER_ID, "secret-key-123")
        val afterSave = repository.settingsState.first()
        assertTrue(afterSave.hasApiKey)
        assertTrue(afterSave.isReadyForSession)

        repository.clearApiKey(AppSettings.DEFAULT_PROVIDER_ID)
        val afterClear = repository.settingsState.first()
        assertFalse(afterClear.hasApiKey)
        assertFalse(afterClear.isReadyForSession)
    }

    @Test
    fun switchingProviderIdReactsToProviderScopedApiKey() = runTest {
        val localDataSource = FakeSettingsLocalDataSource()
        val credentialStore = FakeSecureCredentialStore()
        val repository = SettingsRepositoryImpl(localDataSource, credentialStore)

        repository.saveApiKey("grok_voice", "grok-key")
        assertTrue(repository.settingsState.first().isReadyForSession)

        repository.updateProviderId("other_provider")
        val afterSwitch = repository.settingsState.first()
        assertEquals("other_provider", afterSwitch.settings.providerId)
        assertFalse(afterSwitch.hasApiKey)
        assertFalse(afterSwitch.isReadyForSession)

        repository.saveApiKey("other_provider", "other-key")
        assertTrue(repository.settingsState.first().isReadyForSession)
    }

    @Test
    fun updatingAdditionalSystemPromptNormalizesOnlyBlankText() = runTest {
        val repository = SettingsRepositoryImpl(FakeSettingsLocalDataSource(), FakeSecureCredentialStore())
        val customPrompt = "  First line\nSecond line  "

        repository.updateAdditionalSystemPrompt(customPrompt)
        assertEquals(customPrompt, repository.settingsState.first().settings.additionalSystemPrompt)

        repository.updateAdditionalSystemPrompt(" \n\t")
        assertEquals("", repository.settingsState.first().settings.additionalSystemPrompt)

        repository.resetAdditionalSystemPrompt()
        assertEquals(
            AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
            repository.settingsState.first().settings.additionalSystemPrompt,
        )
    }

    @Test
    fun updatingIncludeVocabularyInSessionPersistsThroughLocalDataSource() = runTest {
        val repository = SettingsRepositoryImpl(FakeSettingsLocalDataSource(), FakeSecureCredentialStore())

        assertTrue(repository.settingsState.first().settings.includeVocabularyInSession)

        repository.updateIncludeVocabularyInSession(false)
        assertFalse(repository.settingsState.first().settings.includeVocabularyInSession)

        repository.updateIncludeVocabularyInSession(true)
        assertTrue(repository.settingsState.first().settings.includeVocabularyInSession)
    }

    @Test
    fun updatingUseAdditionalSystemPromptAndSummarizationModelPersistsAndIgnoresBlank() = runTest {
        val repository = SettingsRepositoryImpl(FakeSettingsLocalDataSource(), FakeSecureCredentialStore())

        assertTrue(repository.settingsState.first().settings.useAdditionalSystemPrompt)
        assertEquals(
            AppSettings.DEFAULT_SUMMARIZATION_MODEL_NAME,
            repository.settingsState.first().settings.summarizationModelName,
        )

        repository.updateUseAdditionalSystemPrompt(false)
        assertFalse(repository.settingsState.first().settings.useAdditionalSystemPrompt)

        repository.updateSummarizationModelName("   ")
        assertEquals(
            AppSettings.DEFAULT_SUMMARIZATION_MODEL_NAME,
            repository.settingsState.first().settings.summarizationModelName,
        )

        repository.updateSummarizationModelName("  grok-4.6  ")
        assertEquals("grok-4.6", repository.settingsState.first().settings.summarizationModelName)
    }

    @Test
    fun blankUpdatesAreIgnoredAndValidUpdatesPersist() = runTest {
        val localDataSource = FakeSettingsLocalDataSource()
        val credentialStore = FakeSecureCredentialStore()
        val repository = SettingsRepositoryImpl(localDataSource, credentialStore)

        repository.updateTargetLanguage("   ")
        repository.updateUserLanguage("")
        repository.updateModelName("   ")
        repository.updateCefrLevel(CefrLevel.C1)
        repository.updateTargetLanguage("ja")

        val state = repository.settingsState.first()
        assertEquals("ja", state.settings.targetLanguage)
        assertEquals(AppSettings.DEFAULT_USER_LANGUAGE, state.settings.userLanguage)
        assertEquals(AppSettings.DEFAULT_MODEL_NAME, state.settings.modelName)
        assertEquals(CefrLevel.C1, state.settings.cefrLevel)
    }

    @Test
    fun recordPromptHistoryOrdersMostRecentFirstDeduplicatesAndIgnoresBlankOrDefault() = runTest {
        var now = 1000L
        val repository = SettingsRepositoryImpl(
            localDataSource = FakeSettingsLocalDataSource(),
            credentialStore = FakeSecureCredentialStore(),
            nowEpochMs = { now },
        )

        repository.recordPromptHistory("   ")
        repository.recordPromptHistory("")
        repository.recordPromptHistory(AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT)
        assertEquals(emptyList(), repository.promptHistory.first())

        now = 2000L
        repository.recordPromptHistory("First prompt")
        now = 3000L
        repository.recordPromptHistory("Second prompt")

        assertEquals(
            listOf("Second prompt", "First prompt"),
            repository.promptHistory.first().map { it.text },
        )

        now = 4000L
        repository.recordPromptHistory("First prompt")

        val deduplicated = repository.promptHistory.first()
        assertEquals(listOf("First prompt", "Second prompt"), deduplicated.map { it.text })
        assertEquals(4000L, deduplicated.first().savedAtEpochMs)
    }

    @Test
    fun deletePromptHistoryEntryRemovesOnlyTargetEntry() = runTest {
        var now = 1000L
        val repository = SettingsRepositoryImpl(
            localDataSource = FakeSettingsLocalDataSource(),
            credentialStore = FakeSecureCredentialStore(),
            nowEpochMs = { now },
        )

        now = 1000L
        repository.recordPromptHistory("Prompt A")
        now = 2000L
        repository.recordPromptHistory("Prompt B")

        val initial = repository.promptHistory.first()
        val idToDelete = initial.first { it.text == "Prompt A" }.id

        repository.deletePromptHistoryEntry(idToDelete)

        assertEquals(
            listOf("Prompt B"),
            repository.promptHistory.first().map { it.text },
        )
    }

    @Test
    fun providerKeyStatusTracksAllRegisteredProvidersReactively() = runTest {
        val catalog = object : ProviderCatalog {
            override fun availableProviders(): List<ProviderOption> = listOf(
                ProviderOption(id = "grok_voice", displayName = "xAI"),
                ProviderOption(id = "openai_realtime", displayName = "OpenAI"),
            )

            override fun modelsForProvider(providerId: String): List<ProviderModelOption> = emptyList()
            override fun defaultModelNameForProvider(providerId: String): String? = null
            override fun summarizationModelsForProvider(providerId: String): List<ProviderModelOption> = emptyList()
            override fun defaultSummarizationModelNameForProvider(providerId: String): String? = null
            override fun defaultProviderId(): String = "grok_voice"
        }
        val localDataSource = FakeSettingsLocalDataSource()
        val credentialStore = FakeSecureCredentialStore()
        val repository = SettingsRepositoryImpl(
            localDataSource = localDataSource,
            credentialStore = credentialStore,
            providerCatalog = catalog,
        )

        val initial = repository.settingsState.first()
        assertEquals(
            mapOf("grok_voice" to false, "openai_realtime" to false),
            initial.providerKeyStatus,
        )
        assertFalse(initial.hasApiKey)

        repository.saveApiKey("openai_realtime", "sk-openai")
        val afterOpenAiSave = repository.settingsState.first()
        assertEquals(
            mapOf("grok_voice" to false, "openai_realtime" to true),
            afterOpenAiSave.providerKeyStatus,
        )
        // Active provider is still grok_voice
        assertFalse(afterOpenAiSave.hasApiKey)

        repository.updateProviderId("openai_realtime")
        val afterSwitch = repository.settingsState.first()
        assertTrue(afterSwitch.hasApiKey)
        assertTrue(afterSwitch.isReadyForSession)

        repository.clearApiKey("openai_realtime")
        val afterClear = repository.settingsState.first()
        assertEquals(
            mapOf("grok_voice" to false, "openai_realtime" to false),
            afterClear.providerKeyStatus,
        )
        assertFalse(afterClear.hasApiKey)
        assertFalse(afterClear.isReadyForSession)
    }
}
