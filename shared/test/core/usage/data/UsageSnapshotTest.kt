package de.franzsw.ststutor.core.usage.data

import de.franzsw.ststutor.core.presentation.design_system.format.formatUsageDuration
import de.franzsw.ststutor.core.usage.domain.CategoryModelUsage
import de.franzsw.ststutor.core.usage.domain.UsageCategory
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class UsageSnapshotTest {

    private val utc = TimeZone.UTC

    @Test
    fun addIncrementsDailyMonthlyAndTotalForCategoryAndModel() {
        val day1 = Instant.parse("2026-11-15T10:00:00Z")
        val afterFirst = UsageSnapshot()
            .add(UsageCategory.STS, "grok-voice-3.0", UsageMetrics(seconds = 45L, costUsd = 0.01), day1, utc)
            .add(UsageCategory.STS, "grok-voice-3.0", UsageMetrics(seconds = 30L, costUsd = 0.02), day1, utc)
            .add(UsageCategory.SUMMARIZATION, "grok-4.7", UsageMetrics(inputTokens = 500L, outputTokens = 120L, costUsd = 0.002), day1, utc)
            .add(UsageCategory.CHAT_AGENT, "grok-4.7", UsageMetrics(inputTokens = 200L, outputTokens = 80L, costUsd = 0.001), day1, utc)

        assertEquals(
            listOf(
                CategoryModelUsage(
                    category = UsageCategory.STS,
                    modelName = "grok-voice-3.0",
                    daily = UsageMetrics(seconds = 75L, costUsd = 0.03),
                    monthly = UsageMetrics(seconds = 75L, costUsd = 0.03),
                    total = UsageMetrics(seconds = 75L, costUsd = 0.03),
                ),
                CategoryModelUsage(
                    category = UsageCategory.SUMMARIZATION,
                    modelName = "grok-4.7",
                    daily = UsageMetrics(inputTokens = 500L, outputTokens = 120L, costUsd = 0.002),
                    monthly = UsageMetrics(inputTokens = 500L, outputTokens = 120L, costUsd = 0.002),
                    total = UsageMetrics(inputTokens = 500L, outputTokens = 120L, costUsd = 0.002),
                ),
                CategoryModelUsage(
                    category = UsageCategory.CHAT_AGENT,
                    modelName = "grok-4.7",
                    daily = UsageMetrics(inputTokens = 200L, outputTokens = 80L, costUsd = 0.001),
                    monthly = UsageMetrics(inputTokens = 200L, outputTokens = 80L, costUsd = 0.001),
                    total = UsageMetrics(inputTokens = 200L, outputTokens = 80L, costUsd = 0.001),
                ),
            ),
            afterFirst.toCategoryModelUsageList(),
        )
    }

    @Test
    fun dayRolloverWithinSameMonthResetsDailyOnly() {
        val day1 = Instant.parse("2026-11-15T23:50:00Z")
        val day2 = Instant.parse("2026-11-16T08:00:00Z")

        val snapshot = UsageSnapshot()
            .add(UsageCategory.STS, "grok-voice-3.0", UsageMetrics(seconds = 90L, costUsd = 0.05), day1, utc)
            .effectiveFor(day2, utc)

        assertEquals(
            listOf(
                CategoryModelUsage(
                    category = UsageCategory.STS,
                    modelName = "grok-voice-3.0",
                    daily = UsageMetrics(),
                    monthly = UsageMetrics(seconds = 90L, costUsd = 0.05),
                    total = UsageMetrics(seconds = 90L, costUsd = 0.05),
                ),
            ),
            snapshot.toCategoryModelUsageList(),
        )

        val afterDay2Add = snapshot.add(
            UsageCategory.STS,
            "grok-voice-3.0",
            UsageMetrics(seconds = 30L, costUsd = 0.02),
            day2,
            utc,
        )
        assertEquals(
            listOf(
                CategoryModelUsage(
                    category = UsageCategory.STS,
                    modelName = "grok-voice-3.0",
                    daily = UsageMetrics(seconds = 30L, costUsd = 0.02),
                    monthly = UsageMetrics(seconds = 120L, costUsd = 0.07),
                    total = UsageMetrics(seconds = 120L, costUsd = 0.07),
                ),
            ),
            afterDay2Add.toCategoryModelUsageList(),
        )
    }

    @Test
    fun monthRolloverResetsDailyAndMonthlyPreservingTotal() {
        val nov = Instant.parse("2026-11-30T22:00:00Z")
        val dec = Instant.parse("2026-12-01T09:00:00Z")

        val snapshot = UsageSnapshot()
            .add(UsageCategory.TTS, "elevenlabs/eleven-flash-v2.5", UsageMetrics(characters = 1000L, costUsd = 0.015), nov, utc)
            .add(UsageCategory.TTS, "elevenlabs/eleven-flash-v2.5", UsageMetrics(characters = 250L, costUsd = 0.005), dec, utc)

        assertEquals(
            listOf(
                CategoryModelUsage(
                    category = UsageCategory.TTS,
                    modelName = "elevenlabs/eleven-flash-v2.5",
                    daily = UsageMetrics(characters = 250L, costUsd = 0.005),
                    monthly = UsageMetrics(characters = 250L, costUsd = 0.005),
                    total = UsageMetrics(characters = 1250L, costUsd = 0.02),
                ),
            ),
            snapshot.toCategoryModelUsageList(),
        )
    }

    @Test
    fun legacySecondsMapMigratesCleanlyIntoStsCategory() {
        val legacyJson = """{"grok-voice-3.0":125,"gpt-realtime-1.5":60}"""
        val migrated = UsageSnapshot.migrateLegacyMap(newRaw = null, legacyRaw = legacyJson)

        val snapshot = UsageSnapshot(
            dailyDate = "2026-11-15",
            dailyByKey = migrated,
            monthKey = "2026-11",
            monthlyByKey = migrated,
            totalByKey = migrated,
        )

        assertEquals(
            listOf(
                CategoryModelUsage(
                    category = UsageCategory.STS,
                    modelName = "grok-voice-3.0",
                    daily = UsageMetrics(seconds = 125L),
                    monthly = UsageMetrics(seconds = 125L),
                    total = UsageMetrics(seconds = 125L),
                ),
                CategoryModelUsage(
                    category = UsageCategory.STS,
                    modelName = "gpt-realtime-1.5",
                    daily = UsageMetrics(seconds = 60L),
                    monthly = UsageMetrics(seconds = 60L),
                    total = UsageMetrics(seconds = 60L),
                ),
            ),
            snapshot.toCategoryModelUsageList(),
        )
    }

    @Test
    fun zeroMetricsOrBlankModelAreIgnored() {
        val now = Instant.parse("2026-11-15T10:00:00Z")
        val snapshot = UsageSnapshot()
            .add(UsageCategory.STS, "grok-voice-3.0", UsageMetrics(), now, utc)
            .add(UsageCategory.STS, "grok-voice-3.0", UsageMetrics(seconds = -5L), now, utc)
            .add(UsageCategory.STS, "   ", UsageMetrics(seconds = 50L), now, utc)

        assertEquals(emptyList(), snapshot.toCategoryModelUsageList())
    }

    @Test
    fun formatUsageDurationFormatsSecondsMinutesAndHours() {
        assertEquals("0s", formatUsageDuration(0L))
        assertEquals("45s", formatUsageDuration(45L))
        assertEquals("2m 05s", formatUsageDuration(125L))
        assertEquals("1h 01m 05s", formatUsageDuration(3665L))
    }
}
