package de.franzsw.ststutor.core.presentation.navigation

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import kotlinx.serialization.modules.subclassesOfSealed

@Serializable
sealed interface AppRoute : NavKey

@Serializable
data object LiveTutorRoute : AppRoute

@Serializable
data object ChatRoute : AppRoute

@Serializable
data object VocabularyRoute : AppRoute

@Serializable
data object SettingsRoute : AppRoute

@Serializable
data object SettingsSetupRoute : AppRoute

@Serializable
data object SettingsPromptRoute : AppRoute

@Serializable
data object SettingsStatsRoute : AppRoute

fun isSettingsDestination(route: NavKey?): Boolean = when (route) {
    SettingsRoute,
    SettingsSetupRoute,
    SettingsPromptRoute,
    SettingsStatsRoute,
    -> true
    else -> false
}

@OptIn(ExperimentalSerializationApi::class)
val navConfig: SavedStateConfiguration = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclassesOfSealed<AppRoute>()
        }
    }
}

fun selectTopLevelRoute(backStack: NavBackStack<NavKey>, route: AppRoute): Boolean {
    if (backStack.lastOrNull() == route) return false
    backStack.clear()
    backStack.add(route)
    return true
}
