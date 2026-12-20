package de.franzsw.ststutor.livetutor.domain

import de.franzsw.ststutor.settings.domain.AppSettings
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class TutorPromptBuilderTest {

    private val builder = TutorPromptBuilder()

    @Test
    fun nonBlankAdditionalInstructionsFollowTheCompleteBasePromptVerbatimInBothVocabularyModes() {
        val settings = TutorSessionSettings("es", "en", "B1", "grok_voice", "grok-voice-3.0", "secret")
        val vocabulary = TutorSessionVocabulary(
            activeTargeting = listOf(TutorVocabularyEntry("1", "madrugar", "to wake up early", 1)),
        )

        for (includeVocabulary in listOf(true, false)) {
            val modeSettings = settings.copy(includeVocabularyInSession = includeVocabulary)
            val basePrompt = builder.build(modeSettings, vocabulary)

            for (additionalPrompt in listOf(AppSettings.DEFAULT_ADDITIONAL_SYSTEM_PROMPT, "  First line\nSecond line  ")) {
                assertEquals(
                    "$basePrompt\n\n$additionalPrompt",
                    builder.build(modeSettings.copy(additionalSystemPrompt = additionalPrompt), vocabulary),
                )
            }
            assertEquals(
                basePrompt,
                builder.build(modeSettings.copy(additionalSystemPrompt = " \n\t"), vocabulary),
            )
        }
    }

    @Test
    fun vocabularyDisabledPromptOmitsVocabularyGuidanceAndToolNames() {
        val prompt = builder.build(
            settings = TutorSessionSettings(
                targetLanguage = "es",
                userLanguage = "en",
                cefrLevelCode = "B1",
                providerId = "grok_voice",
                modelName = "grok-voice-3.0",
                apiKey = "secret",
                includeVocabularyInSession = false,
            ),
            vocabulary = TutorSessionVocabulary(
                activeTargeting = listOf(
                    TutorVocabularyEntry("1", "madrugar", "to wake up early", 1),
                ),
            ),
        )

        assertContains(prompt, "## Conversation Rules")
        assertFalse(prompt.contains("## Conversation & Unknown Vocabulary Rules"))
        assertFalse(prompt.contains("## Vocabulary Reinforcement"))
        assertFalse(prompt.contains("save_unknown_vocabulary"))
        assertFalse(prompt.contains("log_vocabulary_practice"))
        assertFalse(prompt.contains("madrugar"))
        assertContains(prompt, "report_minor_issue")
    }

    @Test
    fun beginnerA1PromptIncludesSimplifiedPacingAndNativeFallback() {
        val prompt = builder.build(
            settings = TutorSessionSettings(
                targetLanguage = "es",
                userLanguage = "en",
                cefrLevelCode = "A1",
                providerId = "grok_voice",
                modelName = "grok-voice-3.0",
                apiKey = "secret",
            ),
        )

        assertContains(prompt, "Target language: es")
        assertContains(prompt, "User native language: en")
        assertContains(prompt, "Target CEFR level: A1")
        assertContains(prompt, "short, simple sentences")
        assertContains(prompt, "slow, clear pacing")
        assertContains(prompt, "fall back briefly to en")
    }

    @Test
    fun allCefrLevelsProduceDistinctCalibratedGuidelines() {
        val levels = listOf("A1", "A2", "B1", "B2", "C1", "C2")
        val prompts = levels.associateWith { level ->
            builder.build(
                settings = TutorSessionSettings(
                    targetLanguage = "fr",
                    userLanguage = "de",
                    cefrLevelCode = level,
                    providerId = "grok_voice",
                    modelName = "grok-voice-3.0",
                    apiKey = "secret",
                ),
            )
        }

        levels.forEach { level ->
            val prompt = prompts.getValue(level)
            assertContains(prompt, "Target CEFR level: $level")
            assertContains(prompt, "Target language: fr")
            assertContains(prompt, "User native language: de")
        }

        assertContains(prompts.getValue("A2"), "basic past/future forms")
        assertContains(prompts.getValue("B1"), "comfortable conversational pace")
        assertContains(prompts.getValue("B2"), "complex clauses")
        assertContains(prompts.getValue("C1"), "natural native-like pace")
        assertContains(prompts.getValue("C1"), "nuanced idioms")
        assertContains(prompts.getValue("C2"), "full native-like pace")
        assertContains(prompts.getValue("C2"), "sophisticated idioms")
    }

    @Test
    fun injectsActiveAndDueMaintenanceVocabularyWithPracticeToolInstruction() {
        val prompt = builder.build(
            settings = TutorSessionSettings(
                targetLanguage = "es",
                userLanguage = "en",
                cefrLevelCode = "B1",
                providerId = "grok_voice",
                modelName = "grok-voice-3.0",
                apiKey = "secret",
            ),
            vocabulary = TutorSessionVocabulary(
                activeTargeting = listOf(
                    TutorVocabularyEntry(
                        id = "1",
                        term = "madrugar",
                        explanation = "to wake up early",
                        practiceCount = 1,
                        targetCount = 3,
                    ),
                ),
                maintenanceDue = listOf(
                    TutorVocabularyEntry(
                        id = "2",
                        term = "aprovechar",
                        explanation = "to take advantage of",
                        practiceCount = 3,
                        targetCount = 3,
                    ),
                ),
            ),
        )

        assertContains(prompt, "madrugar (1/3) — to wake up early")
        assertContains(prompt, "aprovechar — to take advantage of")
        assertContains(prompt, "log_vocabulary_practice")
        assertFalse(prompt.contains("No tracked vocabulary words are currently queued"))
    }

    @Test
    fun includesMajorVerbalVsMinorSilentErrorHandlingAndToolNames() {
        val prompt = builder.build(
            settings = TutorSessionSettings(
                targetLanguage = "hu",
                userLanguage = "en",
                cefrLevelCode = "B2",
                providerId = "grok_voice",
                modelName = "grok-voice-3.0",
                apiKey = "secret",
            ),
        )

        assertContains(prompt, "correct verbally")
        assertContains(prompt, "DO NOT interrupt or mention them verbally")
        assertContains(prompt, "report_minor_issue")
        assertContains(prompt, "written in en")
        assertContains(prompt, "save_unknown_vocabulary")
    }

    @Test
    fun disabledUseAdditionalSystemPromptOmitsAdditionalInstructions() {
        val settings = TutorSessionSettings(
            targetLanguage = "es",
            userLanguage = "en",
            cefrLevelCode = "B1",
            providerId = "grok_voice",
            modelName = "grok-voice-3.0",
            apiKey = "secret",
            additionalSystemPrompt = "Speak like a pirate.",
            useAdditionalSystemPrompt = false,
        )
        val basePrompt = builder.build(settings.copy(additionalSystemPrompt = "", useAdditionalSystemPrompt = true))
        assertEquals(basePrompt, builder.build(settings))
    }

    @Test
    fun previousSessionSummaryAppendsAfterBaseAndOptionalAdditionalPrompt() {
        val settings = TutorSessionSettings(
            targetLanguage = "es",
            userLanguage = "en",
            cefrLevelCode = "B1",
            providerId = "grok_voice",
            modelName = "grok-voice-3.0",
            apiKey = "secret",
            additionalSystemPrompt = "Extra instruction.",
            useAdditionalSystemPrompt = true,
        )
        val basePrompt = builder.build(settings.copy(additionalSystemPrompt = ""))
        val summaryText = "We practiced ordering tapas in Madrid."

        val withAdditionalAndSummary = builder.build(
            settings = settings,
            previousSessionSummary = summaryText,
        )
        assertEquals(
            "$basePrompt\n\nExtra instruction.\n\nIn the last session, the following was discussed:\n$summaryText",
            withAdditionalAndSummary,
        )

        val withoutAdditionalWithSummary = builder.build(
            settings = settings.copy(useAdditionalSystemPrompt = false),
            previousSessionSummary = summaryText,
        )
        assertEquals(
            "$basePrompt\n\nIn the last session, the following was discussed:\n$summaryText",
            withoutAdditionalWithSummary,
        )
    }
}
