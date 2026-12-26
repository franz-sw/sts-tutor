package de.franzsw.ststutor.settings.domain

import de.franzsw.ststutor.core.domain.ReasoningEffort

data class AppSettings(
    val targetLanguage: String = DEFAULT_TARGET_LANGUAGE,
    val userLanguage: String = DEFAULT_USER_LANGUAGE,
    val cefrLevel: CefrLevel = CefrLevel.B1,
    val providerId: String = DEFAULT_PROVIDER_ID,
    val modelName: String = DEFAULT_MODEL_NAME,
    val additionalSystemPrompt: String = DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
    val includeVocabularyInSession: Boolean = DEFAULT_INCLUDE_VOCABULARY_IN_SESSION,
    val useAdditionalSystemPrompt: Boolean = DEFAULT_USE_ADDITIONAL_SYSTEM_PROMPT,
    val summarizationModelName: String = DEFAULT_SUMMARIZATION_MODEL_NAME,
    val summarizationSystemPrompt: String = DEFAULT_SUMMARIZATION_SYSTEM_PROMPT,
    val chatSttProviderId: String = DEFAULT_CHAT_STT_PROVIDER_ID,
    val chatSttModelName: String = DEFAULT_CHAT_STT_MODEL_NAME,
    val chatTtsProviderId: String = DEFAULT_CHAT_TTS_PROVIDER_ID,
    val chatTtsModelName: String = DEFAULT_CHAT_TTS_MODEL_NAME,
    val chatTtsVoiceId: String = DEFAULT_CHAT_TTS_VOICE_ID,
    val chatAgentProviderId: String = DEFAULT_CHAT_AGENT_PROVIDER_ID,
    val chatAgentModelName: String = DEFAULT_CHAT_AGENT_MODEL_NAME,
    val chatAutoPlayReplies: Boolean = DEFAULT_CHAT_AUTO_PLAY_REPLIES,
    val chatContextMessageLimit: Int? = DEFAULT_CHAT_CONTEXT_MESSAGE_LIMIT,
    val chatIncludeVocabulary: Boolean = DEFAULT_CHAT_INCLUDE_VOCABULARY,
    val chatSaveSessionPermanently: Boolean = DEFAULT_CHAT_SAVE_SESSION_PERMANENTLY,
    val chatAdditionalSystemPrompt: String = DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT,
    val stsReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    val summarizationReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    val chatAgentReasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
) {
    companion object {
        const val DEFAULT_TARGET_LANGUAGE = "hu"
        const val DEFAULT_USER_LANGUAGE = "de"
        const val DEFAULT_PROVIDER_ID = "grok_voice"
        const val DEFAULT_MODEL_NAME = "grok-voice-3.0"
        const val DEFAULT_SUMMARIZATION_MODEL_NAME = "grok-4.7"
        const val DEFAULT_SUMMARIZATION_SYSTEM_PROMPT =
            "You summarize language tutoring sessions.\n" +
                "\"topic\" should be a concise 3-7 word title of the conversation.\n" +
                "\"summary\" should include the topics, sentences and issues the user did and was practiced so the tutor can continue naturally next time.\n" +
                "Max 10 sentences."
        const val DEFAULT_ADDITIONAL_SYSTEM_PROMPT =
            "If the user opens with a specific topic, address it immediately without an introduction or opening remarks."
        const val DEFAULT_INCLUDE_VOCABULARY_IN_SESSION = true
        const val DEFAULT_USE_ADDITIONAL_SYSTEM_PROMPT = true

        const val OPENROUTER_PROVIDER_ID = "openrouter"
        const val DEFAULT_CHAT_STT_PROVIDER_ID = OPENROUTER_PROVIDER_ID
        const val DEFAULT_CHAT_STT_MODEL_NAME = "elevenlabs/scribe-v3"
        const val DEFAULT_CHAT_TTS_PROVIDER_ID = OPENROUTER_PROVIDER_ID
        const val DEFAULT_CHAT_TTS_MODEL_NAME = "elevenlabs/eleven-flash-v2.5"
        const val DEFAULT_CHAT_TTS_VOICE_ID = "polm59PrdXp5lKpce2EG"
        const val DEFAULT_CHAT_AGENT_PROVIDER_ID = DEFAULT_PROVIDER_ID
        const val DEFAULT_CHAT_AGENT_MODEL_NAME = DEFAULT_SUMMARIZATION_MODEL_NAME
        const val DEFAULT_CHAT_AUTO_PLAY_REPLIES = true
        val DEFAULT_CHAT_CONTEXT_MESSAGE_LIMIT: Int? = null
        val CHAT_CONTEXT_MESSAGE_LIMIT_OPTIONS: List<Int?> = listOf(null, 10, 20, 50, 100)
        const val DEFAULT_CHAT_INCLUDE_VOCABULARY = true
        const val DEFAULT_CHAT_SAVE_SESSION_PERMANENTLY = false
        const val DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT = ""
    }
}
