package de.franzsw.ststutor.settings.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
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
        assertEquals("openrouter", defaults.chatSttProviderId)
        assertEquals("elevenlabs/scribe-v3", defaults.chatSttModelName)
        assertEquals("openrouter", defaults.chatTtsProviderId)
        assertEquals("elevenlabs/eleven-flash-v2.5", defaults.chatTtsModelName)
        assertEquals("polm59PrdXp5lKpce2EG", defaults.chatTtsVoiceId)
        assertEquals("grok_voice", defaults.chatAgentProviderId)
        assertEquals("grok-4.7", defaults.chatAgentModelName)
        assertTrue(defaults.chatAutoPlayReplies)
        assertNull(defaults.chatContextMessageLimit)
        assertTrue(defaults.chatIncludeVocabulary)
        assertFalse(defaults.chatSaveSessionPermanently)
        assertEquals("", defaults.chatAdditionalSystemPrompt)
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

    @Test
    fun isReadyForChatIsIndependentOfIsReadyForSession() {
        val chatOnlyReady = SettingsState(
            settings = AppSettings(
                providerId = "openai_realtime",
                chatSttProviderId = "openrouter",
                chatTtsProviderId = "openrouter",
                chatAgentProviderId = "grok_voice",
            ),
            hasApiKey = false,
            providerKeyStatus = mapOf(
                "openrouter" to true,
                "grok_voice" to true,
                "openai_realtime" to false,
            ),
        )
        assertTrue(chatOnlyReady.isReadyForChat)
        assertFalse(chatOnlyReady.isReadyForSession)

        val liveOnlyReady = SettingsState(
            settings = AppSettings(
                providerId = "grok_voice",
                chatSttProviderId = "openrouter",
                chatTtsProviderId = "openrouter",
                chatAgentProviderId = "grok_voice",
            ),
            hasApiKey = true,
            providerKeyStatus = mapOf(
                "openrouter" to false,
                "grok_voice" to true,
            ),
        )
        assertTrue(liveOnlyReady.isReadyForSession)
        assertFalse(liveOnlyReady.isReadyForChat)
    }

    @Test
    fun isReadyForChatRequiresNonBlankVoiceIdAndAllRequiredKeys() {
        val missingVoice = SettingsState(
            settings = AppSettings(chatTtsVoiceId = "  "),
            providerKeyStatus = mapOf("openrouter" to true, "grok_voice" to true),
        )
        assertFalse(missingVoice.isReadyForChat)

        val missingAgentKey = SettingsState(
            settings = AppSettings(chatAgentProviderId = "openai_realtime"),
            providerKeyStatus = mapOf("openrouter" to true, "openai_realtime" to false),
        )
        assertFalse(missingAgentKey.isReadyForChat)
    }
}
