package de.franzsw.ststutor.livetutor.domain

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface AudioController {
    val isMuted: StateFlow<Boolean>
    val capturedChunks: Flow<ByteArray>

    suspend fun start(format: AudioFormat = AudioFormat())

    suspend fun stop()

    fun setMuted(muted: Boolean)

    fun playAudioChunk(pcmBytes: ByteArray)

    fun flushPlayback()
}
