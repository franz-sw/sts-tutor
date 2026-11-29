package de.franzsw.ststutor.vocabulary.domain

import kotlinx.coroutines.flow.Flow

interface TargetLanguageProvider {
    val targetLanguage: Flow<String>
}
