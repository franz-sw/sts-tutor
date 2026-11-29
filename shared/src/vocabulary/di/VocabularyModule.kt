package de.franzsw.ststutor.vocabulary.di

import de.franzsw.ststutor.vocabulary.data.VocabularyRepositoryImpl
import de.franzsw.ststutor.vocabulary.domain.VocabularyReinforcementEngine
import de.franzsw.ststutor.vocabulary.domain.VocabularyRepository
import de.franzsw.ststutor.vocabulary.presentation.VocabularyViewModel
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.bind
import org.koin.dsl.module

val vocabularyModule = module {
    singleOf(::VocabularyReinforcementEngine)
    singleOf(::VocabularyRepositoryImpl) bind VocabularyRepository::class
    viewModelOf(::VocabularyViewModel)
}
