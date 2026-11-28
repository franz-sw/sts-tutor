package de.franzsw.ststutor.settings.domain

import kotlinx.coroutines.flow.Flow

interface SecureCredentialStore {
    suspend fun saveApiKey(providerId: String, apiKey: String)
    suspend fun getApiKey(providerId: String): String?
    suspend fun clearApiKey(providerId: String)
    suspend fun hasApiKey(providerId: String): Boolean
    fun observeHasKey(providerId: String): Flow<Boolean>
}
