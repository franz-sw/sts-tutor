package de.franzsw.ststutor.livetutor.di

import de.franzsw.ststutor.livetutor.data.GrokVoiceProvider
import de.franzsw.ststutor.livetutor.data.OpenAiVoiceProvider
import de.franzsw.ststutor.livetutor.domain.ProviderRegistry
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class LiveTutorModuleTest {

    @AfterTest
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun providerRegistryResolvesGrokVoiceFromKoinModule() {
        val koinApp = startKoin {
            modules(
                module {
                    single<HttpClientEngine> {
                        MockEngine { respondOk() }
                    }
                },
                livetutorModule,
            )
        }

        val registry = koinApp.koin.get<ProviderRegistry>()
        val grok = registry.requireProvider(GrokVoiceProvider.PROVIDER_ID)
        val openAi = registry.requireProvider(OpenAiVoiceProvider.PROVIDER_ID)

        assertIs<GrokVoiceProvider>(grok)
        assertEquals("grok_voice", grok.id)
        assertEquals("xAI Grok Voice 3.0", grok.displayName)

        assertIs<OpenAiVoiceProvider>(openAi)
        assertEquals("openai_realtime", openAi.id)
        assertEquals("OpenAI Realtime", openAi.displayName)
    }
}
