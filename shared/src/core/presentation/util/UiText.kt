package de.franzsw.ststutor.core.presentation.util

import androidx.compose.runtime.Composable
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

sealed interface UiText {
    data class DynamicString(val value: String) : UiText

    class StringResource(
        val res: org.jetbrains.compose.resources.StringResource,
        val args: Array<Any> = arrayOf(),
        val additionalInfo: String? = null,
    ) : UiText

    @Composable
    fun asString(): String {
        return when (this) {
            is DynamicString -> value
            is StringResource -> stringResource(res, *args) +
                additionalInfo?.let { "\n($it)" }.orEmpty()
        }
    }

    suspend fun asStringSuspending(): String {
        return when (this) {
            is DynamicString -> value
            is StringResource -> getString(res, *args) +
                additionalInfo?.let { "\n($it)" }.orEmpty()
        }
    }
}

fun String?.asUiText(): UiText? = this?.let { UiText.DynamicString(it) }
