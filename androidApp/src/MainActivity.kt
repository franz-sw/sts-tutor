package de.franzsw.ststutor

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import de.franzsw.ststutor.chat.di.androidChatModule
import de.franzsw.ststutor.core.di.androidCoreModule
import de.franzsw.ststutor.core.di.appModule
import de.franzsw.ststutor.livetutor.di.androidLiveTutorModule
import de.franzsw.ststutor.settings.di.androidSettingsModule
import de.franzsw.ststutor.vocabulary.di.androidVocabularyModule
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.GlobalContext
import org.koin.core.context.startKoin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (GlobalContext.getOrNull() == null) {
            startKoin {
                androidContext(applicationContext)
                modules(
                    appModule,
                    androidCoreModule,
                    androidSettingsModule,
                    androidLiveTutorModule,
                    androidChatModule,
                    androidVocabularyModule,
                )
            }
        }
        collectToasts(get())
        setContent {
            App()
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
