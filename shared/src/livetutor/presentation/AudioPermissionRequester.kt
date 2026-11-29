package de.franzsw.ststutor.livetutor.presentation

import androidx.compose.runtime.Composable
import de.franzsw.ststutor.livetutor.domain.AudioPermissionState

expect class AudioPermissionRequester {
    val state: AudioPermissionState
    fun requestPermission()
}

@Composable
expect fun rememberAudioPermissionRequester(
    onResult: (AudioPermissionState) -> Unit = {},
): AudioPermissionRequester
