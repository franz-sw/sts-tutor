package de.franzsw.ststutor.core.pricing

import de.franzsw.ststutor.core.usage.domain.UsageMetrics

object CostCalculator {

    /**
     * Resolves the effective [ModelPricing] using precedence:
     * 1. Custom model rates
     * 2. Cached OpenRouter catalog pricing
     * 3. Bundled [BuiltInModelRates]
     * 4. `null` (unpriced)
     */
    fun resolvePricing(
        modelId: String,
        customPricing: ModelPricing? = null,
        cachedOpenRouterPricing: ModelPricing? = null,
    ): ModelPricing? =
        customPricing?.takeIf { it.hasAnyRate }
            ?: cachedOpenRouterPricing?.takeIf { it.hasAnyRate }
            ?: BuiltInModelRates.lookup(modelId)?.takeIf { it.hasAnyRate }

    /**
     * Computes USD cost using precedence:
     * 1. Provider-reported [reportedCostUsd]
     * 2. [customPricing]
     * 3. [cachedOpenRouterPricing]
     * 4. [BuiltInModelRates]
     * 5. `null` (unpriced)
     */
    fun calculateCostUsd(
        modelId: String,
        metrics: UsageMetrics,
        reportedCostUsd: Double? = null,
        customPricing: ModelPricing? = null,
        cachedOpenRouterPricing: ModelPricing? = null,
    ): Double? {
        if (reportedCostUsd != null && reportedCostUsd.isFinite() && reportedCostUsd >= 0.0) {
            return reportedCostUsd
        }
        val pricing = resolvePricing(
            modelId = modelId,
            customPricing = customPricing,
            cachedOpenRouterPricing = cachedOpenRouterPricing,
        ) ?: return null

        return computeFromPricing(metrics = metrics, pricing = pricing)
    }

    fun computeFromPricing(
        metrics: UsageMetrics,
        pricing: ModelPricing,
    ): Double? {
        if (!pricing.hasAnyRate) return null
        val sanitized = metrics.sanitized()
        var total = 0.0

        val hasTokenRates = pricing.inputUsdPer1M != null ||
            pricing.outputUsdPer1M != null ||
            pricing.audioInputUsdPer1M != null ||
            pricing.audioOutputUsdPer1M != null

        if (sanitized.inputTokens > 0L && pricing.inputUsdPer1M != null && pricing.inputUsdPer1M >= 0.0) {
            total += (sanitized.inputTokens / 1_000_000.0) * pricing.inputUsdPer1M
        }
        if (sanitized.outputTokens > 0L && pricing.outputUsdPer1M != null && pricing.outputUsdPer1M >= 0.0) {
            total += (sanitized.outputTokens / 1_000_000.0) * pricing.outputUsdPer1M
        }
        val effectiveAudioInRate = pricing.audioInputUsdPer1M ?: pricing.inputUsdPer1M
        if (sanitized.audioInputTokens > 0L && effectiveAudioInRate != null && effectiveAudioInRate >= 0.0) {
            total += (sanitized.audioInputTokens / 1_000_000.0) * effectiveAudioInRate
        }
        val effectiveAudioOutRate = pricing.audioOutputUsdPer1M ?: pricing.outputUsdPer1M
        if (sanitized.audioOutputTokens > 0L && effectiveAudioOutRate != null && effectiveAudioOutRate >= 0.0) {
            total += (sanitized.audioOutputTokens / 1_000_000.0) * effectiveAudioOutRate
        }
        if (sanitized.characters > 0L && pricing.per1KCharsUsd != null && pricing.per1KCharsUsd >= 0.0) {
            total += (sanitized.characters / 1_000.0) * pricing.per1KCharsUsd
        }
        val perMinuteRate = pricing.perMinuteUsd
        val shouldApplyPerMinute = perMinuteRate != null &&
            perMinuteRate >= 0.0 &&
            (!hasTokenRates || sanitized.totalTokens == 0L)
        if (sanitized.seconds > 0L && shouldApplyPerMinute) {
            total += (sanitized.seconds / 60.0) * perMinuteRate
        }
        if (pricing.perRequestUsd != null && pricing.perRequestUsd >= 0.0) {
            total += pricing.perRequestUsd
        }
        return if (total.isFinite() && total >= 0.0) total else null
    }
}
