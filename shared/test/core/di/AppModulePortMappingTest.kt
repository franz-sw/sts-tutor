package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.SecureCredentialStore
import de.franzsw.ststutor.settings.domain.SettingsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AppModulePortMappingTest {

    private class FakeCredentialStore(
        private val keys: Map<String, String> = emptyMap(),
    ) : SecureCredentialStore {
        override suspend fun saveApiKey(providerId: String, apiKey: String) = Unit
        override suspend fun getApiKey(providerId: String): String? = keys[providerId]
        override suspend fun hasApiKey(providerId: String): Boolean = keys.containsKey(providerId)
        override suspend fun clearApiKey(providerId: String) = Unit
        override fun observeHasKey(providerId: String): Flow<Boolean> = flowOf(keys.containsKey(providerId))
    }

    @Test
    fun tutorPortMappingCarriesStsAndSummarizationEfforts() {
        val settings = AppSettings(
            stsReasoningEffort = ReasoningEffort.LOW,
            summarizationReasoningEffort = ReasoningEffort.XHIGH,
            chatAgentReasoningEffort = ReasoningEffort.MEDIUM,
        )

        val mapped = settings.toTutorSessionSettings(apiKey = "secret")

        assertEquals(ReasoningEffort.LOW, mapped.reasoningEffort)
        assertEquals(ReasoningEffort.XHIGH, mapped.summarizationReasoningEffort)
    }

    @Test
    fun chatPortMappingCarriesChatAgentEffort() = runTest {
        val settings = AppSettings(
            chatAgentReasoningEffort = ReasoningEffort.HIGH,
            chatContextMessageLimit = 50,
        )

        val mapped = buildChatSettings(
            state = SettingsState(settings = settings),
            credentialStore = FakeCredentialStore(),
        )

        assertEquals(ReasoningEffort.HIGH, mapped.agentReasoningEffort)
        assertEquals(50, mapped.contextMessageLimit)
    }

    @Test
    fun portMappingsDefaultEffortsToAuto() = runTest {
        val settings = AppSettings()

        assertEquals(ReasoningEffort.AUTO, settings.toTutorSessionSettings(apiKey = null).reasoningEffort)
        assertEquals(
            ReasoningEffort.AUTO,
            settings.toTutorSessionSettings(apiKey = null).summarizationReasoningEffort,
        )
        assertEquals(
            ReasoningEffort.AUTO,
            buildChatSettings(SettingsState(settings = settings), FakeCredentialStore()).agentReasoningEffort,
        )
        assertNull(
            buildChatSettings(SettingsState(settings = settings), FakeCredentialStore()).contextMessageLimit,
        )
    }

    @Test
    fun voiceSessionConfigDefaultsReasoningEffortToAuto() {
        val config = VoiceSessionConfig(
            modelName = "grok-voice-3.0",
            apiKey = "key",
            systemInstructions = "instructions",
        )

        assertEquals(ReasoningEffort.AUTO, config.reasoningEffort)
    }
}
