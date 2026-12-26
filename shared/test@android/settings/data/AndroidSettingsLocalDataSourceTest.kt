package de.franzsw.ststutor.settings.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.settings.domain.AppSettings
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AndroidSettingsLocalDataSourceTest {
    @Test
    fun useAdditionalSystemPromptAndSummarizationModelSurviveDataStoreReopen() = runTest {
        val directory = Files.createTempDirectory("app-settings-summarization-test").toFile()
        val promptToggleFile = directory.resolve("use_additional_prompt.preferences_pb")
        val modelFile = directory.resolve("summarization_model.preferences_pb")

        try {
            withDataStore(promptToggleFile) { source ->
                assertTrue(source.settings.first().useAdditionalSystemPrompt)
                source.updateUseAdditionalSystemPrompt(false)
            }
            withDataStore(promptToggleFile) { source ->
                assertFalse(source.settings.first().useAdditionalSystemPrompt)
            }

            // FileStorage cannot replace an existing file on the Windows JVM.
            withDataStore(modelFile) { source ->
                assertEquals(AppSettings.DEFAULT_SUMMARIZATION_MODEL_NAME, source.settings.first().summarizationModelName)
                source.updateSummarizationModelName("grok-4.6")
            }
            withDataStore(modelFile) { source ->
                assertEquals("grok-4.6", source.settings.first().summarizationModelName)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun includeVocabularyInSessionDefaultsToTrueAndFalseSurvivesReopen() = runTest {
        val directory = Files.createTempDirectory("app-settings-vocabulary-test").toFile()
        val file = directory.resolve("vocabulary.preferences_pb")

        try {
            withDataStore(file) { source ->
                assertTrue(source.settings.first().includeVocabularyInSession)
                source.updateIncludeVocabularyInSession(false)
                assertFalse(source.settings.first().includeVocabularyInSession)
            }
            withDataStore(file) { source ->
                assertFalse(source.settings.first().includeVocabularyInSession)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun chatContextMessageLimitDefaultsToUnlimitedAndSurvivesReopen() = runTest {
        val directory = Files.createTempDirectory("app-settings-context-limit-test").toFile()
        val file = directory.resolve("context_limit.preferences_pb")
        val unlimitedFile = directory.resolve("context_limit_unlimited.preferences_pb")

        try {
            withDataStore(file) { source ->
                assertNull(source.settings.first().chatContextMessageLimit)
                source.updateChatContextMessageLimit(20)
                assertEquals(20, source.settings.first().chatContextMessageLimit)
            }
            withDataStore(file) { source ->
                assertEquals(20, source.settings.first().chatContextMessageLimit)
            }
            // FileStorage cannot replace an existing file on the Windows JVM, so only
            // one write per DataStore instance is exercised here.
            withDataStore(unlimitedFile) { source ->
                source.updateChatContextMessageLimit(null)
                assertNull(source.settings.first().chatContextMessageLimit)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun customAndEmptyPromptsSurviveDataStoreReopen() = runTest {
        val directory = Files.createTempDirectory("app-settings-test").toFile()
        val customFile = directory.resolve("custom.preferences_pb")
        val emptyFile = directory.resolve("empty.preferences_pb")
        val defaultPrompt = AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT
        val customPrompt = "  Speak slowly.\nAsk one question at a time.  "

        try {
            withDataStore(customFile) { source ->
                assertEquals(defaultPrompt, source.settings.first().additionalSystemPrompt)
                source.updateAdditionalSystemPrompt(customPrompt)
            }
            withDataStore(customFile) { source ->
                assertEquals(customPrompt, source.settings.first().additionalSystemPrompt)
            }
            // FileStorage cannot replace an existing file on the Windows JVM.
            withDataStore(emptyFile) { source ->
                source.updateAdditionalSystemPrompt("")
            }
            withDataStore(emptyFile) { source ->
                assertEquals("", source.settings.first().additionalSystemPrompt)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun resetRemovesTheOverrideAndRestoresTheDefault() = runTest {
        val dataStore = object : DataStore<Preferences> {
            override val data = MutableStateFlow(emptyPreferences())

            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                return transform(data.value).also { data.value = it }
            }
        }
        val source = AndroidSettingsLocalDataSource(dataStore)

        source.updateAdditionalSystemPrompt("")
        assertEquals("", source.settings.first().additionalSystemPrompt)
        source.resetAdditionalSystemPrompt()

        assertEquals(emptyPreferences(), dataStore.data.value)
        assertEquals(AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT, source.settings.first().additionalSystemPrompt)
    }

    @Test
    fun promptHistorySurvivesDataStoreReopen() = runTest {
        val directory = Files.createTempDirectory("app-settings-history-test").toFile()
        val file = directory.resolve("history.preferences_pb")
        val entries = listOf(
            PromptHistoryEntry(id = "2", text = "Second", savedAtEpochMs = 2000L),
            PromptHistoryEntry(id = "1", text = "First", savedAtEpochMs = 1000L),
        )

        try {
            withDataStore(file) { source ->
                assertEquals(emptyList(), source.promptHistory.first())
                source.savePromptHistory(entries)
                assertEquals(entries, source.promptHistory.first())
            }
            withDataStore(file) { source ->
                assertEquals(entries, source.promptHistory.first())
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun malformedPromptHistoryJsonFallsBackToEmptyList() = runTest {
        val dataStore = object : DataStore<Preferences> {
            override val data = MutableStateFlow(
                preferencesOf(stringPreferencesKey("additional_system_prompt_history") to "{not valid json"),
            )

            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                return transform(data.value).also { data.value = it }
            }
        }
        val source = AndroidSettingsLocalDataSource(dataStore)

        assertEquals(emptyList(), source.promptHistory.first())
    }

    @Test
    fun reasoningEffortsDefaultToAutoAndSurviveDataStoreReopen() = runTest {
        val directory = Files.createTempDirectory("app-settings-reasoning-test").toFile()
        // FileStorage cannot replace an existing file on the Windows JVM, so
        // each role gets its own file (one write per file, then reopen).
        val stsFile = directory.resolve("sts_reasoning_effort.preferences_pb")
        val summarizationFile = directory.resolve("summarization_reasoning_effort.preferences_pb")
        val chatAgentFile = directory.resolve("chat_agent_reasoning_effort.preferences_pb")

        try {
            withDataStore(stsFile) { source ->
                assertEquals(ReasoningEffort.AUTO, source.settings.first().stsReasoningEffort)
                source.updateStsReasoningEffort(ReasoningEffort.LOW)
                assertEquals(ReasoningEffort.LOW, source.settings.first().stsReasoningEffort)
            }
            withDataStore(stsFile) { source ->
                assertEquals(ReasoningEffort.LOW, source.settings.first().stsReasoningEffort)
            }

            withDataStore(summarizationFile) { source ->
                assertEquals(ReasoningEffort.AUTO, source.settings.first().summarizationReasoningEffort)
                source.updateSummarizationReasoningEffort(ReasoningEffort.MINIMAL)
                assertEquals(ReasoningEffort.MINIMAL, source.settings.first().summarizationReasoningEffort)
            }
            withDataStore(summarizationFile) { source ->
                assertEquals(ReasoningEffort.MINIMAL, source.settings.first().summarizationReasoningEffort)
            }

            withDataStore(chatAgentFile) { source ->
                assertEquals(ReasoningEffort.AUTO, source.settings.first().chatAgentReasoningEffort)
                source.updateChatAgentReasoningEffort(ReasoningEffort.MEDIUM)
                assertEquals(ReasoningEffort.MEDIUM, source.settings.first().chatAgentReasoningEffort)
            }
            withDataStore(chatAgentFile) { source ->
                assertEquals(ReasoningEffort.MEDIUM, source.settings.first().chatAgentReasoningEffort)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun unknownStoredReasoningEffortValuesFallBackToAuto() = runTest {
        val dataStore = object : DataStore<Preferences> {
            override val data = MutableStateFlow(
                preferencesOf(
                    stringPreferencesKey("sts_reasoning_effort") to "bogus",
                    stringPreferencesKey("summarization_reasoning_effort") to "high",
                    stringPreferencesKey("chat_agent_reasoning_effort") to "",
                ),
            )

            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                return transform(data.value).also { data.value = it }
            }
        }
        val source = AndroidSettingsLocalDataSource(dataStore)

        val settings = source.settings.first()
        assertEquals(ReasoningEffort.AUTO, settings.stsReasoningEffort)
        assertEquals(ReasoningEffort.HIGH, settings.summarizationReasoningEffort)
        assertEquals(ReasoningEffort.AUTO, settings.chatAgentReasoningEffort)
    }

    private suspend fun withDataStore(file: File, test: suspend (AndroidSettingsLocalDataSource) -> Unit) {
        val job = SupervisorJob()
        val dataStore = PreferenceDataStoreFactory.create(scope = CoroutineScope(Dispatchers.IO + job)) { file }
        try {
            test(AndroidSettingsLocalDataSource(dataStore))
        } finally {
            job.cancelAndJoin()
        }
    }
}
