package de.franzsw.ststutor.core.presentation.platform

import de.franzsw.ststutor.core.presentation.util.UiText

enum class ToastDuration {
    Short,
    Long,
}

enum class ToastType {
    Info,
    Success,
    Error,
}

data class ToastMessage(
    val text: UiText,
    val duration: ToastDuration = ToastDuration.Short,
    val type: ToastType = ToastType.Info,
    val isClipboardNotification: Boolean = false,
)
