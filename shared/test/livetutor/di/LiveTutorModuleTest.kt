package de.franzsw.ststutor.livetutor.di

import de.franzsw.ststutor.livetutor.data.GrokVoiceProvider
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
        val provider = registry.requireProvider(GrokVoiceProvider.PROVIDER_ID)

        assertIs<GrokVoiceProvider>(provider)
        assertEquals("grok_voice", provider.id)
        assertEquals("xAI Grok Voice 3.0", provider.displayName)
    }
}
