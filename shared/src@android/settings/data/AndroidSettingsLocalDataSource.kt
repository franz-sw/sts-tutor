package de.franzsw.ststutor.settings.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.CustomModel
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
                summarizationSystemPrompt = prefs[KEY_SUMMARIZATION_SYSTEM_PROMPT]
                    ?: AppSettings.DEFAULT_SUMMARIZATION_SYSTEM_PROMPT,
                chatSttProviderId = prefs[KEY_CHAT_STT_PROVIDER_ID]
                    ?: AppSettings.DEFAULT_CHAT_STT_PROVIDER_ID,
                chatSttModelName = prefs[KEY_CHAT_STT_MODEL_NAME]
                    ?: AppSettings.DEFAULT_CHAT_STT_MODEL_NAME,
                chatTtsProviderId = prefs[KEY_CHAT_TTS_PROVIDER_ID]
                    ?: AppSettings.DEFAULT_CHAT_TTS_PROVIDER_ID,
                chatTtsModelName = prefs[KEY_CHAT_TTS_MODEL_NAME]
                    ?: AppSettings.DEFAULT_CHAT_TTS_MODEL_NAME,
                chatTtsVoiceId = prefs[KEY_CHAT_TTS_VOICE_ID]
                    ?: AppSettings.DEFAULT_CHAT_TTS_VOICE_ID,
                chatAgentProviderId = prefs[KEY_CHAT_AGENT_PROVIDER_ID]
                    ?: AppSettings.DEFAULT_CHAT_AGENT_PROVIDER_ID,
                chatAgentModelName = prefs[KEY_CHAT_AGENT_MODEL_NAME]
                    ?: AppSettings.DEFAULT_CHAT_AGENT_MODEL_NAME,
                chatAutoPlayReplies = prefs[KEY_CHAT_AUTO_PLAY_REPLIES]
                    ?: AppSettings.DEFAULT_CHAT_AUTO_PLAY_REPLIES,
                chatContextMessageLimit = prefs[KEY_CHAT_CONTEXT_MESSAGE_LIMIT]
                    ?.takeIf { it > 0 } ?: AppSettings.DEFAULT_CHAT_CONTEXT_MESSAGE_LIMIT,
                chatIncludeVocabulary = prefs[KEY_CHAT_INCLUDE_VOCABULARY]
                    ?: AppSettings.DEFAULT_CHAT_INCLUDE_VOCABULARY,
                chatSaveSessionPermanently = prefs[KEY_CHAT_SAVE_SESSION_PERMANENTLY]
                    ?: AppSettings.DEFAULT_CHAT_SAVE_SESSION_PERMANENTLY,
                chatAdditionalSystemPrompt = prefs[KEY_CHAT_ADDITIONAL_SYSTEM_PROMPT]
                    ?: AppSettings.DEFAULT_CHAT_ADDITIONAL_SYSTEM_PROMPT,
                stsReasoningEffort = ReasoningEffort.fromWireName(prefs[KEY_STS_REASONING_EFFORT]),
                summarizationReasoningEffort = ReasoningEffort.fromWireName(
                    prefs[KEY_SUMMARIZATION_REASONING_EFFORT],
                ),
                chatAgentReasoningEffort = ReasoningEffort.fromWireName(
                    prefs[KEY_CHAT_AGENT_REASONING_EFFORT],
                ),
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

    override val chatPromptHistory: Flow<List<PromptHistoryEntry>> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            decodePromptHistory(prefs[KEY_CHAT_ADDITIONAL_SYSTEM_PROMPT_HISTORY])
        }

    override val customModels: Flow<List<CustomModel>> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            decodeCustomModels(prefs[KEY_CUSTOM_MODELS])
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

    override suspend fun updateStsReasoningEffort(effort: ReasoningEffort) {
        dataStore.edit { prefs ->
            prefs[KEY_STS_REASONING_EFFORT] = effort.wireName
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

    override suspend fun updateSummarizationReasoningEffort(effort: ReasoningEffort) {
        dataStore.edit { prefs ->
            prefs[KEY_SUMMARIZATION_REASONING_EFFORT] = effort.wireName
        }
    }

    override suspend fun updateSummarizationSystemPrompt(prompt: String) {
        dataStore.edit { prefs ->
            prefs[KEY_SUMMARIZATION_SYSTEM_PROMPT] = prompt
        }
    }

    override suspend fun resetSummarizationSystemPrompt() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_SUMMARIZATION_SYSTEM_PROMPT)
        }
    }

    override suspend fun updateChatSttProviderId(providerId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_STT_PROVIDER_ID] = providerId
        }
    }

    override suspend fun updateChatSttModelName(modelName: String) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_STT_MODEL_NAME] = modelName
        }
    }

    override suspend fun updateChatTtsProviderId(providerId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_TTS_PROVIDER_ID] = providerId
        }
    }

    override suspend fun updateChatTtsModelName(modelName: String) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_TTS_MODEL_NAME] = modelName
        }
    }

    override suspend fun updateChatTtsVoiceId(voiceId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_TTS_VOICE_ID] = voiceId
        }
    }

    override suspend fun updateChatAgentProviderId(providerId: String) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_AGENT_PROVIDER_ID] = providerId
        }
    }

    override suspend fun updateChatAgentModelName(modelName: String) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_AGENT_MODEL_NAME] = modelName
        }
    }

    override suspend fun updateChatAgentReasoningEffort(effort: ReasoningEffort) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_AGENT_REASONING_EFFORT] = effort.wireName
        }
    }

    override suspend fun updateChatAutoPlayReplies(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_AUTO_PLAY_REPLIES] = enabled
        }
    }

    override suspend fun updateChatContextMessageLimit(limit: Int?) {
        dataStore.edit { prefs ->
            val sanitized = limit?.takeIf { it > 0 }
            if (sanitized == null) {
                prefs.remove(KEY_CHAT_CONTEXT_MESSAGE_LIMIT)
            } else {
                prefs[KEY_CHAT_CONTEXT_MESSAGE_LIMIT] = sanitized
            }
        }
    }

    override suspend fun updateChatIncludeVocabulary(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_INCLUDE_VOCABULARY] = enabled
        }
    }

    override suspend fun updateChatSaveSessionPermanently(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_SAVE_SESSION_PERMANENTLY] = enabled
        }
    }

    override suspend fun updateChatAdditionalSystemPrompt(prompt: String) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_ADDITIONAL_SYSTEM_PROMPT] = prompt
        }
    }

    override suspend fun resetChatAdditionalSystemPrompt() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_CHAT_ADDITIONAL_SYSTEM_PROMPT)
        }
    }

    override suspend fun saveChatPromptHistory(entries: List<PromptHistoryEntry>) {
        dataStore.edit { prefs ->
            prefs[KEY_CHAT_ADDITIONAL_SYSTEM_PROMPT_HISTORY] = json.encodeToString(entries)
        }
    }

    override suspend fun saveCustomModels(models: List<CustomModel>) {
        dataStore.edit { prefs ->
            prefs[KEY_CUSTOM_MODELS] = json.encodeToString(models)
        }
    }

    private fun decodeCustomModels(raw: String?): List<CustomModel> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<CustomModel>>(raw)
                .filter { it.id.isNotBlank() && it.providerId.isNotBlank() }
        } catch (_: SerializationException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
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
        val KEY_SUMMARIZATION_SYSTEM_PROMPT = stringPreferencesKey("summarization_system_prompt")
        val KEY_CHAT_STT_PROVIDER_ID = stringPreferencesKey("chat_stt_provider_id")
        val KEY_CHAT_STT_MODEL_NAME = stringPreferencesKey("chat_stt_model_name")
        val KEY_CHAT_TTS_PROVIDER_ID = stringPreferencesKey("chat_tts_provider_id")
        val KEY_CHAT_TTS_MODEL_NAME = stringPreferencesKey("chat_tts_model_name")
        val KEY_CHAT_TTS_VOICE_ID = stringPreferencesKey("chat_tts_voice_id")
        val KEY_CHAT_AGENT_PROVIDER_ID = stringPreferencesKey("chat_agent_provider_id")
        val KEY_CHAT_AGENT_MODEL_NAME = stringPreferencesKey("chat_agent_model_name")
        val KEY_CHAT_AUTO_PLAY_REPLIES = booleanPreferencesKey("chat_auto_play_replies")
        val KEY_CHAT_CONTEXT_MESSAGE_LIMIT = intPreferencesKey("chat_context_message_limit")
        val KEY_CHAT_INCLUDE_VOCABULARY = booleanPreferencesKey("chat_include_vocabulary")
        val KEY_CHAT_SAVE_SESSION_PERMANENTLY = booleanPreferencesKey("chat_save_session_permanently")
        val KEY_CHAT_ADDITIONAL_SYSTEM_PROMPT = stringPreferencesKey("chat_additional_system_prompt")
        val KEY_CHAT_ADDITIONAL_SYSTEM_PROMPT_HISTORY = stringPreferencesKey("chat_additional_system_prompt_history")
        val KEY_CUSTOM_MODELS = stringPreferencesKey("custom_models")
        val KEY_STS_REASONING_EFFORT = stringPreferencesKey("sts_reasoning_effort")
        val KEY_SUMMARIZATION_REASONING_EFFORT = stringPreferencesKey("summarization_reasoning_effort")
        val KEY_CHAT_AGENT_REASONING_EFFORT = stringPreferencesKey("chat_agent_reasoning_effort")
    }
}
