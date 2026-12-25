package de.franzsw.ststutor.core.di

import de.franzsw.ststutor.livetutor.data.GrokVoiceProvider
import de.franzsw.ststutor.livetutor.data.OpenAiVoiceProvider
import de.franzsw.ststutor.livetutor.data.OpenRouterVoiceProvider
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
            setOf(
                GrokVoiceProvider.PROVIDER_ID,
                OpenAiVoiceProvider.PROVIDER_ID,
                OpenRouterVoiceProvider.PROVIDER_ID,
            ),
            catalog.availableProviders().map { it.id }.toSet(),
        )
        assertEquals(
            setOf("xAI", "OpenAI", "OpenRouter"),
            catalog.availableProviders().map { it.displayName }.toSet(),
        )
        val grokModels = catalog.modelsForProvider(GrokVoiceProvider.PROVIDER_ID)
        assertEquals(listOf("grok-voice-3.0", "grok-voice-latest"), grokModels.map { it.id })
        assertEquals("grok-voice-3.0", catalog.defaultModelNameForProvider(GrokVoiceProvider.PROVIDER_ID))
        assertTrue(grokModels.any { it.id == catalog.defaultModelNameForProvider(GrokVoiceProvider.PROVIDER_ID) })
        val grokSummaryModels = catalog.summarizationModelsForProvider(GrokVoiceProvider.PROVIDER_ID)
        assertEquals(
            listOf("grok-4.7", "grok-4.6", "grok-4.5", "grok-4.3", "grok-4.20-non-reasoning", "grok-4.20-reasoning"),
            grokSummaryModels.map { it.id },
        )
        assertEquals("grok-4.7", catalog.defaultSummarizationModelNameForProvider(GrokVoiceProvider.PROVIDER_ID))

        val openAiModels = catalog.modelsForProvider(OpenAiVoiceProvider.PROVIDER_ID)
        assertEquals(listOf("gpt-realtime-2.1", "gpt-realtime-2.1-mini"), openAiModels.map { it.id })
        assertEquals("gpt-realtime-2.1", catalog.defaultModelNameForProvider(OpenAiVoiceProvider.PROVIDER_ID))
        assertTrue(openAiModels.any { it.id == catalog.defaultModelNameForProvider(OpenAiVoiceProvider.PROVIDER_ID) })
        val openAiSummaryModels = catalog.summarizationModelsForProvider(OpenAiVoiceProvider.PROVIDER_ID)
        assertEquals(
            listOf("gpt-5.4-mini", "gpt-5.4", "gpt-6.3-astra", "gpt-6.2-sol", "gpt-6-luna"),
            openAiSummaryModels.map { it.id },
        )
        assertEquals("gpt-5.4-mini", catalog.defaultSummarizationModelNameForProvider(OpenAiVoiceProvider.PROVIDER_ID))

        assertEquals(catalog.availableProviders().first().id, catalog.defaultProviderId())

        assertEquals(listOf("openrouter"), catalog.availableChatSttProviders().map { it.id })
        assertEquals(
            listOf("elevenlabs/scribe-v3", "deepgram/nova-3"),
            catalog.chatSttModelsForProvider("openrouter").map { it.id },
        )
        assertEquals(
            listOf("elevenlabs/eleven-flash-v2.5", "elevenlabs/eleven-v4-turbo"),
            catalog.chatTtsModelsForProvider("openrouter").map { it.id },
        )
        assertEquals(
            setOf(GrokVoiceProvider.PROVIDER_ID, OpenAiVoiceProvider.PROVIDER_ID, "openrouter"),
            catalog.availableChatAgentProviders().map { it.id }.toSet(),
        )
        assertEquals(grokSummaryModels, catalog.chatAgentModelsForProvider(GrokVoiceProvider.PROVIDER_ID))
        assertEquals(openAiSummaryModels, catalog.chatAgentModelsForProvider(OpenAiVoiceProvider.PROVIDER_ID))
    }
}
