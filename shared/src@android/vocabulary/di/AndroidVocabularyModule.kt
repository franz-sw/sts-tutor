package de.franzsw.ststutor.vocabulary.di

import de.franzsw.ststutor.vocabulary.data.VocabularyDao
import de.franzsw.ststutor.vocabulary.data.VocabularyDatabase
import de.franzsw.ststutor.vocabulary.data.createVocabularyDatabase
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val androidVocabularyModule = module {
    single<VocabularyDatabase> { createVocabularyDatabase(androidContext()) }
    single<VocabularyDao> { get<VocabularyDatabase>().vocabularyDao() }
}
