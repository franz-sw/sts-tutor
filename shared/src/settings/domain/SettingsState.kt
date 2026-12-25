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

    val isReadyForChat: Boolean
        get() = settings.targetLanguage.isNotBlank() &&
            settings.userLanguage.isNotBlank() &&
            settings.chatSttProviderId.isNotBlank() &&
            settings.chatSttModelName.isNotBlank() &&
            settings.chatTtsProviderId.isNotBlank() &&
            settings.chatTtsModelName.isNotBlank() &&
            settings.chatTtsVoiceId.isNotBlank() &&
            settings.chatAgentProviderId.isNotBlank() &&
            settings.chatAgentModelName.isNotBlank() &&
            (providerKeyStatus[settings.chatSttProviderId] == true) &&
            (providerKeyStatus[settings.chatTtsProviderId] == true) &&
            (providerKeyStatus[settings.chatAgentProviderId] == true)
}
