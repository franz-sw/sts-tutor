package de.franzsw.ststutor.core.usage.domain

import kotlin.time.Clock
import kotlin.time.Instant

data class ModelUsage(
    val modelName: String,
    val dailySeconds: Long,
    val monthlySeconds: Long,
    val totalSeconds: Long,
)

fun interface TimeProvider {
    fun now(): Instant
}

object SystemTimeProvider : TimeProvider {
    override fun now(): Instant = Clock.System.now()
}
