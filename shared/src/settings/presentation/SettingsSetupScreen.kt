package de.franzsw.ststutor.settings.presentation

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import de.franzsw.ststutor.core.presentation.design_system.components.AppActionButton
import de.franzsw.ststutor.core.presentation.design_system.components.AppOutlinedActionButton
import de.franzsw.ststutor.core.presentation.design_system.components.CustomElevatedCard
import de.franzsw.ststutor.core.presentation.design_system.components.DefaultLoadingScreen
import de.franzsw.ststutor.core.presentation.design_system.components.ErrorCard
import de.franzsw.ststutor.core.presentation.design_system.components.HintCard
import de.franzsw.ststutor.core.presentation.design_system.components.LCHeadline
import de.franzsw.ststutor.settings.domain.CefrLevel
import de.franzsw.ststutor.settings.domain.LanguageOption
import de.franzsw.ststutor.settings.domain.LanguagePresets

@Composable
fun SettingsSetupScreen(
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
        LCHeadline(name = "Setup")

        SettingsSetupContent(
            state = state,
            onAction = onAction,
        )

        Spacer(modifier = Modifier.height(16.dp))
    }

    ClearApiKeyDialog(state = state, onAction = onAction)
    ProviderPickerDialog(state = state, onAction = onAction)
    ModelPickerDialog(state = state, onAction = onAction)
    SummarizationModelPickerDialog(state = state, onAction = onAction)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsSetupContent(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    SessionReadinessBanner(state = state)

    SettingsFeedbackSection(state = state, onAction = onAction)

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
            Text(
                text = "Select a provider and a model supported by it. Switching providers resets the model to that provider's default if the current model is unsupported.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val selectedProviderLabel = state.availableProviders
                .firstOrNull { it.id == state.providerId }
                ?.displayName
                ?: state.providerId
            PickerSelectorRow(
                label = "Provider",
                selectedValue = selectedProviderLabel,
                onClick = { onAction(SettingsAction.OpenProviderPicker) },
            )

            val selectedModelLabel = state.availableModels
                .firstOrNull { it.id == state.modelName }
                ?.displayName
                ?: state.modelName
            PickerSelectorRow(
                label = "Model",
                selectedValue = selectedModelLabel,
                onClick = { onAction(SettingsAction.OpenModelPicker) },
            )

            val selectedSummarizationModelLabel = state.availableSummarizationModels
                .firstOrNull { it.id == state.summarizationModelName }
                ?.displayName
                ?: state.summarizationModelName
            PickerSelectorRow(
                label = "Summarization Model",
                selectedValue = selectedSummarizationModelLabel,
                onClick = { onAction(SettingsAction.OpenSummarizationModelPicker) },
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
            val apiKeyFieldState = rememberTextFieldState(state.apiKeyDraft)
            LaunchedEffect(apiKeyFieldState) {
                snapshotFlow { apiKeyFieldState.text.toString() }
                    .collectLatest { value ->
                        onAction(SettingsAction.UpdateApiKeyDraft(value))
                    }
            }
            LaunchedEffect(state.apiKeyDraft) {
                if (apiKeyFieldState.text.toString() != state.apiKeyDraft) {
                    apiKeyFieldState.setTextAndPlaceCursorAtEnd(state.apiKeyDraft)
                }
            }
            OutlinedSecureTextField(
                state = apiKeyFieldState,
                label = { Text("Enter API Key") },
                textObfuscationMode = if (state.isApiKeyVisible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.Hidden
                },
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
}

@Composable
internal fun SettingsFeedbackSection(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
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
}

@Composable
internal fun ClearApiKeyDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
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
private fun PickerSelectorRow(
    label: String,
    selectedValue: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = selectedValue,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
            }
            Text(
                text = "Change",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
internal fun ProviderPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showProviderPicker) return
    AlertDialog(
        onDismissRequest = { onAction(SettingsAction.DismissProviderPicker) },
        title = { Text("Select Provider") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.availableProviders.forEach { option ->
                    val selected = state.providerId == option.id
                    val hasKey = state.providerKeyStatus[option.id] == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAction(SettingsAction.SelectProvider(option.id)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onAction(SettingsAction.SelectProvider(option.id)) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                        Text(
                            text = if (hasKey) "Key configured" else "No key",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (hasKey) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(SettingsAction.DismissProviderPicker) }) {
                Text("Close")
            }
        },
    )
}

@Composable
internal fun ModelPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showModelPicker) return
    AlertDialog(
        onDismissRequest = { onAction(SettingsAction.DismissModelPicker) },
        title = { Text("Select Model") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.availableModels.forEach { option ->
                    val selected = state.modelName == option.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAction(SettingsAction.SelectModel(option.id)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onAction(SettingsAction.SelectModel(option.id)) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            Text(
                                text = option.id,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(SettingsAction.DismissModelPicker) }) {
                Text("Close")
            }
        },
    )
}

@Composable
internal fun SummarizationModelPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showSummarizationModelPicker) return
    AlertDialog(
        onDismissRequest = { onAction(SettingsAction.DismissSummarizationModelPicker) },
        title = { Text("Select Summarization Model") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.availableSummarizationModels.forEach { option ->
                    val selected = state.summarizationModelName == option.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAction(SettingsAction.SelectSummarizationModel(option.id)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onAction(SettingsAction.SelectSummarizationModel(option.id)) },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = option.displayName,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            Text(
                                text = option.id,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(SettingsAction.DismissSummarizationModelPicker) }) {
                Text("Close")
            }
        },
    )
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
