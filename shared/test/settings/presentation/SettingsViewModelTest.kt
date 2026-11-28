package de.franzsw.ststutor.settings.presentation

import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.LanguagePresets
import de.franzsw.ststutor.settings.domain.SettingsRepository
import de.franzsw.ststutor.settings.domain.SettingsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()

    private class FakeSettingsRepository : SettingsRepository {
        private val appSettings = MutableStateFlow(AppSettings())
        private val keys = MutableStateFlow<Map<String, String>>(emptyMap())

        override val settingsState: Flow<SettingsState> = combine(appSettings, keys) { settings, keyMap ->
            SettingsState(
                settings = settings,
                hasApiKey = !keyMap[settings.providerId].isNullOrBlank(),
            )
        }

        override suspend fun updateTargetLanguage(language: String) {
            appSettings.update { it.copy(targetLanguage = language) }
        }

        override suspend fun updateUserLanguage(language: String) {
            appSettings.update { it.copy(userLanguage = language) }
        }

        override suspend fun updateCefrLevel(level: CefrLevel) {
            appSettings.update { it.copy(cefrLevel = level) }
        }

        override suspend fun updateProviderId(providerId: String) {
            appSettings.update { it.copy(providerId = providerId) }
        }

        override suspend fun updateModelName(modelName: String) {
            appSettings.update { it.copy(modelName = modelName) }
        }

        override suspend fun saveApiKey(providerId: String, apiKey: String) {
            keys.update { it + (providerId to apiKey) }
        }

        override suspend fun clearApiKey(providerId: String) {
            keys.update { it - providerId }
        }

        fun storedKey(providerId: String): String? = keys.value[providerId]
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialLoadPopulatesDefaultsAndNotReadyState() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(CefrLevel.B1, state.cefrLevel)
        assertEquals("grok_voice", state.providerId)
        assertEquals("grok-voice-3.0", state.modelName)
        assertFalse(state.hasApiKey)
        assertFalse(state.isReadyForSession)
    }

    @Test
    fun presetAndCustomLanguageUpdatesPersistAndReflectInUiState() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        val french = LanguagePresets.all.first { it.code == "fr" }
        viewModel.onAction(SettingsAction.SelectTargetLanguagePreset(french))
        assertEquals("fr", viewModel.uiState.value.targetLanguage)
        assertFalse(viewModel.uiState.value.isCustomTargetLanguageSelected)

        viewModel.onAction(SettingsAction.SelectCustomTargetLanguage)
        assertTrue(viewModel.uiState.value.isCustomTargetLanguageSelected)

        viewModel.onAction(SettingsAction.UpdateTargetLanguageDraft("pt-BR"))
        viewModel.onAction(SettingsAction.SaveCustomTargetLanguage)
        assertEquals("pt-BR", viewModel.uiState.value.targetLanguage)
        assertTrue(viewModel.uiState.value.isCustomTargetLanguageSelected)
        assertNull(viewModel.uiState.value.validationError)
    }

    @Test
    fun blankFieldsShowValidationErrorAndRetainPreviousValues() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.onAction(SettingsAction.UpdateTargetLanguageDraft("   "))
        viewModel.onAction(SettingsAction.SaveCustomTargetLanguage)
        assertNotNull(viewModel.uiState.value.validationError)
        assertEquals(AppSettings.DEFAULT_TARGET_LANGUAGE, viewModel.uiState.value.targetLanguage)

        viewModel.onAction(SettingsAction.UpdateModelNameDraft(""))
        viewModel.onAction(SettingsAction.SaveModelName)
        assertNotNull(viewModel.uiState.value.validationError)
        assertEquals(AppSettings.DEFAULT_MODEL_NAME, viewModel.uiState.value.modelName)

        viewModel.onAction(SettingsAction.UpdateApiKeyDraft("   "))
        viewModel.onAction(SettingsAction.SaveApiKey)
        assertNotNull(viewModel.uiState.value.validationError)
        assertFalse(viewModel.uiState.value.hasApiKey)
    }

    @Test
    fun savingAndClearingApiKeyUpdatesReadinessAndConfirmationState() = runTest {
        val repository = FakeSettingsRepository()
        val viewModel = SettingsViewModel(repository)

        viewModel.onAction(SettingsAction.UpdateApiKeyDraft("xai-test-key-123"))
        viewModel.onAction(SettingsAction.SaveApiKey)

        val afterSave = viewModel.uiState.value
        assertEquals("", afterSave.apiKeyDraft)
        assertFalse(afterSave.isApiKeyVisible)
        assertTrue(afterSave.hasApiKey)
        assertTrue(afterSave.isReadyForSession)
        assertNotNull(afterSave.statusMessage)
        assertEquals("xai-test-key-123", repository.storedKey("grok_voice"))

        viewModel.onAction(SettingsAction.RequestClearApiKey)
        assertTrue(viewModel.uiState.value.showClearApiKeyDialog)

        viewModel.onAction(SettingsAction.ConfirmClearApiKey)
        val afterClear = viewModel.uiState.value
        assertFalse(afterClear.showClearApiKeyDialog)
        assertFalse(afterClear.hasApiKey)
        assertFalse(afterClear.isReadyForSession)
        assertNull(repository.storedKey("grok_voice"))
    }
}
