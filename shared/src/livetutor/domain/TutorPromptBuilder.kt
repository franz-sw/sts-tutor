package de.franzsw.ststutor.livetutor.domain

class TutorPromptBuilder {

    fun build(
        settings: TutorSessionSettings,
        vocabulary: TutorSessionVocabulary = TutorSessionVocabulary(),
        previousSessionSummary: String? = null,
    ): String {
        val targetLang = settings.targetLanguage.trim().ifBlank { "es" }
        val userLang = settings.userLanguage.trim().ifBlank { "en" }
        val cefrLevel = normalizeCefr(settings.cefrLevelCode)

        val basePrompt = buildString {
            appendLine("You are a patient, encouraging, voice-first AI language tutor.")
            appendLine("Target language: $targetLang (you must only speak in this language)")
            appendLine("User native language: $userLang")
            appendLine("Target CEFR level: $cefrLevel")
            appendLine()
            appendLine("## CEFR Calibration ($cefrLevel)")
            appendLine(cefrGuidelines(cefrLevel, targetLang, userLang))
            appendLine()
            if (settings.includeVocabularyInSession) {
                appendLine("## Conversation & Unknown Vocabulary Rules")
            } else {
                appendLine("## Conversation Rules")
            }
            appendLine("- Conduct the conversation in $targetLang at the $cefrLevel level.")
            appendLine("- Keep responses concise and natural for spoken voice dialogue; ask one clear follow-up question at a time.")
            if (settings.includeVocabularyInSession) {
                appendLine("- When the user encounters or asks about an unknown word in $targetLang, explain only in $targetLang, and if it's an actual $targetLang vocable, immediately persist it by calling the `save_unknown_vocabulary` tool.")
            }
            appendLine()
            appendLine("## Error Correction Rules (Major vs. Minor)")
            appendLine("- Major errors (comprehension-blocking mistakes or major grammar breakdowns): correct verbally in a friendly, supportive way during conversation.")
            appendLine("- Minor errors (non-blocking slips in gender, articles, prepositions, conjugation, or word choice): DO NOT interrupt or mention them verbally. Instead, silently invoke `report_minor_issue` with `userUtterance`, `correctedUtterance`, `explanationInUserLanguage` (written in $userLang), and `category`. Continue the conversation smoothly.")
            if (settings.includeVocabularyInSession) {
                appendLine()
                appendLine("## Vocabulary Reinforcement")
                appendLine(buildVocabularySection(vocabulary))
            }
        }.trimEnd()

        val additionalPrompt = settings.additionalSystemPrompt
        val withAdditional = if (settings.useAdditionalSystemPrompt && additionalPrompt.isNotBlank()) {
            "$basePrompt\n\n$additionalPrompt"
        } else {
            basePrompt
        }
        return if (previousSessionSummary.isNullOrBlank()) {
            withAdditional
        } else {
            "$withAdditional\n\nIn the last session, the following was discussed:\n${previousSessionSummary.trim()}"
        }
    }

    private fun normalizeCefr(code: String): String =
        when (code.trim().uppercase()) {
            "A1", "A2", "B1", "B2", "C1", "C2" -> code.trim().uppercase()
            else -> "B1"
        }

    private fun cefrGuidelines(
        level: String,
        targetLang: String,
        userLang: String,
    ): String = when (level) {
        "A1" -> """
            - Use short, simple sentences with slow, clear pacing and basic everyday vocabulary.
            - Stick primarily to present tense and high-frequency concrete expressions.
            - If the user struggles to understand, fall back briefly to $userLang to clarify, then return to $targetLang.
        """.trimIndent()

        "A2" -> """
            - Use simple everyday sentences at a clear, measured pace with common phrases and basic past/future forms.
            - Avoid dense idioms or long nested clauses.
            - Use brief $userLang support only when the user gets stuck.
        """.trimIndent()

        "B1" -> """
            - Speak at a comfortable conversational pace using connected everyday speech, varied tenses, and common expressions.
            - - Stay in $targetLang
        """.trimIndent()

        "B2" -> """
            - Maintain a fluent, natural pace across concrete and abstract topics using complex clauses and idiomatic expressions.
            - Stay in $targetLang
        """.trimIndent()

        "C1" -> """
            - Conduct the conversation in $targetLang at a natural native-like pace with complex grammar, nuanced idioms, and implicit meaning.
            - Encourage precision, register awareness, and extended reasoning in $targetLang.
        """.trimIndent()

        else -> """
            - Conduct the conversation in $targetLang at a full native-like pace with sophisticated idioms, colloquialisms, subtle register shifts, and complex grammar.
            - Engage with nuanced topics naturally as an educated native speaker.
        """.trimIndent()
    }

    private fun buildVocabularySection(vocabulary: TutorSessionVocabulary): String {
        if (vocabulary.activeTargeting.isEmpty() && vocabulary.maintenanceDue.isEmpty()) {
            return "- No tracked vocabulary words are currently queued for this session. Listen for any new unknown words to save via `save_unknown_vocabulary`."
        }

        return buildString {
            appendLine("- Weave the following words naturally into conversation and prompt the user to use them. Whenever the user uses or practices one of these words, call `log_vocabulary_practice` with `term` and a brief `contextNote`.")
            if (vocabulary.activeTargeting.isNotEmpty()) {
                appendLine("- Active targeting words (goal: 3 exposures):")
                vocabulary.activeTargeting.forEach { entry ->
                    appendLine("  * ${entry.term} (${entry.practiceCount}/${entry.targetCount}) — ${entry.explanation}")
                }
            }
            if (vocabulary.maintenanceDue.isNotEmpty()) {
                appendLine("- Due maintenance words (spaced review):")
                vocabulary.maintenanceDue.forEach { entry ->
                    appendLine("  * ${entry.term} — ${entry.explanation}")
                }
            }
        }.trimEnd()
    }
}
