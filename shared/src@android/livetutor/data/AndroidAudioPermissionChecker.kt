package de.franzsw.ststutor.livetutor.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import de.franzsw.ststutor.livetutor.domain.AudioPermissionChecker
import de.franzsw.ststutor.livetutor.domain.AudioPermissionState

class AndroidAudioPermissionChecker(
    private val context: Context,
) : AudioPermissionChecker {
    override fun checkPermission(): AudioPermissionState {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        return if (granted) AudioPermissionState.Granted else AudioPermissionState.Denied
    }
}
