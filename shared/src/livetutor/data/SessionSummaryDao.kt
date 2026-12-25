package de.franzsw.ststutor.livetutor.data

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface SessionSummaryDao {
    @Query(
        """
        SELECT * FROM session_summaries
        WHERE targetLanguage = :targetLanguage
        ORDER BY createdAtEpochMs DESC
        """,
    )
    fun observeByTargetLanguage(targetLanguage: String): Flow<List<SessionSummaryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: SessionSummaryEntity)

    @Query("DELETE FROM session_summaries WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM session_summaries WHERE targetLanguage = :targetLanguage")
    suspend fun deleteAllByTargetLanguage(targetLanguage: String)

    @Query(
        """
        DELETE FROM session_summaries
        WHERE id NOT IN (
            SELECT id FROM session_summaries
            ORDER BY createdAtEpochMs DESC
            LIMIT :maxCount
        )
        """,
    )
    suspend fun pruneOlderThanNewest(maxCount: Int = MAX_RETAINED_SUMMARIES)

    @Transaction
    suspend fun insertAndPrune(entity: SessionSummaryEntity) {
        insert(entity)
        pruneOlderThanNewest(MAX_RETAINED_SUMMARIES)
    }

    companion object {
        const val MAX_RETAINED_SUMMARIES = 50
    }
}
