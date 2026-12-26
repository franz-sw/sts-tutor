package de.franzsw.ststutor.core.pricing

import de.franzsw.ststutor.core.domain.ReasoningEffort

/**
 * Built-in reasoning-effort support for bundled models, mirroring the vendor
 * capability matrix (see `openspec/changes/add-selectable-reasoning-effort/design.md`).
 *
 * Models absent from the table — including custom models — report no support.
 * An explicit empty set means the model accepts no reasoning-effort parameter
 * at all. Lookup tolerates OpenRouter-style vendor prefixes (`openai/gpt-5.4`,
 * `x-ai/grok-4.7`) by falling back to the unprefixed model ID.
 */
object BuiltInReasoningSupport {

    private val grokVoiceScale = setOf(ReasoningEffort.NONE, ReasoningEffort.HIGH)
    private val openAiRealtimeScale = setOf(
        ReasoningEffort.MINIMAL,
        ReasoningEffort.LOW,
        ReasoningEffort.MEDIUM,
        ReasoningEffort.HIGH,
        ReasoningEffort.XHIGH,
    )

    private val byModelId: Map<String, Set<ReasoningEffort>> = mapOf(
        // xAI Grok Voice (realtime) — binary scale: "high" (default) / "none".
        "grok-voice-3.0" to grokVoiceScale,
        "grok-voice-latest" to grokVoiceScale,
        "grok-voice" to grokVoiceScale,

        // xAI Text — grok-4.7/4.6 reject "none" (mandatory reasoning);
        // grok-4.5 has no real "xhigh" (treated as "high" upstream);
        // grok-4.3 accepts only none/low/medium; grok-4.20-* reject the
        // reasoning_effort parameter entirely.
        "grok-4.7" to setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH),
        "grok-4.6" to setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH, ReasoningEffort.XHIGH),
        "grok-4.5" to setOf(ReasoningEffort.LOW, ReasoningEffort.MEDIUM, ReasoningEffort.HIGH),
        "grok-4.3" to setOf(ReasoningEffort.NONE, ReasoningEffort.LOW, ReasoningEffort.MEDIUM),
        "grok-4.20-non-reasoning" to emptySet(),
        "grok-4.20-reasoning" to emptySet(),

        // OpenAI Realtime Voice — "minimal"…"xhigh"; no reasoning-off value.
        "gpt-realtime-2.1" to openAiRealtimeScale,
        "gpt-realtime-2.1-mini" to openAiRealtimeScale,

        // OpenAI Text — gpt-5.4 family accepts none/low/medium/high/xhigh but
        // rejects "minimal"; gpt-6.3-astra/gpt-6.2-sol reject "none";
        // gpt-6-luna accepts none…max ("max" is not offered by this app).
        "gpt-5.4-mini" to setOf(
            ReasoningEffort.NONE,
            ReasoningEffort.LOW,
            ReasoningEffort.MEDIUM,
            ReasoningEffort.HIGH,
            ReasoningEffort.XHIGH,
        ),
        "gpt-5.4" to setOf(
            ReasoningEffort.NONE,
            ReasoningEffort.LOW,
            ReasoningEffort.MEDIUM,
            ReasoningEffort.HIGH,
            ReasoningEffort.XHIGH,
        ),
        "gpt-6.3-astra" to setOf(
            ReasoningEffort.LOW,
            ReasoningEffort.MEDIUM,
            ReasoningEffort.HIGH,
            ReasoningEffort.XHIGH,
        ),
        "gpt-6.2-sol" to setOf(
            ReasoningEffort.LOW,
            ReasoningEffort.MEDIUM,
            ReasoningEffort.HIGH,
            ReasoningEffort.XHIGH,
        ),
        "gpt-6-luna" to setOf(
            ReasoningEffort.NONE,
            ReasoningEffort.LOW,
            ReasoningEffort.MEDIUM,
            ReasoningEffort.HIGH,
            ReasoningEffort.XHIGH,
        ),
    )

    fun supportedEfforts(modelId: String): Set<ReasoningEffort> {
        val id = modelId.trim()
        return byModelId[id] ?: byModelId[id.substringAfterLast('/')] ?: emptySet()
    }
}
