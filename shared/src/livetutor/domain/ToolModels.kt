package de.franzsw.ststutor.livetutor.domain

import kotlinx.serialization.json.JsonObject

data class ToolDefinition(
    val name: String,
    val description: String,
    val parameters: JsonObject,
)

data class ToolCallRequest(
    val callId: String,
    val name: String,
    val argumentsJson: String,
)

data class ToolCallResult(
    val callId: String,
    val outputJson: String,
    val isError: Boolean = false,
)
