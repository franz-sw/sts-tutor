package de.franzsw.ststutor.core.presentation.design_system.format

fun formatUsageDuration(totalSeconds: Long): String {
    val safeSeconds = totalSeconds.coerceAtLeast(0L)
    val hours = safeSeconds / 3600L
    val minutes = (safeSeconds % 3600L) / 60L
    val seconds = safeSeconds % 60L

    return when {
        hours > 0L -> "${hours}h ${minutes.padTwoDigits()}m ${seconds.padTwoDigits()}s"
        minutes > 0L -> "${minutes}m ${seconds.padTwoDigits()}s"
        else -> "${seconds}s"
    }
}

private fun Long.padTwoDigits(): String = if (this < 10L) "0$this" else toString()
