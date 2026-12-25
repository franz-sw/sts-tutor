package de.franzsw.ststutor.chat.domain

import kotlinx.coroutines.flow.Flow

data class RecordedAudioClip(
    val filePath: String,
    val durationMs: Long,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RecordedAudioClip) return false
        return filePath == other.filePath &&
            durationMs == other.durationMs &&
            bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = filePath.hashCode()
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

interface ChatAudioRecorder {
    suspend fun startRecording(outputPath: String): Result<Unit>
    suspend fun stopRecording(): Result<RecordedAudioClip>
    suspend fun cancelRecording()
}

interface ChatAudioPlayer {
    val playbackState: Flow<ChatPlaybackState>
    suspend fun togglePlayPause(messageId: String, filePath: String)
    suspend fun play(messageId: String, filePath: String)
    suspend fun stop()
}

interface ChatAudioStorage {
    fun createUserAudioPath(sessionId: String, messageId: String, permanent: Boolean): String
    fun saveAgentAudio(sessionId: String, messageId: String, mp3Bytes: ByteArray, permanent: Boolean): String
    fun deleteSessionAudio(sessionId: String, permanent: Boolean)
    fun deleteFile(path: String)
    fun cleanupEphemeralAudio()
}
