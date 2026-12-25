package de.franzsw.ststutor.core.pricing

object BuiltInModelRates {

    private val byModelId: Map<String, ModelPricing> = mapOf(
        // xAI Voice
        "grok-voice-3.0" to ModelPricing(perMinuteUsd = 0.05),
        "grok-voice-latest" to ModelPricing(perMinuteUsd = 0.05),
        "x-ai/grok-voice" to ModelPricing(perMinuteUsd = 0.05),

        // xAI Text
        "grok-4.7" to ModelPricing(inputUsdPer1M = 2.0, outputUsdPer1M = 10.0),
        "grok-4.6" to ModelPricing(inputUsdPer1M = 2.0, outputUsdPer1M = 10.0),
        "grok-4.5" to ModelPricing(inputUsdPer1M = 2.0, outputUsdPer1M = 10.0),
        "grok-4.3" to ModelPricing(inputUsdPer1M = 0.30, outputUsdPer1M = 0.50),
        "grok-4.20-non-reasoning" to ModelPricing(inputUsdPer1M = 2.0, outputUsdPer1M = 6.0),
        "grok-4.20-reasoning" to ModelPricing(inputUsdPer1M = 2.0, outputUsdPer1M = 6.0),

        // OpenAI Realtime Voice
        "gpt-realtime-2.1" to ModelPricing(
            inputUsdPer1M = 4.0,
            outputUsdPer1M = 16.0,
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
            outputUsdPer1M = 16.0,
            audioInputUsdPer1M = 32.0,
            audioOutputUsdPer1M = 64.0,
        ),
        "openai/gpt-realtime-2.1-mini" to ModelPricing(
            inputUsdPer1M = 0.60,
            outputUsdPer1M = 2.40,
            audioInputUsdPer1M = 10.0,
            audioOutputUsdPer1M = 20.0,
        ),

        // OpenAI Text
        "gpt-5.4-mini" to ModelPricing(inputUsdPer1M = 0.25, outputUsdPer1M = 2.0),
        "gpt-5.4" to ModelPricing(inputUsdPer1M = 2.50, outputUsdPer1M = 10.0),
        "gpt-6.3-astra" to ModelPricing(inputUsdPer1M = 2.50, outputUsdPer1M = 10.0),
        "gpt-6.2-sol" to ModelPricing(inputUsdPer1M = 1.75, outputUsdPer1M = 7.0),
        "gpt-6-luna" to ModelPricing(inputUsdPer1M = 0.40, outputUsdPer1M = 1.60),

        // OpenRouter STT defaults
        "elevenlabs/scribe-v3" to ModelPricing(perMinuteUsd = 0.0067),
        "deepgram/nova-3" to ModelPricing(perMinuteUsd = 0.0043),

        // OpenRouter TTS defaults
        "elevenlabs/eleven-flash-v2.5" to ModelPricing(per1KCharsUsd = 0.015),
        "elevenlabs/eleven-v4-turbo" to ModelPricing(per1KCharsUsd = 0.03),
    )

    fun lookup(modelId: String): ModelPricing? = byModelId[modelId.trim()]
}
