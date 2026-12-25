package de.franzsw.ststutor.chat.data

import android.content.Context
import de.franzsw.ststutor.chat.domain.ChatAudioStorage
import java.io.File

class AndroidChatAudioStorage(
    private val permanentRoot: File,
    private val ephemeralRoot: File,
) : ChatAudioStorage {

    constructor(context: Context) : this(
        permanentRoot = File(context.applicationContext.filesDir, "chat_audio"),
        ephemeralRoot = File(context.applicationContext.cacheDir, "chat_audio_temp"),
    )

    override fun createUserAudioPath(
        sessionId: String,
        messageId: String,
        permanent: Boolean,
    ): String {
        val dir = sessionDir(sessionId, permanent)
        dir.mkdirs()
        return File(dir, "$messageId.m4a").absolutePath
    }

    override fun saveAgentAudio(
        sessionId: String,
        messageId: String,
        mp3Bytes: ByteArray,
        permanent: Boolean,
    ): String {
        val dir = sessionDir(sessionId, permanent)
        dir.mkdirs()
        val file = File(dir, "$messageId.mp3")
        file.writeBytes(mp3Bytes)
        return file.absolutePath
    }

    override fun deleteSessionAudio(sessionId: String, permanent: Boolean) {
        val dir = sessionDir(sessionId, permanent)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    override fun deleteFile(path: String) {
        val file = File(path)
        if (file.exists()) {
            file.delete()
        }
    }

    override fun cleanupEphemeralAudio() {
        if (ephemeralRoot.exists()) {
            ephemeralRoot.deleteRecursively()
        }
    }

    private fun sessionDir(sessionId: String, permanent: Boolean): File {
        val root = if (permanent) permanentRoot else ephemeralRoot
        return File(root, sessionId)
    }
}
