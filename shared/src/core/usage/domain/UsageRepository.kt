package de.franzsw.ststutor.core.usage.domain

import kotlinx.coroutines.flow.Flow

interface UsageRepository {
    fun observeUsage(): Flow<List<ModelUsage>>
    suspend fun addUsage(modelName: String, seconds: Long)
}
