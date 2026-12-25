package de.franzsw.ststutor.core.usage.domain

import kotlinx.serialization.Serializable
import kotlin.time.Clock
import kotlin.time.Instant

@Serializable
enum class UsageCategory {
    STS,
    SUMMARIZATION,
    STT,
    TTS,
    CHAT_AGENT,
}

@Serializable
data class UsageMetrics(
    val seconds: Long = 0L,
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val audioInputTokens: Long = 0L,
    val audioOutputTokens: Long = 0L,
    val characters: Long = 0L,
    val costUsd: Double = 0.0,
) {
    val totalTokens: Long
        get() = inputTokens + outputTokens + audioInputTokens + audioOutputTokens

    val isZero: Boolean
        get() = seconds <= 0L &&
            inputTokens <= 0L &&
            outputTokens <= 0L &&
            audioInputTokens <= 0L &&
            audioOutputTokens <= 0L &&
            characters <= 0L &&
            costUsd <= 0.0

    fun sanitized(): UsageMetrics = UsageMetrics(
        seconds = seconds.coerceAtLeast(0L),
        inputTokens = inputTokens.coerceAtLeast(0L),
        outputTokens = outputTokens.coerceAtLeast(0L),
        audioInputTokens = audioInputTokens.coerceAtLeast(0L),
        audioOutputTokens = audioOutputTokens.coerceAtLeast(0L),
        characters = characters.coerceAtLeast(0L),
        costUsd = if (costUsd.isFinite() && costUsd > 0.0) costUsd else 0.0,
    )

    operator fun plus(other: UsageMetrics): UsageMetrics {
        val a = sanitized()
        val b = other.sanitized()
        return UsageMetrics(
            seconds = a.seconds + b.seconds,
            inputTokens = a.inputTokens + b.inputTokens,
            outputTokens = a.outputTokens + b.outputTokens,
            audioInputTokens = a.audioInputTokens + b.audioInputTokens,
            audioOutputTokens = a.audioOutputTokens + b.audioOutputTokens,
            characters = a.characters + b.characters,
            costUsd = a.costUsd + b.costUsd,
        )
    }
}

data class CategoryModelUsage(
    val category: UsageCategory,
    val modelName: String,
    val daily: UsageMetrics,
    val monthly: UsageMetrics,
    val total: UsageMetrics,
)

fun interface TimeProvider {
    fun now(): Instant
}

object SystemTimeProvider : TimeProvider {
    override fun now(): Instant = Clock.System.now()
}
