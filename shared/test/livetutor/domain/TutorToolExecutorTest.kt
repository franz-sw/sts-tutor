package de.franzsw.ststutor.livetutor.domain

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TutorToolExecutorTest {

    private val defaultSettings = TutorSessionSettings(
        targetLanguage = "es",
        userLanguage = "en",
        cefrLevelCode = "B1",
        providerId = "grok_voice",
        modelName = "grok-voice-3.0",
        apiKey = "secret",
    )

    @Test
    fun saveUnknownVocabularyPersistsAndEmitsNotification() = runTest {
        val fakePort = FakeTutorVocabularyPort()
        val executor = TutorToolExecutor(
            vocabularyPort = fakePort,
            nowEpochMs = { 1_000L },
            idGenerator = { "notif-1" },
        )
        val activities = mutableListOf<VocabularyActivityNotification>()

        val result = executor.execute(
            request = ToolCallRequest(
                callId = "call-1",
                name = TutorTools.SAVE_UNKNOWN_VOCABULARY,
                argumentsJson = """{"term":"madrugar","explanation":"to wake up early","context":"Necesito madrugar."}""",
            ),
            settings = defaultSettings,
            onMinorIssue = {},
            onVocabularyActivity = { activities.add(it) },
        )

        assertFalse(result.isError)
        assertContains(result.outputJson, "\"status\":\"saved\"")
        assertContains(result.outputJson, "\"term\":\"madrugar\"")
        assertEquals(1, fakePort.addedWords.size)
        assertEquals("es", fakePort.addedWords.single().targetLanguage)
        assertEquals("en", fakePort.addedWords.single().userLanguage)
        assertEquals(1, activities.size)
        assertEquals("Saved word: madrugar", activities.single().message)
    }

    @Test
    fun saveUnknownVocabularyWithBlankTermOrInvalidJsonReturnsError() = runTest {
        val executor = TutorToolExecutor(vocabularyPort = FakeTutorVocabularyPort())

        val blankResult = executor.execute(
            request = ToolCallRequest(
                callId = "call-blank",
                name = TutorTools.SAVE_UNKNOWN_VOCABULARY,
                argumentsJson = """{"term":"   ","explanation":"something"}""",
            ),
            settings = defaultSettings,
            onMinorIssue = {},
            onVocabularyActivity = {},
        )
        assertTrue(blankResult.isError)

        val malformedResult = executor.execute(
            request = ToolCallRequest(
                callId = "call-malformed",
                name = TutorTools.SAVE_UNKNOWN_VOCABULARY,
                argumentsJson = """{not-valid-json""",
            ),
            settings = defaultSettings,
            onMinorIssue = {},
            onVocabularyActivity = {},
        )
        assertTrue(malformedResult.isError)
    }

    @Test
    fun logVocabularyPracticeReturnsTwoOfThreeThenMovedToMaintenance() = runTest {
        val fakePort = FakeTutorVocabularyPort(
            initialOutcomes = mutableMapOf(
                "madrugar" to mutableListOf(
                    TutorPracticeOutcome(term = "madrugar", practiceCount = 2, targetCount = 3, movedToMaintenance = false),
                    TutorPracticeOutcome(term = "madrugar", practiceCount = 3, targetCount = 3, movedToMaintenance = true),
                ),
            ),
        )
        val executor = TutorToolExecutor(
            vocabularyPort = fakePort,
            nowEpochMs = { 2_000L },
            idGenerator = { "notif-2" },
        )
        val activities = mutableListOf<VocabularyActivityNotification>()

        val secondHit = executor.execute(
            request = ToolCallRequest(
                callId = "call-hit-2",
                name = TutorTools.LOG_VOCABULARY_PRACTICE,
                argumentsJson = """{"term":"madrugar","contextNote":"Used in a sentence"}""",
            ),
            settings = defaultSettings,
            onMinorIssue = {},
            onVocabularyActivity = { activities.add(it) },
        )
        assertFalse(secondHit.isError)
        assertContains(secondHit.outputJson, "\"status\":\"active_targeting\"")
        assertContains(secondHit.outputJson, "2/3")
        assertEquals("Practiced: madrugar (2/3)", activities.last().message)

        val thirdHit = executor.execute(
            request = ToolCallRequest(
                callId = "call-hit-3",
                name = TutorTools.LOG_VOCABULARY_PRACTICE,
                argumentsJson = """{"term":"madrugar"}""",
            ),
            settings = defaultSettings,
            onMinorIssue = {},
            onVocabularyActivity = { activities.add(it) },
        )
        assertFalse(thirdHit.isError)
        assertContains(thirdHit.outputJson, "\"status\":\"moved_to_maintenance\"")
        assertContains(thirdHit.outputJson, "3/3")
        assertEquals("Mastered: madrugar (maintenance)", activities.last().message)
    }

    @Test
    fun logVocabularyPracticeForUntrackedTermReturnsError() = runTest {
        val executor = TutorToolExecutor(vocabularyPort = FakeTutorVocabularyPort())

        val result = executor.execute(
            request = ToolCallRequest(
                callId = "call-missing",
                name = TutorTools.LOG_VOCABULARY_PRACTICE,
                argumentsJson = """{"term":"desconocido"}""",
            ),
            settings = defaultSettings,
            onMinorIssue = {},
            onVocabularyActivity = {},
        )

        assertTrue(result.isError)
        assertContains(result.outputJson, "not found")
    }

    @Test
    fun reportMinorIssueEmitsFeedbackAndReturnsOkJson() = runTest {
        val executor = TutorToolExecutor(
            vocabularyPort = FakeTutorVocabularyPort(),
            nowEpochMs = { 3_000L },
            idGenerator = { "issue-1" },
        )
        val issues = mutableListOf<MinorIssueFeedback>()

        val result = executor.execute(
            request = ToolCallRequest(
                callId = "call-issue",
                name = TutorTools.REPORT_MINOR_ISSUE,
                argumentsJson = """{"userUtterance":"la problema","correctedUtterance":"el problema","explanationInUserLanguage":"'Problema' is masculine in Spanish.","category":"gender"}""",
            ),
            settings = defaultSettings,
            onMinorIssue = { issues.add(it) },
            onVocabularyActivity = {},
        )

        assertFalse(result.isError)
        assertEquals("""{"status":"ok"}""", result.outputJson)
        assertEquals(1, issues.size)
        assertEquals("la problema", issues.single().userUtterance)
        assertEquals("el problema", issues.single().correctedUtterance)
        assertEquals("gender", issues.single().category)
    }

    @Test
    fun vocabularyToolsAreRejectedWithoutPortWritesWhenDisabled() = runTest {
        val fakePort = FakeTutorVocabularyPort()
        val executor = TutorToolExecutor(vocabularyPort = fakePort)
        val disabledSettings = defaultSettings.copy(includeVocabularyInSession = false)
        val activities = mutableListOf<VocabularyActivityNotification>()

        val saveResult = executor.execute(
            request = ToolCallRequest(
                callId = "call-disabled-save",
                name = TutorTools.SAVE_UNKNOWN_VOCABULARY,
                argumentsJson = """{"term":"madrugar","explanation":"to wake up early"}""",
            ),
            settings = disabledSettings,
            onMinorIssue = {},
            onVocabularyActivity = { activities.add(it) },
        )
        val practiceResult = executor.execute(
            request = ToolCallRequest(
                callId = "call-disabled-practice",
                name = TutorTools.LOG_VOCABULARY_PRACTICE,
                argumentsJson = """{"term":"madrugar"}""",
            ),
            settings = disabledSettings,
            onMinorIssue = {},
            onVocabularyActivity = { activities.add(it) },
        )

        assertTrue(saveResult.isError)
        assertTrue(practiceResult.isError)
        assertContains(saveResult.outputJson, "disabled")
        assertContains(practiceResult.outputJson, "disabled")
        assertTrue(fakePort.addedWords.isEmpty())
        assertEquals(0, fakePort.recordPracticeCalls)
        assertTrue(activities.isEmpty())
    }

    @Test
    fun unknownToolNameReturnsErrorResult() = runTest {
        val executor = TutorToolExecutor(vocabularyPort = FakeTutorVocabularyPort())

        val result = executor.execute(
            request = ToolCallRequest(
                callId = "call-unknown",
                name = "non_existent_tool",
                argumentsJson = "{}",
            ),
            settings = defaultSettings,
            onMinorIssue = {},
            onVocabularyActivity = {},
        )

        assertTrue(result.isError)
        assertContains(result.outputJson, "Unsupported tool")
    }

    private class FakeTutorVocabularyPort(
        private val initialOutcomes: MutableMap<String, MutableList<TutorPracticeOutcome>> = mutableMapOf(),
    ) : TutorVocabularyPort {
        data class AddedWord(
            val term: String,
            val targetLanguage: String,
            val userLanguage: String,
            val explanation: String,
        )

        val addedWords = mutableListOf<AddedWord>()
        var recordPracticeCalls: Int = 0
            private set

        override suspend fun getSessionVocabulary(targetLanguage: String): TutorSessionVocabulary =
            TutorSessionVocabulary()

        override suspend fun addUnknownWord(
            term: String,
            targetLanguage: String,
            userLanguage: String,
            explanation: String,
        ): TutorVocabularyEntry {
            addedWords.add(AddedWord(term, targetLanguage, userLanguage, explanation))
            return TutorVocabularyEntry(
                id = "word-${addedWords.size}",
                term = term,
                explanation = explanation,
                practiceCount = 0,
            )
        }

        override suspend fun recordPracticeByTerm(
            term: String,
            targetLanguage: String,
            contextNote: String?,
        ): TutorPracticeOutcome? {
            recordPracticeCalls++
            val queue = initialOutcomes[term.trim().lowercase()] ?: return null
            if (queue.isEmpty()) return null
            return queue.removeAt(0)
        }
    }
}
