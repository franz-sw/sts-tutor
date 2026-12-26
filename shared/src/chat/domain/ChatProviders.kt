package de.franzsw.ststutor.chat.domain

import de.franzsw.ststutor.core.domain.ReasoningEffort

interface SpeechToTextProvider {
    suspend fun transcribe(
        audioBytes: ByteArray,
        format: String,
        language: String,
        model: String,
        apiKey: String,
    ): Result<String>
}

interface ChatAgentProvider {
    suspend fun generateTurn(
        providerId: String,
        systemPrompt: String,
        history: List<ChatHistoryMessage>,
        userMessage: String,
        model: String,
        apiKey: String,
        reasoningEffort: ReasoningEffort = ReasoningEffort.AUTO,
    ): Result<ChatAgentResponse>
}

interface TextToSpeechProvider {
    suspend fun synthesize(
        text: String,
        voiceId: String,
        language: String,
        model: String,
        apiKey: String,
    ): Result<ByteArray>
}
