package de.franzsw.ststutor.core.pricing

import kotlinx.serialization.Serializable
import kotlin.math.roundToLong

@Serializable
data class ModelPricing(
    val inputUsdPer1M: Double? = null,
    val outputUsdPer1M: Double? = null,
    val audioInputUsdPer1M: Double? = null,
    val audioOutputUsdPer1M: Double? = null,
    val perMinuteUsd: Double? = null,
    val per1KCharsUsd: Double? = null,
    val perRequestUsd: Double? = null,
) {
    val hasAnyRate: Boolean
        get() = listOf(
            inputUsdPer1M,
            outputUsdPer1M,
            audioInputUsdPer1M,
            audioOutputUsdPer1M,
            perMinuteUsd,
            per1KCharsUsd,
            perRequestUsd,
        ).any { it != null && it.isFinite() && it >= 0.0 }

    fun formatSummary(): String {
        val parts = mutableListOf<String>()
        perMinuteUsd?.let { parts += "${formatRate(it)}/min" }
        per1KCharsUsd?.let { parts += "${formatRate(it)}/1K chars" }
        if (audioInputUsdPer1M != null || audioOutputUsdPer1M != null) {
            val inStr = audioInputUsdPer1M?.let(::formatRate) ?: "—"
            val outStr = audioOutputUsdPer1M?.let(::formatRate) ?: "—"
            parts += "$inStr / $outStr audio 1M"
        }
        if (inputUsdPer1M != null || outputUsdPer1M != null) {
            val inStr = inputUsdPer1M?.let(::formatRate) ?: "—"
            val outStr = outputUsdPer1M?.let(::formatRate) ?: "—"
            parts += "$inStr / $outStr 1M"
        }
        perRequestUsd?.let { parts += "${formatRate(it)}/req" }
        return if (parts.isEmpty()) "Unpriced" else parts.joinToString(" · ")
    }

    private fun formatRate(usd: Double): String {
        if (!usd.isFinite() || usd < 0.0) return "$0.00"
        return when {
            usd >= 1.0 -> {
                val cents = (usd * 100.0).roundToLong()
                "$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
            }
            usd >= 0.01 -> {
                val mills = (usd * 1000.0).roundToLong()
                val whole = mills / 1000
                val frac = (mills % 1000).toString().padStart(3, '0').trimEnd('0').padEnd(2, '0')
                "$$whole.$frac"
            }
            else -> {
                val tenThousandths = (usd * 10000.0).roundToLong()
                val whole = tenThousandths / 10000
                val frac = (tenThousandths % 10000).toString().padStart(4, '0')
                "$$whole.$frac"
            }
        }
    }
}
