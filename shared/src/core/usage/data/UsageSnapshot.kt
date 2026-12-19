package de.franzsw.ststutor.core.usage.data

import de.franzsw.ststutor.core.usage.domain.ModelUsage
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlin.time.Instant

data class UsageSnapshot(
    val dailyDate: String = "",
    val dailyByModel: Map<String, Long> = emptyMap(),
    val monthKey: String = "",
    val monthlyByModel: Map<String, Long> = emptyMap(),
    val totalByModel: Map<String, Long> = emptyMap(),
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
            dailyByModel = if (dailyDate == todayKey) dailyByModel else emptyMap(),
            monthKey = currentMonthKey,
            monthlyByModel = if (monthKey == currentMonthKey) monthlyByModel else emptyMap(),
        )
    }

    fun add(
        modelName: String,
        seconds: Long,
        now: Instant,
        timeZone: TimeZone = TimeZoneContext.System.currentTimeZone(),
    ): UsageSnapshot {
        val trimmedModel = modelName.trim()
        if (trimmedModel.isEmpty() || seconds <= 0L) return this

        val current = effectiveFor(now = now, timeZone = timeZone)
        val updatedDaily = current.dailyByModel.toMutableMap().apply {
            this[trimmedModel] = (this[trimmedModel] ?: 0L) + seconds
        }
        val updatedMonthly = current.monthlyByModel.toMutableMap().apply {
            this[trimmedModel] = (this[trimmedModel] ?: 0L) + seconds
        }
        val updatedTotal = current.totalByModel.toMutableMap().apply {
            this[trimmedModel] = (this[trimmedModel] ?: 0L) + seconds
        }
        return current.copy(
            dailyByModel = updatedDaily,
            monthlyByModel = updatedMonthly,
            totalByModel = updatedTotal,
        )
    }

    fun toModelUsageList(): List<ModelUsage> {
        val models = (dailyByModel.keys + monthlyByModel.keys + totalByModel.keys).distinct()
        return models.map { model ->
            ModelUsage(
                modelName = model,
                dailySeconds = dailyByModel[model] ?: 0L,
                monthlySeconds = monthlyByModel[model] ?: 0L,
                totalSeconds = totalByModel[model] ?: 0L,
            )
        }.sortedWith(
            compareByDescending<ModelUsage> { it.totalSeconds }
                .thenBy { it.modelName },
        )
    }

    companion object {
        private val json = Json {
            ignoreUnknownKeys = true
        }

        fun encodeMap(map: Map<String, Long>): String = json.encodeToString(map)

        fun decodeMap(raw: String?): Map<String, Long> {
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
    }
}
