package de.franzsw.ststutor.livetutor.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class TutorToolsTest {

    @Test
    fun definitionsForIncludesVocabularyToolsOnlyWhenEnabled() {
        assertEquals(
            TutorTools.definitions,
            TutorTools.definitionsFor(includeVocabulary = true),
        )
        assertEquals(
            listOf(TutorTools.reportMinorIssueDefinition),
            TutorTools.definitionsFor(includeVocabulary = false),
        )
    }
}
