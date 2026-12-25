package de.franzsw.ststutor.core.pricing

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.openRouterModelsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "openrouter_models_cache",
)

class AndroidOpenRouterModelCache(
    context: Context,
) : OpenRouterModelCache {

    private val dataStore = context.applicationContext.openRouterModelsDataStore
    private val json = Json { ignoreUnknownKeys = true }

    override fun observeCachedModels(): Flow<List<OpenRouterCatalogEntry>> = dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs -> decodeEntries(prefs[KEY_CACHED_MODELS]) }

    override suspend fun getCachedModels(): List<OpenRouterCatalogEntry> =
        observeCachedModels().first()

    override suspend fun upsertModels(entries: List<OpenRouterCatalogEntry>) {
        if (entries.isEmpty()) return
        dataStore.edit { prefs ->
            val current = decodeEntries(prefs[KEY_CACHED_MODELS])
            val merged = current.associateBy { it.id }.toMutableMap()
            entries.forEach { entry ->
                val id = entry.id.trim()
                if (id.isNotEmpty()) {
                    merged[id] = entry.copy(id = id)
                }
            }
            prefs[KEY_CACHED_MODELS] = json.encodeToString(merged.values.toList())
        }
    }

    private fun decodeEntries(raw: String?): List<OpenRouterCatalogEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<OpenRouterCatalogEntry>>(raw)
                .filter { it.id.isNotBlank() }
        } catch (_: SerializationException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }

    private companion object {
        val KEY_CACHED_MODELS = stringPreferencesKey("cached_models_json")
    }
}
