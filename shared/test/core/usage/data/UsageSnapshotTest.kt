package de.franzsw.ststutor.core.usage.data

import de.franzsw.ststutor.core.presentation.design_system.format.formatUsageDuration
import de.franzsw.ststutor.core.usage.domain.ModelUsage
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class UsageSnapshotTest {

    private val utc = TimeZone.UTC

    @Test
    fun addIncrementsDailyMonthlyAndTotalForModel() {
        val day1 = Instant.parse("2026-11-15T10:00:00Z")
        val afterFirst = UsageSnapshot()
            .add("grok-voice-3.0", 45L, day1, utc)
            .add("grok-voice-3.0", 30L, day1, utc)
            .add("grok-voice-latest", 120L, day1, utc)

        assertEquals(
            listOf(
                ModelUsage(
                    modelName = "grok-voice-latest",
                    dailySeconds = 120L,
                    monthlySeconds = 120L,
                    totalSeconds = 120L,
                ),
                ModelUsage(
                    modelName = "grok-voice-3.0",
                    dailySeconds = 75L,
                    monthlySeconds = 75L,
                    totalSeconds = 75L,
                ),
            ),
            afterFirst.toModelUsageList(),
        )
    }

    @Test
    fun dayRolloverWithinSameMonthResetsDailyOnly() {
        val day1 = Instant.parse("2026-11-15T23:50:00Z")
        val day2 = Instant.parse("2026-11-16T08:00:00Z")

        val snapshot = UsageSnapshot()
            .add("grok-voice-3.0", 90L, day1, utc)
            .effectiveFor(day2, utc)

        assertEquals(
            listOf(
                ModelUsage(
                    modelName = "grok-voice-3.0",
                    dailySeconds = 0L,
                    monthlySeconds = 90L,
                    totalSeconds = 90L,
                ),
            ),
            snapshot.toModelUsageList(),
        )

        val afterDay2Add = snapshot.add("grok-voice-3.0", 30L, day2, utc)
        assertEquals(
            listOf(
                ModelUsage(
                    modelName = "grok-voice-3.0",
                    dailySeconds = 30L,
                    monthlySeconds = 120L,
                    totalSeconds = 120L,
                ),
            ),
            afterDay2Add.toModelUsageList(),
        )
    }

    @Test
    fun monthRolloverResetsDailyAndMonthlyPreservingTotal() {
        val nov = Instant.parse("2026-11-30T22:00:00Z")
        val dec = Instant.parse("2026-12-01T09:00:00Z")

        val snapshot = UsageSnapshot()
            .add("grok-voice-3.0", 200L, nov, utc)
            .add("grok-voice-3.0", 25L, dec, utc)

        assertEquals(
            listOf(
                ModelUsage(
                    modelName = "grok-voice-3.0",
                    dailySeconds = 25L,
                    monthlySeconds = 25L,
                    totalSeconds = 225L,
                ),
            ),
            snapshot.toModelUsageList(),
        )
    }

    @Test
    fun nonPositiveSecondsOrBlankModelAreIgnored() {
        val now = Instant.parse("2026-11-15T10:00:00Z")
        val snapshot = UsageSnapshot()
            .add("grok-voice-3.0", 0L, now, utc)
            .add("grok-voice-3.0", -5L, now, utc)
            .add("   ", 50L, now, utc)

        assertEquals(emptyList(), snapshot.toModelUsageList())
    }

    @Test
    fun formatUsageDurationFormatsSecondsMinutesAndHours() {
        assertEquals("0s", formatUsageDuration(0L))
        assertEquals("45s", formatUsageDuration(45L))
        assertEquals("2m 05s", formatUsageDuration(125L))
        assertEquals("1h 01m 05s", formatUsageDuration(3665L))
    }
}
