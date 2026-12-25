package de.franzsw.ststutor.core.presentation.platform

import de.franzsw.ststutor.core.presentation.util.UiText
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

class ToastManager {
    private val _messages = Channel<ToastMessage>(
        capacity = Channel.BUFFERED,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val messages = _messages.receiveAsFlow()

    fun show(message: ToastMessage) {
        _messages.trySend(message)
    }

    fun show(
        text: UiText,
        duration: ToastDuration = ToastDuration.Short,
        type: ToastType = ToastType.Info,
        isClipboardNotification: Boolean = false,
    ) {
        show(
            ToastMessage(
                text = text,
                duration = duration,
                type = type,
                isClipboardNotification = isClipboardNotification,
            )
        )
    }

    fun show(
        message: String,
        duration: ToastDuration = ToastDuration.Short,
        type: ToastType = ToastType.Info,
        isClipboardNotification: Boolean = false,
    ) {
        show(
            text = UiText.DynamicString(message),
            duration = duration,
            type = type,
            isClipboardNotification = isClipboardNotification,
        )
    }
}
