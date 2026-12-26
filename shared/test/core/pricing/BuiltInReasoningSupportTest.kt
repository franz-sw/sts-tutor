package de.franzsw.ststutor.core.pricing

import de.franzsw.ststutor.core.domain.ReasoningEffort
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BuiltInReasoningSupportTest {

    @Test
    fun grokTextModelsFollowVendorMatrix() {
        assertEquals(
            setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH),
            BuiltInReasoningSupport.supportedEfforts("grok-4.7"),
        )
        assertEquals(
            setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH),
            BuiltInReasoningSupport.supportedEfforts("grok-4.6"),
        )
        assertEquals(
            setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
            BuiltInReasoningSupport.supportedEfforts("grok-4.5"),
        )
        assertEquals(
            setOf(ReasoningEffort.NONE, ReasoningEffort.LOW, ReasoningEffort.MEDIUM),
            BuiltInReasoningSupport.supportedEfforts("grok-4.3"),
        )
    }

    @Test
    fun grok420VariantsRejectReasoningEffortEntirely() {
        assertTrue(BuiltInReasoningSupport.supportedEfforts("grok-4.20-non-reasoning").isEmpty())
        assertTrue(BuiltInReasoningSupport.supportedEfforts("grok-4.20-reasoning").isEmpty())
    }

    @Test
    fun openAiTextModelsFollowVendorMatrix() {
        val gpt54 = BuiltInReasoningSupport.supportedEfforts("gpt-5.4")
        assertEquals(
            setOf(
                ReasoningEffort.NONE,
                ReasoningEffort.LOW,
                ReasoningEffort.MEDIUM,
                ReasoningEffort.HIGH,
                ReasoningEffort.XHIGH,
            ),
            gpt54,
        )
        assertTrue(ReasoningEffort.MINIMAL !in gpt54)
        assertEquals(gpt54, BuiltInReasoningSupport.supportedEfforts("gpt-5.4-mini"))

        listOf("gpt-6.3-astra", "gpt-6.2-sol").forEach { modelId ->
            val supported = BuiltInReasoningSupport.supportedEfforts(modelId)
            assertTrue(ReasoningEffort.NONE !in supported, modelId)
            assertTrue(ReasoningEffort.LOW in supported, modelId)
            assertTrue(ReasoningEffort.XHIGH in supported, modelId)
        }

        val luna = BuiltInReasoningSupport.supportedEfforts("gpt-6-luna")
        assertTrue(ReasoningEffort.NONE in luna)
        assertTrue(ReasoningEffort.XHIGH in luna)
    }

    @Test
    fun voiceModelsFollowRealtimeScales() {
        assertEquals(
            setOf(ReasoningEffort.NONE, ReasoningEffort.HIGH),
            BuiltInReasoningSupport.supportedEfforts("grok-voice-3.0"),
        )
        assertEquals(
            setOf(ReasoningEffort.NONE, ReasoningEffort.HIGH),
            BuiltInReasoningSupport.supportedEfforts("grok-voice-latest"),
        )
        val realtime = setOf(
            ReasoningEffort.MINIMAL,
            ReasoningEffort.LOW,
            ReasoningEffort.MEDIUM,
            ReasoningEffort.HIGH,
            ReasoningEffort.XHIGH,
        )
        assertEquals(realtime, BuiltInReasoningSupport.supportedEfforts("gpt-realtime-2.1"))
        assertEquals(realtime, BuiltInReasoningSupport.supportedEfforts("gpt-realtime-2.1-mini"))
    }

    @Test
    fun vendorPrefixedIdsResolveToUnprefixedEntry() {
        assertEquals(
            BuiltInReasoningSupport.supportedEfforts("gpt-5.4-mini"),
            BuiltInReasoningSupport.supportedEfforts("openai/gpt-5.4-mini"),
        )
        assertEquals(
            BuiltInReasoningSupport.supportedEfforts("grok-4.7"),
            BuiltInReasoningSupport.supportedEfforts("x-ai/grok-4.7"),
        )
        assertEquals(
            setOf(ReasoningEffort.NONE, ReasoningEffort.HIGH),
            BuiltInReasoningSupport.supportedEfforts("x-ai/grok-voice"),
        )
        assertEquals(
            BuiltInReasoningSupport.supportedEfforts("gpt-realtime-2.1"),
            BuiltInReasoningSupport.supportedEfforts("openai/gpt-realtime-2.1"),
        )
    }

    @Test
    fun unknownAndCustomModelsReportNoSupport() {
        assertTrue(BuiltInReasoningSupport.supportedEfforts("some-custom-model").isEmpty())
        assertTrue(BuiltInReasoningSupport.supportedEfforts("").isEmpty())
    }
}
