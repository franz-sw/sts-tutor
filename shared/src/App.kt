package de.franzsw.ststutor

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import de.franzsw.ststutor.chat.presentation.chatEntries
import de.franzsw.ststutor.core.presentation.design_system.theme.AppTheme
import de.franzsw.ststutor.core.presentation.navigation.AppRoute
import de.franzsw.ststutor.core.presentation.navigation.ChatRoute
import de.franzsw.ststutor.core.presentation.navigation.LiveTutorRoute
import de.franzsw.ststutor.core.presentation.navigation.SettingsRoute
import de.franzsw.ststutor.core.presentation.navigation.VocabularyRoute
import de.franzsw.ststutor.core.presentation.navigation.isSettingsDestination
import de.franzsw.ststutor.core.presentation.navigation.navConfig
import de.franzsw.ststutor.core.presentation.navigation.selectTopLevelRoute
import de.franzsw.ststutor.livetutor.presentation.livetutorEntries
import de.franzsw.ststutor.settings.presentation.settingsEntries
import de.franzsw.ststutor.vocabulary.presentation.vocabularyEntries
import org.jetbrains.compose.reload.DevelopmentEntryPoint

private data class TopLevelDestination(
    val route: AppRoute,
    val label: String,
    val badge: String,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(route = LiveTutorRoute, label = "Live", badge = "L"),
    TopLevelDestination(route = ChatRoute, label = "Chat", badge = "C"),
    TopLevelDestination(route = VocabularyRoute, label = "Data", badge = "D"),
    TopLevelDestination(route = SettingsRoute, label = "Settings", badge = "S"),
)

@Composable
@Preview
@DevelopmentEntryPoint
fun App() {
    AppTheme {
        val backStack = rememberNavBackStack(navConfig, LiveTutorRoute)
        val currentRoute = backStack.lastOrNull()

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                NavigationBar {
                    topLevelDestinations.forEach { destination ->
                        val isSelected = if (destination.route == SettingsRoute) {
                            isSettingsDestination(currentRoute)
                        } else {
                            currentRoute == destination.route
                        }
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { selectTopLevelRoute(backStack, destination.route) },
                            icon = {
                                Text(
                                    text = destination.badge,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                            },
                            label = { Text(destination.label) },
                        )
                    }
                }
            },
        ) { innerPadding ->
            NavDisplay(
                backStack = backStack,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                onBack = { backStack.removeLastOrNull() },
                entryProvider = entryProvider<NavKey> {
                    livetutorEntries(
                        backStack = backStack,
                        onNavigateToSettings = { selectTopLevelRoute(backStack, SettingsRoute) },
                    )
                    chatEntries(
                        backStack = backStack,
                        onNavigateToSettings = { selectTopLevelRoute(backStack, SettingsRoute) },
                    )
                    vocabularyEntries(backStack)
                    settingsEntries(backStack)
                },
            )
        }
    }
}
