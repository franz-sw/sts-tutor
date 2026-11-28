package de.franzsw.ststutor.settings.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import de.franzsw.ststutor.core.presentation.design_system.components.AppActionButton
import de.franzsw.ststutor.core.presentation.design_system.components.AppOutlinedActionButton
import de.franzsw.ststutor.core.presentation.design_system.components.CustomElevatedCard
import de.franzsw.ststutor.core.presentation.design_system.components.DefaultLoadingScreen
import de.franzsw.ststutor.core.presentation.design_system.components.ErrorCard
import de.franzsw.ststutor.core.presentation.design_system.components.HintCard
import de.franzsw.ststutor.core.presentation.design_system.components.LCHeadline
import de.franzsw.ststutor.core.presentation.navigation.SettingsRoute
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.LanguageOption
import de.franzsw.ststutor.settings.domain.LanguagePresets
import org.koin.compose.viewmodel.koinViewModel

fun EntryProviderScope<NavKey>.settingsEntries(backStack: NavBackStack<NavKey>) {
    entry<SettingsRoute> {
        SettingsRoot()
    }
}

@Composable
fun SettingsRoot(
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.isLoading) {
        DefaultLoadingScreen(modifier = modifier)
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LCHeadline(name = "Settings")

        SessionReadinessBanner(state = state)

        state.validationError?.let { error ->
            ErrorCard(
                title = "Validation Error",
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        state.statusMessage?.let { message ->
            HintCard(
                hintTitle = "Updated",
                hasDismissButton = true,
                onDismiss = { onAction(SettingsAction.DismissFeedback) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        LanguageSelectorCard(
            title = "Target Language",
            subtitle = "Language you want to practice in live sessions.",
            selectedCode = state.targetLanguage,
            draftValue = state.targetLanguageDraft,
            isCustomSelected = state.isCustomTargetLanguageSelected,
            onSelectPreset = { onAction(SettingsAction.SelectTargetLanguagePreset(it)) },
            onSelectCustom = { onAction(SettingsAction.SelectCustomTargetLanguage) },
            onUpdateDraft = { onAction(SettingsAction.UpdateTargetLanguageDraft(it)) },
            onSaveCustom = { onAction(SettingsAction.SaveCustomTargetLanguage) },
        )

        LanguageSelectorCard(
            title = "Native Language",
            subtitle = "Used for error cards and fallback explanations.",
            selectedCode = state.userLanguage,
            draftValue = state.userLanguageDraft,
            isCustomSelected = state.isCustomUserLanguageSelected,
            onSelectPreset = { onAction(SettingsAction.SelectUserLanguagePreset(it)) },
            onSelectCustom = { onAction(SettingsAction.SelectCustomUserLanguage) },
            onUpdateDraft = { onAction(SettingsAction.UpdateUserLanguageDraft(it)) },
            onSaveCustom = { onAction(SettingsAction.SaveCustomUserLanguage) },
        )

        CustomElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "CEFR Level",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Calibrates tutor vocabulary and speaking complexity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CefrLevel.entries.forEach { level ->
                        FilterChip(
                            selected = state.cefrLevel == level,
                            onClick = { onAction(SettingsAction.SelectCefrLevel(level)) },
                            label = { Text("${level.code} · ${level.label}") },
                        )
                    }
                }
            }
        }

        CustomElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Speech-to-Speech Provider",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedTextField(
                    value = state.providerIdDraft,
                    onValueChange = { onAction(SettingsAction.UpdateProviderIdDraft(it)) },
                    label = { Text("Provider ID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                AppOutlinedActionButton(
                    text = "Save Provider",
                    onClick = { onAction(SettingsAction.SaveProviderId) },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(4.dp))

                OutlinedTextField(
                    value = state.modelNameDraft,
                    onValueChange = { onAction(SettingsAction.UpdateModelNameDraft(it)) },
                    label = { Text("Model Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                AppOutlinedActionButton(
                    text = "Save Model",
                    onClick = { onAction(SettingsAction.SaveModelName) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        CustomElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "API Key (BYOK)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (state.hasApiKey) "Configured" else "Not configured",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (state.hasApiKey) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.error
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = "Stored encrypted with Android Keystore for provider '${state.providerId}'.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = state.apiKeyDraft,
                    onValueChange = { onAction(SettingsAction.UpdateApiKeyDraft(it)) },
                    label = { Text("Enter API Key") },
                    singleLine = true,
                    visualTransformation = if (state.isApiKeyVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    trailingIcon = {
                        TextButton(
                            onClick = { onAction(SettingsAction.ToggleApiKeyVisibility) },
                        ) {
                            Text(if (state.isApiKeyVisible) "Hide" else "Show")
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                AppActionButton(
                    text = "Save API Key",
                    isLoading = state.isSaving,
                    onClick = { onAction(SettingsAction.SaveApiKey) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.hasApiKey) {
                    AppOutlinedActionButton(
                        text = "Clear API Key",
                        isLoading = state.isSaving,
                        onClick = { onAction(SettingsAction.RequestClearApiKey) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (state.showClearApiKeyDialog) {
        AlertDialog(
            onDismissRequest = { onAction(SettingsAction.DismissClearApiKeyDialog) },
            title = { Text("Clear API Key?") },
            text = {
                Text(
                    "This removes the stored API key for '${state.providerId}' from secure storage.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { onAction(SettingsAction.ConfirmClearApiKey) },
                ) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onAction(SettingsAction.DismissClearApiKeyDialog) },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun SessionReadinessBanner(
    state: SettingsUiState,
    modifier: Modifier = Modifier,
) {
    if (state.isReadyForSession) {
        HintCard(
            hintTitle = "Ready for Live Session",
            modifier = modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Practicing ${state.targetLanguage} (${state.cefrLevel.code}) with ${state.providerId} / ${state.modelName}.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    } else {
        HintCard(
            hintTitle = "Setup Required",
            accentColor = MaterialTheme.colorScheme.tertiary,
            modifier = modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Configure languages, provider, model, and an API key to enable live tutoring sessions.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LanguageSelectorCard(
    title: String,
    subtitle: String,
    selectedCode: String,
    draftValue: String,
    isCustomSelected: Boolean,
    onSelectPreset: (LanguageOption) -> Unit,
    onSelectCustom: () -> Unit,
    onUpdateDraft: (String) -> Unit,
    onSaveCustom: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CustomElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LanguagePresets.all.forEach { option ->
                    val isSelected = !isCustomSelected &&
                        selectedCode.equals(option.code, ignoreCase = true)
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectPreset(option) },
                        label = { Text("${option.displayName} (${option.code})") },
                    )
                }
                FilterChip(
                    selected = isCustomSelected,
                    onClick = onSelectCustom,
                    label = { Text("Custom") },
                )
            }
            if (isCustomSelected) {
                OutlinedTextField(
                    value = draftValue,
                    onValueChange = onUpdateDraft,
                    label = { Text("Language name or ISO code (e.g. ja, pt-BR)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                AppOutlinedActionButton(
                    text = "Apply Custom Language",
                    onClick = onSaveCustom,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
