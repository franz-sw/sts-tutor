package de.franzsw.ststutor.livetutor.domain

enum class AudioPermissionState {
    Granted,
    Denied,
    PermanentlyDenied,
}

interface AudioPermissionChecker {
    fun checkPermission(): AudioPermissionState
}

class AudioPermissionDeniedException(
    message: String = "Microphone (RECORD_AUDIO) permission is required to start audio capture.",
) : IllegalStateException(message)
