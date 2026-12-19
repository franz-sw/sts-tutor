package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.livetutor.data.GrokVoiceProvider
import de.franzsw.ststutor.livetutor.data.OpenAiVoiceProvider
import de.franzsw.ststutor.livetutor.di.livetutorModule
import de.franzsw.ststutor.settings.domain.ProviderCatalog
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProviderCatalogDiTest {

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun providerCatalogResolvesGrokFromLivetutorModule() {
        val koinApp = startKoin {
            modules(
                module {
                    single<HttpClientEngine> {
                        MockEngine { respondOk() }
                    }
                },
                livetutorModule,
                module {
                    single<ProviderCatalog> {
                        RegistryProviderCatalog(providerRegistry = get())
                    }
                },
            )
        }

        val catalog = koinApp.koin.get<ProviderCatalog>()

        assertEquals(
            setOf(GrokVoiceProvider.PROVIDER_ID, OpenAiVoiceProvider.PROVIDER_ID),
            catalog.availableProviders().map { it.id }.toSet(),
        )
        assertEquals(
            setOf("xAI Grok Voice 3.0", "OpenAI Realtime"),
            catalog.availableProviders().map { it.displayName }.toSet(),
        )
        val grokModels = catalog.modelsForProvider(GrokVoiceProvider.PROVIDER_ID)
        assertEquals(listOf("grok-voice-3.0", "grok-voice-latest"), grokModels.map { it.id })
        assertEquals("grok-voice-3.0", catalog.defaultModelNameForProvider(GrokVoiceProvider.PROVIDER_ID))
        assertTrue(grokModels.any { it.id == catalog.defaultModelNameForProvider(GrokVoiceProvider.PROVIDER_ID) })

        val openAiModels = catalog.modelsForProvider(OpenAiVoiceProvider.PROVIDER_ID)
        assertEquals(listOf("gpt-realtime-2.1", "gpt-realtime-2.1-mini"), openAiModels.map { it.id })
        assertEquals("gpt-realtime-2.1", catalog.defaultModelNameForProvider(OpenAiVoiceProvider.PROVIDER_ID))
        assertTrue(openAiModels.any { it.id == catalog.defaultModelNameForProvider(OpenAiVoiceProvider.PROVIDER_ID) })

        assertEquals(catalog.availableProviders().first().id, catalog.defaultProviderId())
    }
}
