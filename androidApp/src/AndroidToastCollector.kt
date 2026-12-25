package de.franzsw.ststutor

import android.os.Build
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import de.franzsw.ststutor.core.presentation.platform.ToastDuration
import de.franzsw.ststutor.core.presentation.platform.ToastManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Call inside [ComponentActivity.onCreate] after dependency injection is initialized.
 * Uses native [android.widget.Toast] and respects Android 12L+ system clipboard toasts.
 */
fun ComponentActivity.collectToasts(toastManager: ToastManager) {
    var activeToast: Toast? = null

    lifecycleScope.launch {
        repeatOnLifecycle(Lifecycle.State.STARTED) {
            toastManager.messages.collect { message ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2 && message.isClipboardNotification) {
                    return@collect
                }

                val text = message.text.asStringSuspending()
                val duration = when (message.duration) {
                    ToastDuration.Short -> Toast.LENGTH_SHORT
                    ToastDuration.Long -> Toast.LENGTH_LONG
                }

                withContext(Dispatchers.Main.immediate) {
                    activeToast?.cancel()
                    activeToast = Toast.makeText(this@collectToasts, text, duration).also {
                        it.show()
                    }
                }
            }
        }
    }
}
