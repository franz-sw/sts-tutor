package de.franzsw.ststutor.settings.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import de.franzsw.ststutor.core.presentation.design_system.components.DefaultClickableItem
import de.franzsw.ststutor.core.presentation.design_system.components.LCHeadline
import de.franzsw.ststutor.core.presentation.design_system.theme.AppTheme
import de.franzsw.ststutor.core.presentation.navigation.SettingsPromptRoute
import de.franzsw.ststutor.core.presentation.navigation.SettingsRoute
import de.franzsw.ststutor.core.presentation.navigation.SettingsSetupRoute
import de.franzsw.ststutor.core.presentation.navigation.SettingsStatsRoute
import org.koin.compose.viewmodel.koinViewModel

fun EntryProviderScope<NavKey>.settingsEntries(backStack: NavBackStack<NavKey>) {
    entry<SettingsRoute> {
        SettingsRoot(
            onOpenSetup = { backStack.add(SettingsSetupRoute) },
            onOpenPrompt = { backStack.add(SettingsPromptRoute) },
            onOpenStats = { backStack.add(SettingsStatsRoute) },
        )
    }
    entry<SettingsSetupRoute> {
        val viewModel: SettingsViewModel = koinViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SettingsSetupScreen(
            state = state,
            onAction = viewModel::onAction,
        )
    }
    entry<SettingsPromptRoute> {
        val viewModel: SettingsViewModel = koinViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SettingsPromptScreen(
            state = state,
            onAction = viewModel::onAction,
        )
    }
    entry<SettingsStatsRoute> {
        val viewModel: SettingsViewModel = koinViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        SettingsStatsScreen(
            state = state,
        )
    }
}

@Composable
fun SettingsRoot(
    onOpenSetup: () -> Unit,
    onOpenPrompt: () -> Unit,
    onOpenStats: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current
    val appVersion = rememberAppVersion()
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LCHeadline(name = "Settings")

            DefaultClickableItem(
                icon = null,
                description = "Setup",
                onClick = { onOpenSetup() },
            )
            DefaultClickableItem(
                icon = null,
                description = "Prompt",
                onClick = { onOpenPrompt() },
            )
            DefaultClickableItem(
                icon = null,
                description = "Stats",
                onClick = { onOpenStats() },
            )
            DefaultClickableItem(
                icon = null,
                description = "Check for Updates",
                onClick = { uriHandler.openUri("https://github.com/franz-sw/sts-tutor/releases") },
                hasDivider = false,
            )
        }
        Text(
            text = "Version $appVersion",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        )
    }
}

@Preview
@Composable
private fun SettingsRootPreview() {
    AppTheme {
        SettingsRoot(
            onOpenSetup = {},
            onOpenPrompt = {},
            onOpenStats = {},
        )
    }
}
