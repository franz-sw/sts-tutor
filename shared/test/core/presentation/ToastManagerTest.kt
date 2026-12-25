package de.franzsw.ststutor.core.presentation

import de.franzsw.ststutor.core.presentation.platform.ToastDuration
import de.franzsw.ststutor.core.presentation.platform.ToastManager
import de.franzsw.ststutor.core.presentation.platform.ToastMessage
import de.franzsw.ststutor.core.presentation.platform.ToastType
import de.franzsw.ststutor.core.presentation.util.UiText
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ToastManagerTest {

    @Test
    fun showWithoutActiveCollectorDoesNotSuspendOrThrow() {
        val toastManager = ToastManager()
        toastManager.show("Saved", duration = ToastDuration.Short, type = ToastType.Success)
        toastManager.show(
            ToastMessage(
                text = UiText.DynamicString("Error"),
                duration = ToastDuration.Long,
                type = ToastType.Error,
            )
        )
        assertTrue(true)
    }

    @Test
    fun showDeliversMessagesInOrderWithPreservedFields() = runTest {
        val toastManager = ToastManager()
        val collected = mutableListOf<ToastMessage>()
        val collectJob = launch(UnconfinedTestDispatcher(testScheduler)) {
            toastManager.messages.toList(collected)
        }

        toastManager.show(
            message = "First info",
            duration = ToastDuration.Short,
            type = ToastType.Info,
        )
        toastManager.show(
            text = UiText.DynamicString("Second error"),
            duration = ToastDuration.Long,
            type = ToastType.Error,
            isClipboardNotification = true,
        )

        collectJob.cancel()

        assertEquals(2, collected.size)
        assertEquals(UiText.DynamicString("First info"), collected[0].text)
        assertEquals(ToastDuration.Short, collected[0].duration)
        assertEquals(ToastType.Info, collected[0].type)
        assertEquals(false, collected[0].isClipboardNotification)

        assertEquals(UiText.DynamicString("Second error"), collected[1].text)
        assertEquals(ToastDuration.Long, collected[1].duration)
        assertEquals(ToastType.Error, collected[1].type)
        assertEquals(true, collected[1].isClipboardNotification)
    }

    @Test
    fun singleShowCanBeCollectedWithFirst() = runTest {
        val toastManager = ToastManager()
        toastManager.show("Hello", type = ToastType.Success)

        val received = toastManager.messages.first()
        assertEquals(UiText.DynamicString("Hello"), received.text)
        assertEquals(ToastType.Success, received.type)
    }
}
