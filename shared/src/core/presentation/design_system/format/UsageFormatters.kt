package de.franzsw.ststutor.core.presentation.design_system.format

import kotlin.math.roundToLong

fun formatUsdCost(usd: Double): String {
    if (!usd.isFinite() || usd <= 0.0) return "$0.00"
    return when {
        usd >= 0.01 -> {
            val cents = (usd * 100.0).roundToLong()
            "$${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
        }
        else -> {
            val tenThousandths = (usd * 10000.0).roundToLong().coerceAtLeast(1L)
            val whole = tenThousandths / 10000
            val frac = (tenThousandths % 10000).toString().padStart(4, '0')
            "$$whole.$frac"
        }
    }
}

fun formatCompactCount(count: Long): String {
    val safe = count.coerceAtLeast(0L)
    val raw = safe.toString()
    if (raw.length <= 3) return raw
    val sb = StringBuilder()
    var groupCount = 0
    for (i in raw.length - 1 downTo 0) {
        sb.append(raw[i])
        groupCount++
        if (groupCount % 3 == 0 && i != 0) {
            sb.append(',')
        }
    }
    return sb.reverse().toString()
}
