package de.franzsw.ststutor.settings.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsStateTest {

    @Test
    fun appSettingsUsesExpectedDefaults() {
        val defaults = AppSettings()
        assertEquals(CefrLevel.B1, defaults.cefrLevel)
        assertEquals("grok_voice", defaults.providerId)
        assertEquals("grok-voice-3.0", defaults.modelName)
        assertEquals("grok-4.7", defaults.summarizationModelName)
        assertTrue(defaults.useAdditionalSystemPrompt)
        assertTrue(defaults.includeVocabularyInSession)
        assertTrue(defaults.targetLanguage.isNotBlank())
        assertTrue(defaults.userLanguage.isNotBlank())
    }

    @Test
    fun isReadyForSessionIsFalseWithoutApiKey() {
        val state = SettingsState(
            settings = AppSettings(),
            hasApiKey = false,
        )
        assertFalse(state.isReadyForSession)
    }

    @Test
    fun isReadyForSessionIsFalseWhenTargetLanguageIsBlank() {
        val state = SettingsState(
            settings = AppSettings(targetLanguage = "   "),
            hasApiKey = true,
        )
        assertFalse(state.isReadyForSession)
    }

    @Test
    fun isReadyForSessionIsFalseWhenUserLanguageIsBlank() {
        val state = SettingsState(
            settings = AppSettings(userLanguage = ""),
            hasApiKey = true,
        )
        assertFalse(state.isReadyForSession)
    }

    @Test
    fun isReadyForSessionIsFalseWhenProviderIdIsBlank() {
        val state = SettingsState(
            settings = AppSettings(providerId = " "),
            hasApiKey = true,
        )
        assertFalse(state.isReadyForSession)
    }

    @Test
    fun isReadyForSessionIsFalseWhenModelNameIsBlank() {
        val state = SettingsState(
            settings = AppSettings(modelName = ""),
            hasApiKey = true,
        )
        assertFalse(state.isReadyForSession)
    }

    @Test
    fun isReadyForSessionIsTrueWhenAllPrerequisitesMet() {
        val state = SettingsState(
            settings = AppSettings(
                targetLanguage = "es",
                userLanguage = "en",
                cefrLevel = CefrLevel.B2,
                providerId = "grok_voice",
                modelName = "grok-voice-3.0",
            ),
            hasApiKey = true,
        )
        assertTrue(state.isReadyForSession)
    }
}
