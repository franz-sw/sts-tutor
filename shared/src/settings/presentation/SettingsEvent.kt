package de.franzsw.ststutor.settings.presentation

sealed interface SettingsEvent {
    data class Feedback(val message: String) : SettingsEvent
}
