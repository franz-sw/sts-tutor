package de.franzsw.ststutor.settings.domain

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
) {
    companion object {
        const val DEFAULT_TARGET_LANGUAGE = "hu"
        const val DEFAULT_USER_LANGUAGE = "de"
        const val DEFAULT_PROVIDER_ID = "grok_voice"
        const val DEFAULT_MODEL_NAME = "grok-voice-3.0"
        const val DEFAULT_SUMMARIZATION_MODEL_NAME = "grok-4.7"
        const val DEFAULT_ADDITIONAL_SYSTEM_PROMPT =
            "If the user opens with a specific topic, address it immediately without an introduction or opening remarks."
        const val DEFAULT_INCLUDE_VOCABULARY_IN_SESSION = true
        const val DEFAULT_USE_ADDITIONAL_SYSTEM_PROMPT = true
    }
}
