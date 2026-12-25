package de.franzsw.ststutor.core.pricing

import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CostCalculatorTest {

    @Test
    fun providerReportedCostTakesPrecedenceOverAllRates() {
        val custom = ModelPricing(inputUsdPer1M = 99.0, outputUsdPer1M = 99.0)
        val cached = ModelPricing(inputUsdPer1M = 50.0, outputUsdPer1M = 50.0)
        val cost = CostCalculator.calculateCostUsd(
            modelId = "grok-4.7",
            metrics = UsageMetrics(inputTokens = 1_000_000L, outputTokens = 1_000_000L),
            reportedCostUsd = 0.0123,
            customPricing = custom,
            cachedOpenRouterPricing = cached,
        )
        assertEquals(0.0123, cost!!, 1e-9)
    }

    @Test
    fun customPricingOverridesCachedAndBuiltInRates() {
        val custom = ModelPricing(inputUsdPer1M = 5.0, outputUsdPer1M = 15.0)
        val cached = ModelPricing(inputUsdPer1M = 1.0, outputUsdPer1M = 2.0)
        val cost = CostCalculator.calculateCostUsd(
            modelId = "grok-4.7",
            metrics = UsageMetrics(inputTokens = 1_000_000L, outputTokens = 500_000L),
            customPricing = custom,
            cachedOpenRouterPricing = cached,
        )
        assertEquals(12.5, cost!!, 1e-9)
    }

    @Test
    fun cachedOpenRouterPricingOverridesBuiltInRates() {
        val cached = ModelPricing(inputUsdPer1M = 1.0, outputUsdPer1M = 4.0)
        val cost = CostCalculator.calculateCostUsd(
            modelId = "grok-4.7",
            metrics = UsageMetrics(inputTokens = 500_000L, outputTokens = 250_000L),
            cachedOpenRouterPricing = cached,
        )
        assertEquals(1.5, cost!!, 1e-9)
    }

    @Test
    fun builtInRatesComputeVoicePerMinuteAudioTokensAndTtsPerChar() {
        val grokVoiceCost = CostCalculator.calculateCostUsd(
            modelId = "grok-voice-3.0",
            metrics = UsageMetrics(seconds = 90L),
        )
        assertEquals(0.075, grokVoiceCost!!, 1e-9)

        val gptRealtimeCost = CostCalculator.calculateCostUsd(
            modelId = "gpt-realtime-2.1",
            metrics = UsageMetrics(
                inputTokens = 100_000L,
                outputTokens = 50_000L,
                audioInputTokens = 100_000L,
                audioOutputTokens = 50_000L,
            ),
        )
        // 0.4 + 0.8 + 3.2 + 3.2 = 7.6
        assertEquals(7.6, gptRealtimeCost!!, 1e-9)

        val ttsCost = CostCalculator.calculateCostUsd(
            modelId = "elevenlabs/eleven-flash-v2.5",
            metrics = UsageMetrics(characters = 2_000L),
        )
        assertEquals(0.03, ttsCost!!, 1e-9)
    }

    @Test
    fun unknownModelWithoutPricingReturnsNull() {
        val cost = CostCalculator.calculateCostUsd(
            modelId = "custom/unknown-model",
            metrics = UsageMetrics(inputTokens = 1000L, outputTokens = 500L),
        )
        assertNull(cost)
    }

    @Test
    fun invalidReportedCostIsIgnoredAndFallsBackToPricing() {
        val cost = CostCalculator.calculateCostUsd(
            modelId = "grok-voice-3.0",
            metrics = UsageMetrics(seconds = 60L),
            reportedCostUsd = Double.NaN,
        )
        assertEquals(0.05, cost!!, 1e-9)
    }
}
