package de.franzsw.ststutor.core.pricing

object BuiltInModelRates {

    private val byModelId: Map<String, ModelPricing> = mapOf(
        // xAI Voice — source: https://docs.x.ai/developers/pricing (accessed 2026-12-25)
        "grok-voice-3.0" to ModelPricing(perMinuteUsd = 0.08),
        "grok-voice-latest" to ModelPricing(perMinuteUsd = 0.08),
        "x-ai/grok-voice" to ModelPricing(perMinuteUsd = 0.08),

        // xAI Text — source: https://docs.grok.com/developers/pricing (accessed 2026-12-25)
        "grok-4.7" to ModelPricing(inputUsdPer1M = 2.0, outputUsdPer1M = 6.0),
        "grok-4.6" to ModelPricing(inputUsdPer1M = 2.0, outputUsdPer1M = 6.0),
        "grok-4.5" to ModelPricing(inputUsdPer1M = 2.0, outputUsdPer1M = 6.0),
        "grok-4.3" to ModelPricing(inputUsdPer1M = 1.25, outputUsdPer1M = 2.50),
        "grok-4.20-non-reasoning" to ModelPricing(inputUsdPer1M = 1.25, outputUsdPer1M = 2.50),
        "grok-4.20-reasoning" to ModelPricing(inputUsdPer1M = 1.25, outputUsdPer1M = 2.50),

        // OpenAI Realtime Voice — source: https://developers.openai.com/api/docs/pricing (accessed 2026-12-25)
        "gpt-realtime-2.1" to ModelPricing(
            inputUsdPer1M = 4.0,
            outputUsdPer1M = 24.0,
            audioInputUsdPer1M = 32.0,
            audioOutputUsdPer1M = 64.0,
        ),
        "gpt-realtime-2.1-mini" to ModelPricing(
            inputUsdPer1M = 0.60,
            outputUsdPer1M = 2.40,
            audioInputUsdPer1M = 10.0,
            audioOutputUsdPer1M = 20.0,
        ),
        "openai/gpt-realtime-2.1" to ModelPricing(
            inputUsdPer1M = 4.0,
            outputUsdPer1M = 24.0,
            audioInputUsdPer1M = 32.0,
            audioOutputUsdPer1M = 64.0,
        ),
        "openai/gpt-realtime-2.1-mini" to ModelPricing(
            inputUsdPer1M = 0.60,
            outputUsdPer1M = 2.40,
            audioInputUsdPer1M = 10.0,
            audioOutputUsdPer1M = 20.0,
        ),

        // OpenAI Text — source: https://developers.openai.com/api/docs/pricing (accessed 2026-12-25)
        "gpt-5.4-mini" to ModelPricing(inputUsdPer1M = 0.75, outputUsdPer1M = 4.50),
        "gpt-5.4" to ModelPricing(inputUsdPer1M = 2.50, outputUsdPer1M = 15.0),
        "gpt-6.3-astra" to ModelPricing(inputUsdPer1M = 8.0, outputUsdPer1M = 40.0),
        "gpt-6.2-sol" to ModelPricing(inputUsdPer1M = 2.0, outputUsdPer1M = 10.0),
        "gpt-6-luna" to ModelPricing(inputUsdPer1M = 0.10, outputUsdPer1M = 0.50),

        // OpenRouter STT defaults — sources: https://openrouter.ai/elevenlabs/scribe-v3, https://openrouter.ai/deepgram/nova-3 (accessed 2026-12-25)
        "elevenlabs/scribe-v3" to ModelPricing(perMinuteUsd = 0.00336),
        "deepgram/nova-3" to ModelPricing(perMinuteUsd = 0.0043),

        // OpenRouter TTS defaults — sources: https://openrouter.ai/elevenlabs/eleven-flash-v2.5, https://openrouter.ai/elevenlabs/eleven-v4-turbo (accessed 2026-12-25)
        "elevenlabs/eleven-flash-v2.5" to ModelPricing(per1KCharsUsd = 0.04),
        "elevenlabs/eleven-v4-turbo" to ModelPricing(per1KCharsUsd = 0.04),
    )

    fun lookup(modelId: String): ModelPricing? = byModelId[modelId.trim()]
}
