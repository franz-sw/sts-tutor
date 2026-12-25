package de.franzsw.ststutor.chat.data

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AndroidChatAudioStorageTest {

    @Test
    fun permanentAndEphemeralAudioCleanupRespectsSessionLifecycle() {
        val tempRoot = createTempDirectory("chat-audio-test").toFile()
        try {
            val permanentDir = File(tempRoot, "permanent")
            val ephemeralDir = File(tempRoot, "ephemeral")
            val storage = AndroidChatAudioStorage(permanentDir, ephemeralDir)

            val permUserPath = storage.createUserAudioPath("s1", "u1", permanent = true)
            File(permUserPath).writeBytes(byteArrayOf(1, 2))
            val permAgentPath = storage.saveAgentAudio("s1", "a1", byteArrayOf(3, 4), permanent = true)

            val tempUserPath = storage.createUserAudioPath("s2", "u2", permanent = false)
            File(tempUserPath).writeBytes(byteArrayOf(5, 6))
            val tempAgentPath = storage.saveAgentAudio("s2", "a2", byteArrayOf(7, 8), permanent = false)

            assertTrue(File(permUserPath).exists())
            assertTrue(File(permAgentPath).exists())
            assertTrue(File(tempUserPath).exists())
            assertTrue(File(tempAgentPath).exists())

            storage.deleteSessionAudio("s2", permanent = false)
            assertFalse(File(tempUserPath).exists())
            assertFalse(File(tempAgentPath).exists())
            assertTrue(File(permUserPath).exists())
            assertTrue(File(permAgentPath).exists())

            storage.deleteSessionAudio("s1", permanent = true)
            assertFalse(File(permUserPath).exists())
            assertFalse(File(permAgentPath).exists())
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
