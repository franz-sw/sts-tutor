package de.franzsw.ststutor.livetutor.domain

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

@Serializable
data class SaveUnknownVocabularyArgs(
    val term: String = "",
    val explanation: String = "",
    val context: String? = null,
)

@Serializable
data class LogVocabularyPracticeArgs(
    val term: String = "",
    val contextNote: String? = null,
)

@Serializable
data class ReportMinorIssueArgs(
    val userUtterance: String = "",
    val correctedUtterance: String = "",
    val explanationInUserLanguage: String = "",
    val category: String = "",
)

object TutorTools {
    const val SAVE_UNKNOWN_VOCABULARY = "save_unknown_vocabulary"
    const val LOG_VOCABULARY_PRACTICE = "log_vocabulary_practice"
    const val REPORT_MINOR_ISSUE = "report_minor_issue"

    val saveUnknownVocabularyDefinition: ToolDefinition = ToolDefinition(
        name = SAVE_UNKNOWN_VOCABULARY,
        description = "Persist an unknown word or phrase the user encountered so it can be reinforced in future turns.",
        parameters = objectSchema(
            properties = mapOf(
                "term" to stringProperty("The unknown word or phrase in the target language."),
                "explanation" to stringProperty("Concise explanation of the term."),
                "context" to stringProperty("Optional example sentence or conversational context."),
            ),
            required = listOf("term", "explanation"),
        ),
    )

    val logVocabularyPracticeDefinition: ToolDefinition = ToolDefinition(
        name = LOG_VOCABULARY_PRACTICE,
        description = "Record a successful user practice exposure for a tracked active or maintenance vocabulary term.",
        parameters = objectSchema(
            properties = mapOf(
                "term" to stringProperty("The tracked vocabulary word or phrase practiced by the user."),
                "contextNote" to stringProperty("Optional brief note about how the user used the term."),
            ),
            required = listOf("term"),
        ),
    )

    val reportMinorIssueDefinition: ToolDefinition = ToolDefinition(
        name = REPORT_MINOR_ISSUE,
        description = "Silently display a non-intrusive visual feedback card for a minor, non-blocking language slip without interrupting the conversation verbally.",
        parameters = objectSchema(
            properties = mapOf(
                "userUtterance" to stringProperty("What the user actually said."),
                "correctedUtterance" to stringProperty("The natural corrected form in the target language."),
                "explanationInUserLanguage" to stringProperty("Brief explanation written in the user's native language."),
                "category" to stringProperty("Error category such as grammar, gender, preposition, conjugation, or vocabulary."),
            ),
            required = listOf(
                "userUtterance",
                "correctedUtterance",
                "explanationInUserLanguage",
                "category",
            ),
        ),
    )

    val definitions: List<ToolDefinition> = listOf(
        saveUnknownVocabularyDefinition,
        logVocabularyPracticeDefinition,
        reportMinorIssueDefinition,
    )

    fun definitionsFor(includeVocabulary: Boolean): List<ToolDefinition> =
        if (includeVocabulary) definitions else listOf(reportMinorIssueDefinition)

    private fun objectSchema(
        properties: Map<String, JsonObject>,
        required: List<String>,
    ): JsonObject = buildJsonObject {
        put("type", "object")
        putJsonObject("properties") {
            properties.forEach { (key, value) ->
                put(key, value)
            }
        }
        putJsonArray("required") {
            required.forEach { add(it) }
        }
    }

    private fun stringProperty(description: String): JsonObject = buildJsonObject {
        put("type", "string")
        put("description", description)
    }
}
