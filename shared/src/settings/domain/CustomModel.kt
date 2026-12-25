package de.franzsw.ststutor.settings.domain

import de.franzsw.ststutor.core.pricing.ModelPricing
import kotlinx.serialization.Serializable

@Serializable
enum class ModelRole {
    VOICE,
    SUMMARIZATION,
    CHAT_STT,
    CHAT_TTS,
    CHAT_AGENT,
}

@Serializable
data class CustomModel(
    val id: String,
    val displayName: String,
    val providerId: String,
    val role: ModelRole,
    val pricing: ModelPricing? = null,
)
