package de.franzsw.ststutor.vocabulary.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface VocabularyDao {
    @Query(
        """
        SELECT * FROM vocabulary_items
        WHERE targetLanguage = :targetLanguage
        ORDER BY CASE WHEN status = 'ACTIVE_TARGETING' THEN 0 ELSE 1 END,
                 nextDueAtEpochMs ASC,
                 createdAtEpochMs DESC
        """,
    )
    fun observeByTargetLanguage(targetLanguage: String): Flow<List<VocabularyItemEntity>>

    @Query(
        """
        SELECT * FROM vocabulary_practice_logs
        WHERE vocabularyItemId = :vocabularyItemId
        ORDER BY practicedAtEpochMs DESC
        """,
    )
    fun observePracticeLogs(vocabularyItemId: String): Flow<List<VocabularyPracticeLogEntity>>

    @Query(
        """
        SELECT * FROM vocabulary_items
        WHERE normalizedTerm = :normalizedTerm AND targetLanguage = :targetLanguage
        LIMIT 1
        """,
    )
    suspend fun findByNormalizedTerm(
        normalizedTerm: String,
        targetLanguage: String,
    ): VocabularyItemEntity?

    @Query("SELECT * FROM vocabulary_items WHERE id = :id LIMIT 1")
    suspend fun findById(id: String): VocabularyItemEntity?

    @Query(
        """
        SELECT * FROM vocabulary_items
        WHERE targetLanguage = :targetLanguage AND status = 'ACTIVE_TARGETING'
        ORDER BY nextDueAtEpochMs ASC, createdAtEpochMs ASC
        LIMIT :limit
        """,
    )
    suspend fun getActiveTargetingForSession(
        targetLanguage: String,
        limit: Int,
    ): List<VocabularyItemEntity>

    @Query(
        """
        SELECT * FROM vocabulary_items
        WHERE targetLanguage = :targetLanguage
          AND status = 'MAINTENANCE'
          AND nextDueAtEpochMs <= :nowEpochMs
        ORDER BY nextDueAtEpochMs ASC
        LIMIT :limit
        """,
    )
    suspend fun getDueMaintenanceForSession(
        targetLanguage: String,
        nowEpochMs: Long,
        limit: Int,
    ): List<VocabularyItemEntity>

    @Upsert
    suspend fun upsertItem(item: VocabularyItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPracticeLog(log: VocabularyPracticeLogEntity)

    @Query("DELETE FROM vocabulary_practice_logs WHERE vocabularyItemId = :vocabularyItemId")
    suspend fun deleteLogsForItem(vocabularyItemId: String)

    @Query("DELETE FROM vocabulary_items WHERE id = :id")
    suspend fun deleteItemById(id: String)
}
