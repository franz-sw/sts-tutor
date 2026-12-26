package de.franzsw.ststutor.livetutor.data

import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.livetutor.domain.VoiceSessionConfig
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class OpenRouterRealtimeProtocolTest {

    private fun sessionFor(effort: ReasoningEffort) = openRouterJson.parseToJsonElement(
        openRouterJson.encodeToString(
            buildOpenRouterSessionUpdateEvent(
                VoiceSessionConfig(
                    apiKey = "or-key",
                    modelName = "x-ai/grok-voice",
                    systemInstructions = "Tutor",
                    reasoningEffort = effort,
                ),
            ),
        ),
    ).jsonObject["session"]!!.jsonObject

    private fun effortWire(session: kotlinx.serialization.json.JsonObject): String? =
        session["reasoning"]?.jsonObject?.get("effort")?.jsonPrimitive?.content

    @Test
    fun autoAndDefaultOmitReasoningField() {
        assertFalse(sessionFor(ReasoningEffort.AUTO).containsKey("reasoning"))
        val defaultSession = openRouterJson.parseToJsonElement(
            openRouterJson.encodeToString(
                buildOpenRouterSessionUpdateEvent(
                    VoiceSessionConfig(
                        apiKey = "or-key",
                        modelName = "x-ai/grok-voice",
                        systemInstructions = "Tutor",
                    ),
                ),
            ),
        ).jsonObject["session"]!!.jsonObject
        assertFalse(defaultSession.containsKey("reasoning"))
    }

    @Test
    fun mapsEffortsOntoOpenRouterLowMediumHighScale() {
        assertEquals("low", effortWire(sessionFor(ReasoningEffort.LOW)))
        assertEquals("medium", effortWire(sessionFor(ReasoningEffort.MEDIUM)))
        assertEquals("high", effortWire(sessionFor(ReasoningEffort.HIGH)))
        assertEquals("high", effortWire(sessionFor(ReasoningEffort.XHIGH)))
    }

    @Test
    fun offScaleEffortsAreNeverSentVerbatim() {
        val minimalWire = effortWire(sessionFor(ReasoningEffort.MINIMAL))
        assertTrue(minimalWire == null || minimalWire == "low", "Minimal must clamp to low or omit, was $minimalWire")

        val noneWire = effortWire(sessionFor(ReasoningEffort.NONE))
        assertTrue(noneWire == null || noneWire == "low", "None must clamp to low or omit, was $noneWire")

        val xHighWire = effortWire(sessionFor(ReasoningEffort.XHIGH))
        assertEquals("high", xHighWire)
    }
}
