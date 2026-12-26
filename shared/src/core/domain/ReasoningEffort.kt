package de.franzsw.ststutor.core.domain

/**
 * Vendor-agnostic reasoning-effort selection shared by the Live Tutor STS,
 * summarization, and Chat agent roles.
 *
 * [AUTO] means "omit the reasoning parameter and use the provider/model
 * default"; it is never sent on the wire. Every other value maps to its
 * lowercase [wireName] on provider wire formats that support it.
 */
enum class ReasoningEffort(val wireName: String, val label: String) {
    AUTO(wireName = "auto", label = "Auto"),
    NONE(wireName = "none", label = "None"),
    MINIMAL(wireName = "minimal", label = "Minimal"),
    LOW(wireName = "low", label = "Low"),
    MEDIUM(wireName = "medium", label = "Medium"),
    HIGH(wireName = "high", label = "High"),
    XHIGH(wireName = "xhigh", label = "XHigh"),
    ;

    companion object {
        /**
         * Decodes a persisted or provider-reported wire name, falling back to
         * [AUTO] for absent, blank, or unknown values (e.g. provider-only
         * levels such as `max`, which this app does not offer).
         */
        fun fromWireName(wireName: String?): ReasoningEffort =
            entries.firstOrNull {
                it.wireName.equals(wireName?.trim(), ignoreCase = true) ||
                    it.name.equals(wireName?.trim(), ignoreCase = true)
            } ?: AUTO
    }
}
