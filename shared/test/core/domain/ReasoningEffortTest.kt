package de.franzsw.ststutor.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class ReasoningEffortTest {

    @Test
    fun wireNamesAreLowercaseForEveryValue() {
        assertEquals("auto", ReasoningEffort.AUTO.wireName)
        assertEquals("none", ReasoningEffort.NONE.wireName)
        assertEquals("minimal", ReasoningEffort.MINIMAL.wireName)
        assertEquals("low", ReasoningEffort.LOW.wireName)
        assertEquals("medium", ReasoningEffort.MEDIUM.wireName)
        assertEquals("high", ReasoningEffort.HIGH.wireName)
        assertEquals("xhigh", ReasoningEffort.XHIGH.wireName)
    }

    @Test
    fun fromWireNameRoundTripsEveryValue() {
        ReasoningEffort.entries.forEach { effort ->
            assertEquals(effort, ReasoningEffort.fromWireName(effort.wireName))
            assertEquals(effort, ReasoningEffort.fromWireName(effort.name))
        }
    }

    @Test
    fun fromWireNameFallsBackToAutoForAbsentBlankAndUnknownValues() {
        assertEquals(ReasoningEffort.AUTO, ReasoningEffort.fromWireName(null))
        assertEquals(ReasoningEffort.AUTO, ReasoningEffort.fromWireName(""))
        assertEquals(ReasoningEffort.AUTO, ReasoningEffort.fromWireName("  "))
        assertEquals(ReasoningEffort.AUTO, ReasoningEffort.fromWireName("max"))
        assertEquals(ReasoningEffort.AUTO, ReasoningEffort.fromWireName("bogus"))
    }

    @Test
    fun fromWireNameIsTrimmedAndCaseInsensitive() {
        assertEquals(ReasoningEffort.HIGH, ReasoningEffort.fromWireName(" High "))
        assertEquals(ReasoningEffort.XHIGH, ReasoningEffort.fromWireName("XHIGH"))
    }
}
