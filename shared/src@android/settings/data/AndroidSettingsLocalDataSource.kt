package de.franzsw.ststutor.settings.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.appSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "app_settings",
)

class AndroidSettingsLocalDataSource internal constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsLocalDataSource {

    constructor(context: Context) : this(context.applicationContext.appSettingsDataStore)

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            AppSettings(
                targetLanguage = prefs[KEY_TARGET_LANGUAGE] ?: AppSettings.DEFAULT_TARGET_LANGUAGE,
                userLanguage = prefs[KEY_USER_LANGUAGE] ?: AppSettings.DEFAULT_USER_LANGUAGE,
                cefrLevel = CefrLevel.fromCode(prefs[KEY_CEFR_LEVEL]),
                providerId = prefs[KEY_PROVIDER_ID] ?: AppSettings.DEFAULT_PROVIDER_ID,
                modelName = prefs[KEY_MODEL_NAME] ?: AppSettings.DEFAULT_MODEL_NAME,
                additionalSystemPrompt = prefs[KEY_ADDITIONAL_SYSTEM_PROMPT]
                    ?: AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT,
                includeVocabularyInSession = prefs[KEY_INCLUDE_VOCABULARY_IN_SESSION]
                    ?: AppSettings.DEFAULT_INCLUDE_VOCABULARY_IN_SESSION,
                useAdditionalSystemPrompt = prefs[KEY_USE_ADDITIONAL_SYSTEM_PROMPT]
                    ?: AppSettings.DEFAULT_USE_ADDITIONAL_SYSTEM_PROMPT,
                summarizationModelName = prefs[KEY_SUMMARIZATION_MODEL_NAME]
                    ?: AppSettings.DEFAULT_SUMMARIZATION_MODEL_NAME,
            )
        }

    override val promptHistory: Flow<List<PromptHistoryEntry>> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            decodePromptHistory(prefs[KEY_ADDITIONAL_SYSTEM_PROMPT_HISTORY])
        }

    override suspend fun updateTargetLanguage(language: String) {
        dataStore.edit { prefs ->
            prefs[KEY_TARGET_LANGUAGE] = language
        }
    }

    override suspend fun updateUserLanguage(language: String) {
        dataStore.edit { prefs ->
            prefs[KEY_USER_LANGUAGE] = language
        }
    }

    override suspend fun updateCefrLevel(level: CefrLevel) {
        dataStore.edit { prefs ->
            prefs[KEY_CEFR_LEVEL] = level.code
        }
    }

    override suspend fun updateProviderId(providerId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_PROVIDER_ID] = providerId
        }
    }

    override suspend fun updateModelName(modelName: String) {
        dataStore.edit { prefs ->
            prefs[KEY_MODEL_NAME] = modelName
        }
    }

    override suspend fun updateAdditionalSystemPrompt(prompt: String) {
        dataStore.edit { prefs ->
            prefs[KEY_ADDITIONAL_SYSTEM_PROMPT] = prompt
        }
    }

    override suspend fun resetAdditionalSystemPrompt() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_ADDITIONAL_SYSTEM_PROMPT)
        }
    }

    override suspend fun savePromptHistory(entries: List<PromptHistoryEntry>) {
        dataStore.edit { prefs ->
            prefs[KEY_ADDITIONAL_SYSTEM_PROMPT_HISTORY] = json.encodeToString(entries)
        }
    }

    override suspend fun updateIncludeVocabularyInSession(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_INCLUDE_VOCABULARY_IN_SESSION] = enabled
        }
    }

    override suspend fun updateUseAdditionalSystemPrompt(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_USE_ADDITIONAL_SYSTEM_PROMPT] = enabled
        }
    }

    override suspend fun updateSummarizationModelName(modelName: String) {
        dataStore.edit { prefs ->
            prefs[KEY_SUMMARIZATION_MODEL_NAME] = modelName
        }
    }

    private fun decodePromptHistory(raw: String?): List<PromptHistoryEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<PromptHistoryEntry>>(raw)
        } catch (_: SerializationException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val KEY_TARGET_LANGUAGE = stringPreferencesKey("target_language")
        val KEY_USER_LANGUAGE = stringPreferencesKey("user_language")
        val KEY_CEFR_LEVEL = stringPreferencesKey("cefr_level")
        val KEY_PROVIDER_ID = stringPreferencesKey("provider_id")
        val KEY_MODEL_NAME = stringPreferencesKey("model_name")
        val KEY_ADDITIONAL_SYSTEM_PROMPT = stringPreferencesKey("additional_system_prompt")
        val KEY_ADDITIONAL_SYSTEM_PROMPT_HISTORY = stringPreferencesKey("additional_system_prompt_history")
        val KEY_INCLUDE_VOCABULARY_IN_SESSION = booleanPreferencesKey("include_vocabulary_in_session")
        val KEY_USE_ADDITIONAL_SYSTEM_PROMPT = booleanPreferencesKey("use_additional_system_prompt")
        val KEY_SUMMARIZATION_MODEL_NAME = stringPreferencesKey("summarization_model_name")
    }
}
