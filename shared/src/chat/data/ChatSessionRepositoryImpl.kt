package de.franzsw.ststutor.chat.data

import de.franzsw.ststutor.chat.domain.ChatInputType
import de.franzsw.ststutor.chat.domain.ChatMessage
import de.franzsw.ststutor.chat.domain.ChatMessageRole
import de.franzsw.ststutor.chat.domain.ChatSession
import de.franzsw.ststutor.chat.domain.ChatSessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

class ChatSessionRepositoryImpl(
    private val dao: ChatDao,
    private val json: Json = Json { ignoreUnknownKeys = true },
) : ChatSessionRepository {

    override fun observeSessions(): Flow<List<ChatSession>> =
        dao.observeSessions().map { entities -> entities.map { it.toDomain() } }

    override fun observeSessionsByTargetLanguage(targetLanguage: String): Flow<List<ChatSession>> =
        dao.observeSessionsByTargetLanguage(targetLanguage).map { entities -> entities.map { it.toDomain() } }

    override fun observeMessages(sessionId: String): Flow<List<ChatMessage>> =
        dao.observeMessages(sessionId).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getSession(sessionId: String): ChatSession? =
        dao.getSession(sessionId)?.toDomain()

    override suspend fun getSessionIdsByTargetLanguage(targetLanguage: String): List<String> =
        dao.getSessionIdsByTargetLanguage(targetLanguage)

    override suspend fun getMessages(sessionId: String): List<ChatMessage> =
        dao.getMessages(sessionId).map { it.toDomain() }

    override suspend fun createSession(session: ChatSession) {
        dao.insertSession(session.toEntity())
    }

    override suspend fun updateSessionTitleAndTimestamp(
        sessionId: String,
        title: String,
        updatedAtEpochMs: Long,
    ) {
        dao.updateSessionTitleAndTimestamp(sessionId, title, updatedAtEpochMs)
    }

    override suspend fun updateSessionTimestamp(sessionId: String, updatedAtEpochMs: Long) {
        dao.updateSessionTimestamp(sessionId, updatedAtEpochMs)
    }

    override suspend fun insertMessage(message: ChatMessage) {
        dao.insertMessage(message.toEntity())
    }

    override suspend fun deleteSession(sessionId: String) {
        dao.deleteSession(sessionId)
    }

    override suspend fun deleteSessionsByTargetLanguage(targetLanguage: String) {
        dao.deleteSessionsByTargetLanguage(targetLanguage)
    }

    private fun ChatSessionEntity.toDomain(): ChatSession = ChatSession(
        id = id,
        title = title,
        targetLanguage = targetLanguage,
        includeVocabulary = includeVocabulary,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
    )

    private fun ChatSession.toEntity(): ChatSessionEntity = ChatSessionEntity(
        id = id,
        title = title,
        targetLanguage = targetLanguage,
        includeVocabulary = includeVocabulary,
        createdAtEpochMs = createdAtEpochMs,
        updatedAtEpochMs = updatedAtEpochMs,
    )

    private fun ChatMessageEntity.toDomain(): ChatMessage = ChatMessage(
        id = id,
        sessionId = sessionId,
        role = runCatching { ChatMessageRole.valueOf(role) }.getOrDefault(ChatMessageRole.USER),
        inputType = runCatching { ChatInputType.valueOf(inputType) }.getOrDefault(ChatInputType.TEXT),
        text = text,
        corrections = decodeCorrections(correctionsJson),
        audioPath = audioPath,
        audioDurationMs = audioDurationMs,
        createdAtEpochMs = createdAtEpochMs,
    )

    private fun ChatMessage.toEntity(): ChatMessageEntity = ChatMessageEntity(
        id = id,
        sessionId = sessionId,
        role = role.name,
        inputType = inputType.name,
        text = text,
        correctionsJson = json.encodeToString(ListSerializer(String.serializer()), corrections),
        audioPath = audioPath,
        audioDurationMs = audioDurationMs,
        createdAtEpochMs = createdAtEpochMs,
    )

    private fun decodeCorrections(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return try {
            json.decodeFromString(ListSerializer(String.serializer()), raw)
        } catch (_: SerializationException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }
}
