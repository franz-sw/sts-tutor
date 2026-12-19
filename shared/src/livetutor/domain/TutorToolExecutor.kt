package de.franzsw.ststutor.livetutor.domain

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class TutorToolExecutor(
    private val vocabularyPort: TutorVocabularyPort,
    private val nowEpochMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val idGenerator: () -> String = { generateId() },
) {
    private val json = Json {
        ignoreUnknownKeys = true
    }

    suspend fun execute(
        request: ToolCallRequest,
        settings: TutorSessionSettings,
        onMinorIssue: (MinorIssueFeedback) -> Unit,
        onVocabularyActivity: (VocabularyActivityNotification) -> Unit,
    ): ToolCallResult = when (request.name) {
        TutorTools.SAVE_UNKNOWN_VOCABULARY -> if (settings.includeVocabularyInSession) {
            handleSaveUnknownVocabulary(
                request = request,
                settings = settings,
                onVocabularyActivity = onVocabularyActivity,
            )
        } else {
            vocabularyDisabledResult(request)
        }

        TutorTools.LOG_VOCABULARY_PRACTICE -> if (settings.includeVocabularyInSession) {
            handleLogVocabularyPractice(
                request = request,
                settings = settings,
                onVocabularyActivity = onVocabularyActivity,
            )
        } else {
            vocabularyDisabledResult(request)
        }

        TutorTools.REPORT_MINOR_ISSUE -> handleReportMinorIssue(
            request = request,
            onMinorIssue = onMinorIssue,
        )

        else -> errorResult(
            callId = request.callId,
            message = "Unsupported tool '${request.name}'.",
        )
    }

    private suspend fun handleSaveUnknownVocabulary(
        request: ToolCallRequest,
        settings: TutorSessionSettings,
        onVocabularyActivity: (VocabularyActivityNotification) -> Unit,
    ): ToolCallResult {
        val args = decodeArgs<SaveUnknownVocabularyArgs>(request)
            ?: return errorResult(request.callId, "Invalid JSON arguments for ${TutorTools.SAVE_UNKNOWN_VOCABULARY}.")

        val term = args.term.trim()
        val explanation = args.explanation.trim()
        if (term.isEmpty() || explanation.isEmpty()) {
            return errorResult(
                callId = request.callId,
                message = "Both 'term' and 'explanation' must be non-blank.",
            )
        }

        val saved = vocabularyPort.addUnknownWord(
            term = term,
            targetLanguage = settings.targetLanguage,
            userLanguage = settings.userLanguage,
            explanation = explanation,
        )

        onVocabularyActivity(
            VocabularyActivityNotification(
                id = idGenerator(),
                term = saved.term,
                message = "Saved word: ${saved.term}",
                timestampEpochMs = nowEpochMs(),
            ),
        )

        val outputJson = buildJsonObject {
            put("status", "saved")
            put("term", saved.term)
            put("practiceCount", saved.practiceCount)
            put("targetCount", saved.targetCount)
        }.toString()

        return ToolCallResult(
            callId = request.callId,
            outputJson = outputJson,
            isError = false,
        )
    }

    private suspend fun handleLogVocabularyPractice(
        request: ToolCallRequest,
        settings: TutorSessionSettings,
        onVocabularyActivity: (VocabularyActivityNotification) -> Unit,
    ): ToolCallResult {
        val args = decodeArgs<LogVocabularyPracticeArgs>(request)
            ?: return errorResult(request.callId, "Invalid JSON arguments for ${TutorTools.LOG_VOCABULARY_PRACTICE}.")

        val term = args.term.trim()
        if (term.isEmpty()) {
            return errorResult(
                callId = request.callId,
                message = "'term' must be non-blank.",
            )
        }

        val outcome = vocabularyPort.recordPracticeByTerm(
            term = term,
            targetLanguage = settings.targetLanguage,
            contextNote = args.contextNote?.trim()?.takeIf { it.isNotEmpty() },
        ) ?: return errorResult(
            callId = request.callId,
            message = "Term '$term' was not found in vocabulary for '${settings.targetLanguage}'.",
        )

        val status = if (outcome.movedToMaintenance) {
            "moved_to_maintenance"
        } else {
            "active_targeting"
        }
        val progress = "${outcome.practiceCount}/${outcome.targetCount}"
        val activityMessage = if (outcome.movedToMaintenance) {
            "Mastered: ${outcome.term} (maintenance)"
        } else {
            "Practiced: ${outcome.term} ($progress)"
        }

        onVocabularyActivity(
            VocabularyActivityNotification(
                id = idGenerator(),
                term = outcome.term,
                message = activityMessage,
                timestampEpochMs = nowEpochMs(),
            ),
        )

        val outputJson = buildJsonObject {
            put("status", status)
            put("term", outcome.term)
            put("practiceCount", outcome.practiceCount)
            put("targetCount", outcome.targetCount)
            put("progress", progress)
        }.toString()

        return ToolCallResult(
            callId = request.callId,
            outputJson = outputJson,
            isError = false,
        )
    }

    private fun handleReportMinorIssue(
        request: ToolCallRequest,
        onMinorIssue: (MinorIssueFeedback) -> Unit,
    ): ToolCallResult {
        val args = decodeArgs<ReportMinorIssueArgs>(request)
            ?: return errorResult(request.callId, "Invalid JSON arguments for ${TutorTools.REPORT_MINOR_ISSUE}.")

        val userUtterance = args.userUtterance.trim()
        val correctedUtterance = args.correctedUtterance.trim()
        val explanation = args.explanationInUserLanguage.trim()
        val category = args.category.trim()

        if (userUtterance.isEmpty() || correctedUtterance.isEmpty() || explanation.isEmpty() || category.isEmpty()) {
            return errorResult(
                callId = request.callId,
                message = "All fields ('userUtterance', 'correctedUtterance', 'explanationInUserLanguage', 'category') must be non-blank.",
            )
        }

        onMinorIssue(
            MinorIssueFeedback(
                id = idGenerator(),
                userUtterance = userUtterance,
                correctedUtterance = correctedUtterance,
                explanationInUserLanguage = explanation,
                category = category,
                timestampEpochMs = nowEpochMs(),
            ),
        )

        return ToolCallResult(
            callId = request.callId,
            outputJson = """{"status":"ok"}""",
            isError = false,
        )
    }

    private inline fun <reified T> decodeArgs(request: ToolCallRequest): T? =
        try {
            json.decodeFromString<T>(request.argumentsJson)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun errorResult(callId: String, message: String): ToolCallResult =
        ToolCallResult(
            callId = callId,
            outputJson = buildJsonObject { put("error", message) }.toString(),
            isError = true,
        )

    private fun vocabularyDisabledResult(request: ToolCallRequest): ToolCallResult =
        errorResult(
            callId = request.callId,
            message = "Vocabulary tools are disabled for this session.",
        )

    companion object {
        @OptIn(ExperimentalUuidApi::class)
        private fun generateId(): String = Uuid.random().toString()
    }
}
