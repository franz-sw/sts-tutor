package de.franzsw.ststutor.core.usage.data

import de.franzsw.ststutor.core.usage.domain.CategoryModelUsage
import de.franzsw.ststutor.core.usage.domain.UsageCategory
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Instant

data class UsageSnapshot(
    val dailyDate: String = "",
    val dailyByKey: Map<String, UsageMetrics> = emptyMap(),
    val monthKey: String = "",
    val monthlyByKey: Map<String, UsageMetrics> = emptyMap(),
    val totalByKey: Map<String, UsageMetrics> = emptyMap(),
) {
    fun effectiveFor(
        now: Instant,
        timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
    ): UsageSnapshot {
        val localDate = now.toLocalDateTime(timeZone).date
        val todayKey = localDate.toString()
        val currentMonthKey = todayKey.substring(0, 7)
        return copy(
            dailyDate = todayKey,
            dailyByKey = if (dailyDate == todayKey) dailyByKey else emptyMap(),
            monthKey = currentMonthKey,
            monthlyByKey = if (monthKey == currentMonthKey) monthlyByKey else emptyMap(),
        )
    }

    fun add(
        category: UsageCategory,
        modelName: String,
        metrics: UsageMetrics,
        now: Instant,
        timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
    ): UsageSnapshot {
        val trimmedModel = modelName.trim()
        val sanitized = metrics.sanitized()
        if (trimmedModel.isEmpty() || sanitized.isZero) return this

        val key = keyFor(category, trimmedModel)
        val current = effectiveFor(now = now, timeZone = timeZone)
        val updatedDaily = current.dailyByKey.toMutableMap().apply {
            this[key] = (this[key] ?: UsageMetrics()) + sanitized
        }
        val updatedMonthly = current.monthlyByKey.toMutableMap().apply {
            this[key] = (this[key] ?: UsageMetrics()) + sanitized
        }
        val updatedTotal = current.totalByKey.toMutableMap().apply {
            this[key] = (this[key] ?: UsageMetrics()) + sanitized
        }
        return current.copy(
            dailyByKey = updatedDaily,
            monthlyByKey = updatedMonthly,
            totalByKey = updatedTotal,
        )
    }

    fun toCategoryModelUsageList(): List<CategoryModelUsage> {
        val keys = (dailyByKey.keys + monthlyByKey.keys + totalByKey.keys).distinct()
        return keys.mapNotNull { key ->
            val (category, modelName) = parseKey(key) ?: return@mapNotNull null
            CategoryModelUsage(
                category = category,
                modelName = modelName,
                daily = dailyByKey[key] ?: UsageMetrics(),
                monthly = monthlyByKey[key] ?: UsageMetrics(),
                total = totalByKey[key] ?: UsageMetrics(),
            )
        }.sortedWith(
            compareBy<CategoryModelUsage> { it.category.ordinal }
                .thenByDescending { it.total.costUsd }
                .thenByDescending { it.total.seconds }
                .thenByDescending { it.total.totalTokens }
                .thenBy { it.modelName },
        )
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
        }

        fun keyFor(category: UsageCategory, modelName: String): String =
            "${category.name}:${modelName.trim()}"

        fun parseKey(key: String): Pair<UsageCategory, String>? {
            val separatorIndex = key.indexOf(':')
            if (separatorIndex <= 0 || separatorIndex >= key.lastIndex) return null
            val categoryName = key.substring(0, separatorIndex)
            val modelName = key.substring(separatorIndex + 1).trim()
            if (modelName.isEmpty()) return null
            val category = UsageCategory.entries.firstOrNull { it.name == categoryName } ?: return null
            return category to modelName
        }

        fun encodeMetricsMap(map: Map<String, UsageMetrics>): String = json.encodeToString(map)

        fun decodeMetricsMap(raw: String?): Map<String, UsageMetrics> {
            if (raw.isNullOrBlank()) return emptyMap()
            return try {
                json.decodeFromString<Map<String, UsageMetrics>>(raw)
                    .filterKeys { parseKey(it) != null }
                    .mapValues { (_, v) -> v.sanitized() }
            } catch (_: SerializationException) {
                emptyMap()
            } catch (_: IllegalArgumentException) {
                emptyMap()
            }
        }

        fun decodeLegacySecondsMap(raw: String?): Map<String, Long> {
            if (raw.isNullOrBlank()) return emptyMap()
            return try {
                json.decodeFromString<Map<String, Long>>(raw)
                    .filterKeys { it.isNotBlank() }
                    .mapValues { (_, v) -> v.coerceAtLeast(0L) }
            } catch (_: SerializationException) {
                emptyMap()
            } catch (_: IllegalArgumentException) {
                emptyMap()
            }
        }

        fun migrateLegacyMap(
            newRaw: String?,
            legacyRaw: String?,
        ): Map<String, UsageMetrics> {
            val decodedNew = decodeMetricsMap(newRaw)
            if (decodedNew.isNotEmpty() || !newRaw.isNullOrBlank()) {
                return decodedNew
            }
            val legacy = decodeLegacySecondsMap(legacyRaw)
            if (legacy.isEmpty()) return emptyMap()
            return legacy.entries.associate { (modelName, seconds) ->
                keyFor(UsageCategory.STS, modelName) to UsageMetrics(seconds = seconds)
            }
        }
    }
}
