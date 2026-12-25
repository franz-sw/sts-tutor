package de.franzsw.ststutor.chat.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

actual class ChatAudioPermissionRequester(
    actual val state: ChatAudioPermissionState = ChatAudioPermissionState.Denied,
    private val onResult: (ChatAudioPermissionState) -> Unit = {},
) {
    actual fun requestPermission() {
        onResult(state)
    }
}

@Composable
actual fun rememberChatAudioPermissionRequester(
    onResult: (ChatAudioPermissionState) -> Unit,
): ChatAudioPermissionRequester = remember(onResult) {
    ChatAudioPermissionRequester(
        state = ChatAudioPermissionState.Denied,
        onResult = onResult,
    )
}
