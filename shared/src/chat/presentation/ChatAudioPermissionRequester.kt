package de.franzsw.ststutor.chat.presentation

import androidx.compose.runtime.Composable

enum class ChatAudioPermissionState {
    Granted,
    Denied,
    PermanentlyDenied,
}

expect class ChatAudioPermissionRequester {
    val state: ChatAudioPermissionState
    fun requestPermission()
}

@Composable
expect fun rememberChatAudioPermissionRequester(
    onResult: (ChatAudioPermissionState) -> Unit = {},
): ChatAudioPermissionRequester
