package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.livetutor.data.GrokVoiceProvider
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

        assertEquals(listOf(GrokVoiceProvider.PROVIDER_ID), catalog.availableProviders().map { it.id })
        assertEquals(
            listOf("xAI Grok Voice 3.0"),
            catalog.availableProviders().map { it.displayName },
        )
        val models = catalog.modelsForProvider(GrokVoiceProvider.PROVIDER_ID)
        assertEquals(listOf("grok-voice-3.0", "grok-voice-latest"), models.map { it.id })
        assertEquals("grok-voice-3.0", catalog.defaultModelNameForProvider(GrokVoiceProvider.PROVIDER_ID))
        assertTrue(models.any { it.id == catalog.defaultModelNameForProvider(GrokVoiceProvider.PROVIDER_ID) })
        assertEquals(GrokVoiceProvider.PROVIDER_ID, catalog.defaultProviderId())
    }
}
