package de.franzsw.ststutor.chat.data

import de.franzsw.ststutor.chat.domain.ChatInputType
import de.franzsw.ststutor.chat.domain.ChatMessage
import de.franzsw.ststutor.chat.domain.ChatMessageRole
import de.franzsw.ststutor.chat.domain.ChatSession
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChatSessionRepositoryImplTest {

    private class FakeChatDao : ChatDao {
        private val sessions = MutableStateFlow<Map<String, ChatSessionEntity>>(emptyMap())
        private val messages = MutableStateFlow<List<ChatMessageEntity>>(emptyList())

        override fun observeSessions(): Flow<List<ChatSessionEntity>> =
            sessions.map { map -> map.values.sortedByDescending { it.updatedAtEpochMs } }

        override fun observeSessionsByTargetLanguage(targetLanguage: String): Flow<List<ChatSessionEntity>> =
            sessions.map { map ->
                map.values
                    .filter { it.targetLanguage == targetLanguage }
                    .sortedByDescending { it.updatedAtEpochMs }
            }

        override fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>> =
            messages.map { list -> list.filter { it.sessionId == sessionId }.sortedBy { it.createdAtEpochMs } }

        override suspend fun getSession(sessionId: String): ChatSessionEntity? = sessions.value[sessionId]

        override suspend fun getSessionIdsByTargetLanguage(targetLanguage: String): List<String> =
            sessions.value.values.filter { it.targetLanguage == targetLanguage }.map { it.id }

        override suspend fun getMessages(sessionId: String): List<ChatMessageEntity> =
            messages.value.filter { it.sessionId == sessionId }.sortedBy { it.createdAtEpochMs }

        override suspend fun insertSession(entity: ChatSessionEntity) {
            sessions.update { it + (entity.id to entity) }
        }

        override suspend fun updateSessionTitleAndTimestamp(sessionId: String, title: String, updatedAtEpochMs: Long) {
            sessions.update { map ->
                val existing = map[sessionId] ?: return@update map
                map + (sessionId to existing.copy(title = title, updatedAtEpochMs = updatedAtEpochMs))
            }
        }

        override suspend fun updateSessionTimestamp(sessionId: String, updatedAtEpochMs: Long) {
            sessions.update { map ->
                val existing = map[sessionId] ?: return@update map
                map + (sessionId to existing.copy(updatedAtEpochMs = updatedAtEpochMs))
            }
        }

        override suspend fun insertMessage(entity: ChatMessageEntity) {
            messages.update { list -> list.filterNot { it.id == entity.id } + entity }
        }

        override suspend fun deleteSession(sessionId: String) {
            sessions.update { it - sessionId }
            messages.update { list -> list.filterNot { it.sessionId == sessionId } }
        }

        override suspend fun deleteSessionsByTargetLanguage(targetLanguage: String) {
            val removedIds = sessions.value.values
                .filter { it.targetLanguage == targetLanguage }
                .map { it.id }
                .toSet()
            sessions.update { map -> map.filterValues { it.targetLanguage != targetLanguage } }
            messages.update { list -> list.filterNot { it.sessionId in removedIds } }
        }
    }

    @Test
    fun mapsSessionsAndMessagesOrderedCorrectlyAndCascadesDelete() = runTest {
        val dao = FakeChatDao()
        val repo = ChatSessionRepositoryImpl(dao)

        repo.createSession(ChatSession("s1", "New Session", "hu", true, 100L, 100L))
        repo.createSession(ChatSession("s2", "Older", "hu", false, 50L, 50L))

        repo.insertMessage(
            ChatMessage("m1", "s1", ChatMessageRole.USER, ChatInputType.AUDIO, "Szia", emptyList(), "/a.m4a", 1200L, 200L),
        )
        repo.insertMessage(
            ChatMessage("m2", "s1", ChatMessageRole.AGENT, ChatInputType.AUDIO, "Szia!", listOf("Minor tip"), "/b.mp3", null, 300L),
        )
        repo.updateSessionTitleAndTimestamp("s1", "Szia", 300L)

        val orderedSessions = repo.observeSessions().first()
        assertEquals(listOf("s1", "s2"), orderedSessions.map { it.id })
        assertEquals("Szia", orderedSessions.first().title)

        val msgs = repo.observeMessages("s1").first()
        assertEquals(listOf("m1", "m2"), msgs.map { it.id })
        assertEquals(listOf("Minor tip"), msgs[1].corrections)

        repo.deleteSession("s1")
        assertNull(repo.getSession("s1"))
        assertTrue(repo.getMessages("s1").isEmpty())
        assertEquals(listOf("s2"), repo.observeSessions().first().map { it.id })
    }

    @Test
    fun observesSessionsByTargetLanguageAndBulkDeletesOnlyTargetLanguage() = runTest {
        val dao = FakeChatDao()
        val repo = ChatSessionRepositoryImpl(dao)

        repo.createSession(ChatSession("de-1", "German 1", "de", true, 100L, 100L))
        repo.createSession(ChatSession("de-2", "German 2", "de", false, 200L, 300L))
        repo.createSession(ChatSession("fr-1", "French 1", "fr", true, 150L, 250L))
        repo.insertMessage(
            ChatMessage("m-de", "de-1", ChatMessageRole.USER, ChatInputType.TEXT, "Hallo", emptyList(), null, null, 110L),
        )
        repo.insertMessage(
            ChatMessage("m-fr", "fr-1", ChatMessageRole.USER, ChatInputType.TEXT, "Bonjour", emptyList(), null, null, 160L),
        )

        val deSessions = repo.observeSessionsByTargetLanguage("de").first()
        assertEquals(listOf("de-2", "de-1"), deSessions.map { it.id })

        val deIds = repo.getSessionIdsByTargetLanguage("de").toSet()
        assertEquals(setOf("de-1", "de-2"), deIds)

        repo.deleteSessionsByTargetLanguage("de")

        assertTrue(repo.observeSessionsByTargetLanguage("de").first().isEmpty())
        assertTrue(repo.getMessages("de-1").isEmpty())
        assertEquals(listOf("fr-1"), repo.observeSessionsByTargetLanguage("fr").first().map { it.id })
        assertEquals(listOf("m-fr"), repo.getMessages("fr-1").map { it.id })
    }
}
