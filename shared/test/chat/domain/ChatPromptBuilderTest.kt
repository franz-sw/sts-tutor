package de.franzsw.ststutor.chat.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChatPromptBuilderTest {

    private val builder = ChatPromptBuilder()

    @Test
    fun a1AndA2InstructCorrectionsInUserLanguage() {
        listOf("A1", "A2").forEach { level ->
            val prompt = builder.build(
                targetLanguage = "hu",
                userLanguage = "de",
                cefrLevelCode = level,
            )
            assertTrue(prompt.contains("CEFR Calibration ($level)"))
            assertTrue(prompt.contains("Write every item in `corrections` in de (CEFR $level rule)."))
            assertTrue(prompt.contains("\"reply\""))
            assertTrue(prompt.contains("\"corrections\""))
        }
    }

    @Test
    fun b1ThroughC2InstructCorrectionsInTargetLanguage() {
        listOf("B1", "B2", "C1", "C2").forEach { level ->
            val prompt = builder.build(
                targetLanguage = "hu",
                userLanguage = "de",
                cefrLevelCode = level,
            )
            assertTrue(prompt.contains("CEFR Calibration ($level)"))
            assertTrue(prompt.contains("Write every item in `corrections` in hu (CEFR $level rule)."))
        }
    }

    @Test
    fun promptInstructsToIgnoreSpeechToTextTranscriptionErrors() {
        val prompt = builder.build(
            targetLanguage = "hu",
            userLanguage = "de",
            cefrLevelCode = "B1",
        )
        assertTrue(prompt.contains("Infer the user's intended meaning from context"))
        assertTrue(
            prompt.contains(
                "Ignore any apparent mistake that could plausibly have been caused by a speech-to-text transcription error"
            )
        )
        assertTrue(prompt.contains("treat it as a transcription error and leave it uncorrected"))
    }

    @Test
    fun additionalPromptIsAppendedWhenNonBlankAndOmittedWhenBlank() {
        val withAdditional = builder.build(
            targetLanguage = "es",
            userLanguage = "en",
            cefrLevelCode = "B1",
            additionalSystemPrompt = "Focus on travel phrases.",
        )
        assertTrue(withAdditional.endsWith("Focus on travel phrases."))

        val withoutAdditional = builder.build(
            targetLanguage = "es",
            userLanguage = "en",
            cefrLevelCode = "B1",
            additionalSystemPrompt = "   \n  ",
        )
        assertTrue(withoutAdditional.endsWith("}"))
        assertFalse(withoutAdditional.contains("Focus on travel phrases."))
    }

    @Test
    fun vocabularySectionIncludedOnlyWhenEnabled() {
        val vocab = ChatSessionVocabulary(
            activeTargeting = listOf(ChatVocabularyEntry("asztal", "table", 1)),
            maintenanceDue = listOf(ChatVocabularyEntry("ablak", "window", 3)),
        )

        val enabledPrompt = builder.build(
            targetLanguage = "hu",
            userLanguage = "de",
            cefrLevelCode = "B1",
            includeVocabulary = true,
            vocabulary = vocab,
        )
        assertTrue(enabledPrompt.contains("## Vocabulary Reinforcement"))
        assertTrue(enabledPrompt.contains("asztal (1/3): table"))
        assertTrue(enabledPrompt.contains("ablak: window"))

        val disabledPrompt = builder.build(
            targetLanguage = "hu",
            userLanguage = "de",
            cefrLevelCode = "B1",
            includeVocabulary = false,
            vocabulary = vocab,
        )
        assertFalse(disabledPrompt.contains("## Vocabulary Reinforcement"))
        assertFalse(disabledPrompt.contains("asztal"))
        assertFalse(disabledPrompt.contains("ablak"))
    }
}
