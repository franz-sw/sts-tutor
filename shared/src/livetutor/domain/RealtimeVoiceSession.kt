package de.franzsw.ststutor.livetutor.domain

import kotlinx.coroutines.flow.Flow

interface RealtimeVoiceSession {
    val events: Flow<VoiceSessionEvent>

    suspend fun connect()

    suspend fun disconnect()

    suspend fun sendAudioChunk(pcmBytes: ByteArray)

    suspend fun submitToolResult(result: ToolCallResult)

    suspend fun interrupt()
}
