package de.franzsw.ststutor.core.usage.domain

import kotlinx.coroutines.flow.Flow

interface UsageRepository {
    fun observeUsage(): Flow<List<CategoryModelUsage>>
    suspend fun recordUsage(category: UsageCategory, modelName: String, metrics: UsageMetrics)
    suspend fun addUsage(modelName: String, seconds: Long) {
        recordUsage(
            category = UsageCategory.STS,
            modelName = modelName,
            metrics = UsageMetrics(seconds = seconds),
        )
    }
}
