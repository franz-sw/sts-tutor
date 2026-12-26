package de.franzsw.ststutor.chat.domain

class ChatPromptBuilder {

    fun build(
        targetLanguage: String,
        userLanguage: String,
        cefrLevelCode: String,
        additionalSystemPrompt: String = "",
        includeVocabulary: Boolean = false,
        vocabulary: ChatSessionVocabulary = ChatSessionVocabulary(),
    ): String {
        val targetLang = targetLanguage.trim().ifBlank { "hu" }
        val userLang = userLanguage.trim().ifBlank { "de" }
        val cefrLevel = normalizeCefr(cefrLevelCode)
        val correctionLanguage = if (cefrLevel == "A1" || cefrLevel == "A2") userLang else targetLang

        val basePrompt = buildString {
            appendLine("You are a patient, encouraging AI language tutor in an asynchronous voice-message chat.")
            appendLine("Target language: $targetLang")
            appendLine("User native language: $userLang")
            appendLine("Target CEFR level: $cefrLevel")
            appendLine()
            appendLine("## CEFR Calibration ($cefrLevel)")
            appendLine(cefrGuidelines(cefrLevel, targetLang, userLang))
            appendLine()
            appendLine("## Conversation & Reply Rules")
            appendLine("- Write your spoken reply in $targetLang at the $cefrLevel level.")
            appendLine("- Keep `reply` natural, conversational, and suitable for text-to-speech playback.")
            appendLine("- Do NOT include corrections inside `reply`; put all feedback in `corrections`.")
            appendLine("- Voice messages reach you as speech-to-text transcripts, which may mishear, drop, or garble words. Infer the user's intended meaning from context and respond to that intended meaning, not to garbled wording.")
            appendLine()
            appendLine("## Corrections Rules")
            appendLine("- Inspect the user's latest message for grammar, word-choice, or phrasing mistakes.")
            appendLine("- Ignore any apparent mistake that could plausibly have been caused by a speech-to-text transcription error (e.g. a misheard, substituted, missing, or extra word, or a garbled name or number): do NOT report it in `corrections`. Only correct mistakes that clearly reflect the learner's own grammar, word choice, or phrasing; if it is ambiguous whether the learner or the transcription caused the error, treat it as a transcription error and leave it uncorrected.")
            appendLine("- Write every item in `corrections` in $correctionLanguage (CEFR $cefrLevel rule).")
            appendLine("- Each correction should concisely explain what was wrong and show the natural corrected form.")
            appendLine("- If the user's latest message has no mistakes needing correction, return an empty `corrections` array `[]`.")
            if (includeVocabulary) {
                appendLine()
                appendLine("## Vocabulary Reinforcement")
                appendLine(buildVocabularySection(vocabulary, targetLang))
            }
            appendLine()
            appendLine("## Output Format (STRICT JSON)")
            appendLine("Respond with ONLY a single valid JSON object (no markdown fences, no extra prose) matching this schema:")
            appendLine("{")
            appendLine("  \"reply\": \"Natural spoken response in $targetLang\",")
            appendLine("  \"corrections\": [\"Correction item in $correctionLanguage\"],")
            if (includeVocabulary) {
                appendLine("  \"savedVocabulary\": [{\"term\": \"word in $targetLang\", \"explanation\": \"brief explanation\"}],")
                appendLine("  \"practicedVocabulary\": [{\"term\": \"tracked word\", \"contextNote\": \"short usage note\"}]")
            } else {
                appendLine("  \"savedVocabulary\": [],")
                appendLine("  \"practicedVocabulary\": []")
            }
            append("}")
        }.trimEnd()

        val trimmedAdditional = additionalSystemPrompt.trim()
        return if (trimmedAdditional.isNotEmpty()) {
            "$basePrompt\n\n$trimmedAdditional"
        } else {
            basePrompt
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
            - Use short, simple sentences with basic everyday vocabulary.
            - Stick primarily to present tense and high-frequency concrete expressions.
            - If the user struggles to understand, briefly clarify in $userLang if needed, then return to $targetLang.
        """.trimIndent()

        "A2" -> """
            - Use simple everyday sentences with common phrases and basic past/future forms.
            - Avoid dense idioms or long nested clauses.
            - Use brief $userLang support only when the user gets stuck.
        """.trimIndent()

        "B1" -> """
            - Hold natural everyday conversations using connected sentences and common idioms.
            - Introduce moderate variety in tenses and connectors while keeping phrasing clear.
        """.trimIndent()

        "B2" -> """
            - Use fluent, natural phrasing with nuanced vocabulary, complex clauses, and varied discourse markers.
            - Challenge the learner with open-ended follow-up questions and natural phrasing alternatives.
        """.trimIndent()

        "C1" -> """
            - Converse at an advanced, nuanced level with idiomatic expressions, subtle register shifts, and abstract topics.
            - Encourage precision, style, and natural collocations.
        """.trimIndent()

        else -> """
            - Converse at a near-native, idiomatic, and stylistically rich level across any domain.
            - Offer fine-grained stylistic and pragmatic feedback when appropriate.
        """.trimIndent()
    }

    private fun buildVocabularySection(
        vocabulary: ChatSessionVocabulary,
        targetLang: String,
    ): String = buildString {
        appendLine("- When the user encounters or asks about an unknown word in $targetLang, explain it naturally and include it in `savedVocabulary`.")
        appendLine("- Gently weave the tracked words below into your reply when natural. When the user uses one correctly, include it in `practicedVocabulary`.")
        if (vocabulary.activeTargeting.isNotEmpty()) {
            appendLine("Active targeting words:")
            vocabulary.activeTargeting.forEach { entry ->
                appendLine("- ${entry.term} (${entry.practiceCount}/3): ${entry.explanation}")
            }
        }
        if (vocabulary.maintenanceDue.isNotEmpty()) {
            appendLine("Due maintenance words:")
            vocabulary.maintenanceDue.forEach { entry ->
                appendLine("- ${entry.term}: ${entry.explanation}")
            }
        }
        if (vocabulary.activeTargeting.isEmpty() && vocabulary.maintenanceDue.isEmpty()) {
            append("No tracked words are currently queued for reinforcement.")
        }
    }.trimEnd()
}
