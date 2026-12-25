package de.franzsw.ststutor.chat.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAtEpochMs DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE targetLanguage = :targetLanguage ORDER BY updatedAtEpochMs DESC")
    fun observeSessionsByTargetLanguage(targetLanguage: String): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAtEpochMs ASC")
    fun observeMessages(sessionId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_sessions WHERE id = :sessionId LIMIT 1")
    suspend fun getSession(sessionId: String): ChatSessionEntity?

    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY createdAtEpochMs ASC")
    suspend fun getMessages(sessionId: String): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(entity: ChatSessionEntity)

    @Query("UPDATE chat_sessions SET title = :title, updatedAtEpochMs = :updatedAtEpochMs WHERE id = :sessionId")
    suspend fun updateSessionTitleAndTimestamp(sessionId: String, title: String, updatedAtEpochMs: Long)

    @Query("UPDATE chat_sessions SET updatedAtEpochMs = :updatedAtEpochMs WHERE id = :sessionId")
    suspend fun updateSessionTimestamp(sessionId: String, updatedAtEpochMs: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(entity: ChatMessageEntity)

    @Query("SELECT id FROM chat_sessions WHERE targetLanguage = :targetLanguage")
    suspend fun getSessionIdsByTargetLanguage(targetLanguage: String): List<String>

    @Query("DELETE FROM chat_sessions WHERE id = :sessionId")
    suspend fun deleteSession(sessionId: String)

    @Query("DELETE FROM chat_sessions WHERE targetLanguage = :targetLanguage")
    suspend fun deleteSessionsByTargetLanguage(targetLanguage: String)
}
