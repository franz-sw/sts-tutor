package de.franzsw.ststutor.settings.domain

data class SettingsState(
    val settings: AppSettings = AppSettings(),
    val hasApiKey: Boolean = false,
    val providerKeyStatus: Map<String, Boolean> = emptyMap(),
) {
    val isReadyForSession: Boolean
        get() = settings.targetLanguage.isNotBlank() &&
            settings.userLanguage.isNotBlank() &&
            settings.providerId.isNotBlank() &&
            settings.modelName.isNotBlank() &&
            hasApiKey
}
