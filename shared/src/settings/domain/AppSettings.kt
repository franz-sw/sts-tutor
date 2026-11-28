package de.franzsw.ststutor.settings.domain

data class AppSettings(
    val targetLanguage: String = DEFAULT_TARGET_LANGUAGE,
    val userLanguage: String = DEFAULT_USER_LANGUAGE,
    val cefrLevel: CefrLevel = CefrLevel.B1,
    val providerId: String = DEFAULT_PROVIDER_ID,
    val modelName: String = DEFAULT_MODEL_NAME,
) {
    companion object {
        const val DEFAULT_TARGET_LANGUAGE = "es"
        const val DEFAULT_USER_LANGUAGE = "en"
        const val DEFAULT_PROVIDER_ID = "grok_voice"
        const val DEFAULT_MODEL_NAME = "grok-voice-3.0"
    }
}
