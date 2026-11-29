package de.franzsw.ststutor.livetutor.presentation

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import de.franzsw.ststutor.livetutor.domain.AudioPermissionState

actual class AudioPermissionRequester(
    actual val state: AudioPermissionState,
    private val launchRequest: () -> Unit,
) {
    actual fun requestPermission() {
        launchRequest()
    }
}

@Composable
actual fun rememberAudioPermissionRequester(
    onResult: (AudioPermissionState) -> Unit,
): AudioPermissionRequester {
    val context = LocalContext.current
    var hasRequestedOnce by remember { mutableStateOf(false) }
    var state by remember {
        mutableStateOf(resolvePermissionState(context, hasRequestedOnce = false))
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasRequestedOnce = true
        val nextState = if (granted) {
            AudioPermissionState.Granted
        } else {
            resolvePermissionState(context, hasRequestedOnce = true)
        }
        state = nextState
        onResult(nextState)
    }

    return remember(state, launcher) {
        AudioPermissionRequester(
            state = state,
            launchRequest = { launcher.launch(Manifest.permission.RECORD_AUDIO) },
        )
    }
}

private fun resolvePermissionState(
    context: Context,
    hasRequestedOnce: Boolean,
): AudioPermissionState {
    val granted = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.RECORD_AUDIO,
    ) == PackageManager.PERMISSION_GRANTED
    if (granted) return AudioPermissionState.Granted

    if (hasRequestedOnce) {
        val activity = context.findActivity()
        if (activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.RECORD_AUDIO,
            )
        ) {
            return AudioPermissionState.PermanentlyDenied
        }
    }
    return AudioPermissionState.Denied
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
