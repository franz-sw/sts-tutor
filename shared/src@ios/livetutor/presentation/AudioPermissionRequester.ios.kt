package de.franzsw.ststutor.livetutor.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import de.franzsw.ststutor.livetutor.domain.AudioPermissionState

actual class AudioPermissionRequester(
    actual val state: AudioPermissionState = AudioPermissionState.Denied,
    private val onResult: (AudioPermissionState) -> Unit = {},
) {
    actual fun requestPermission() {
        onResult(state)
    }
}

@Composable
actual fun rememberAudioPermissionRequester(
    onResult: (AudioPermissionState) -> Unit,
): AudioPermissionRequester = remember(onResult) {
    AudioPermissionRequester(
        state = AudioPermissionState.Denied,
        onResult = onResult,
    )
}
