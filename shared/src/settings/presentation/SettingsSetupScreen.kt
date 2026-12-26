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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.franzsw.ststutor.core.domain.ReasoningEffort
import de.franzsw.ststutor.settings.domain.ModelRole
import de.franzsw.ststutor.settings.domain.ProviderModelOption
import kotlinx.coroutines.flow.collectLatest
import de.franzsw.ststutor.core.presentation.design_system.components.AppActionButton
import de.franzsw.ststutor.core.presentation.design_system.components.AppOutlinedActionButton
import de.franzsw.ststutor.core.presentation.design_system.components.CustomElevatedCard
import de.franzsw.ststutor.core.presentation.design_system.components.DefaultLoadingScreen
import de.franzsw.ststutor.core.presentation.design_system.components.ErrorCard
import de.franzsw.ststutor.core.presentation.design_system.components.HintCard
import de.franzsw.ststutor.core.presentation.design_system.components.LCHeadline
import de.franzsw.ststutor.settings.domain.AppSettings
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
    ClearOpenRouterApiKeyDialog(state = state, onAction = onAction)
    ClearChatAgentApiKeyDialog(state = state, onAction = onAction)
    ProviderPickerDialog(state = state, onAction = onAction)
    ModelPickerDialog(state = state, onAction = onAction)
    SummarizationModelPickerDialog(state = state, onAction = onAction)
    ChatSttModelPickerDialog(state = state, onAction = onAction)
    ChatTtsModelPickerDialog(state = state, onAction = onAction)
    ChatAgentProviderPickerDialog(state = state, onAction = onAction)
    ChatAgentModelPickerDialog(state = state, onAction = onAction)
    StsReasoningEffortPickerDialog(state = state, onAction = onAction)
    SummarizationReasoningEffortPickerDialog(state = state, onAction = onAction)
    ChatAgentReasoningEffortPickerDialog(state = state, onAction = onAction)
    ChatContextMessageLimitPickerDialog(state = state, onAction = onAction)
    AddCustomModelDialog(state = state, onAction = onAction)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsSetupContent(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    SessionReadinessBanner(state = state)

    ChatReadinessBanner(state = state)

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
                label = "STS Model",
                selectedValue = selectedModelLabel,
                onClick = { onAction(SettingsAction.OpenModelPicker) },
            )
            ReasoningEffortPickerRow(
                label = "STS Reasoning Effort",
                effort = state.stsReasoningEffort,
                supportedEfforts = state.stsSupportedReasoningEfforts,
                onClick = { onAction(SettingsAction.OpenStsReasoningEffortPicker) },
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
            ReasoningEffortPickerRow(
                label = "Summarization Reasoning Effort",
                effort = state.summarizationReasoningEffort,
                supportedEfforts = state.summarizationSupportedReasoningEfforts,
                onClick = { onAction(SettingsAction.OpenSummarizationReasoningEffortPicker) },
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

    ChatSetupSection(state = state, onAction = onAction)
}

@Composable
private fun ChatSetupSection(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    CustomElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Chat Tutor",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Independent voice-message pipeline: OpenRouter STT & TTS + Chat Agent LLM.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            val selectedSttModelLabel = state.availableChatSttModels
                .firstOrNull { it.id == state.chatSttModelName }
                ?.displayName
                ?: state.chatSttModelName
            PickerSelectorRow(
                label = "Speech-to-Text (${state.chatSttProviderId})",
                selectedValue = selectedSttModelLabel,
                onClick = { onAction(SettingsAction.OpenChatSttModelPicker) },
            )

            val selectedTtsModelLabel = state.availableChatTtsModels
                .firstOrNull { it.id == state.chatTtsModelName }
                ?.displayName
                ?: state.chatTtsModelName
            PickerSelectorRow(
                label = "Text-to-Speech (${state.chatTtsProviderId})",
                selectedValue = selectedTtsModelLabel,
                onClick = { onAction(SettingsAction.OpenChatTtsModelPicker) },
            )

            OutlinedTextField(
                value = state.chatTtsVoiceIdDraft,
                onValueChange = { onAction(SettingsAction.UpdateChatTtsVoiceIdDraft(it)) },
                label = { Text("TTS Voice ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            AppOutlinedActionButton(
                text = "Save Voice ID",
                onClick = { onAction(SettingsAction.SaveChatTtsVoiceId) },
                modifier = Modifier.fillMaxWidth(),
            )

            HorizontalDivider()

            val selectedAgentProviderLabel = state.availableChatAgentProviders
                .firstOrNull { it.id == state.chatAgentProviderId }
                ?.displayName
                ?: state.chatAgentProviderId
            PickerSelectorRow(
                label = "Chat Agent Provider",
                selectedValue = selectedAgentProviderLabel,
                onClick = { onAction(SettingsAction.OpenChatAgentProviderPicker) },
            )

            val selectedAgentModelLabel = state.availableChatAgentModels
                .firstOrNull { it.id == state.chatAgentModelName }
                ?.displayName
                ?: state.chatAgentModelName
            PickerSelectorRow(
                label = "Chat Agent Model",
                selectedValue = selectedAgentModelLabel,
                onClick = { onAction(SettingsAction.OpenChatAgentModelPicker) },
            )
            ReasoningEffortPickerRow(
                label = "Chat Agent Reasoning Effort",
                effort = state.chatAgentReasoningEffort,
                supportedEfforts = state.chatAgentSupportedReasoningEfforts,
                onClick = { onAction(SettingsAction.OpenChatAgentReasoningEffortPicker) },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Auto-play tutor replies",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = "Automatically play incoming voice messages in Chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = state.chatAutoPlayReplies,
                    onCheckedChange = { onAction(SettingsAction.ToggleChatAutoPlayReplies(it)) },
                )
            }

            PickerSelectorRow(
                label = "Previous messages sent as context",
                selectedValue = state.chatContextMessageLimit?.toString() ?: "Unlimited",
                onClick = { onAction(SettingsAction.OpenChatContextMessageLimitPicker) },
            )
        }
    }

    ApiKeyCard(
        title = "OpenRouter API Key (Chat STT & TTS)",
        subtitle = "Stored encrypted with Android Keystore for provider 'openrouter'.",
        hasKey = state.hasOpenRouterApiKey,
        draft = state.openRouterApiKeyDraft,
        isVisible = state.isOpenRouterApiKeyVisible,
        isSaving = state.isSaving,
        onUpdateDraft = { onAction(SettingsAction.UpdateOpenRouterApiKeyDraft(it)) },
        onToggleVisibility = { onAction(SettingsAction.ToggleOpenRouterApiKeyVisibility) },
        onSave = { onAction(SettingsAction.SaveOpenRouterApiKey) },
        onRequestClear = { onAction(SettingsAction.RequestClearOpenRouterApiKey) },
    )

    ApiKeyCard(
        title = "Chat Agent API Key (${state.chatAgentProviderId})",
        subtitle = "Shared with '${state.chatAgentProviderId}' in secure storage.",
        hasKey = state.hasChatAgentApiKey,
        draft = state.chatAgentApiKeyDraft,
        isVisible = state.isChatAgentApiKeyVisible,
        isSaving = state.isSaving,
        onUpdateDraft = { onAction(SettingsAction.UpdateChatAgentApiKeyDraft(it)) },
        onToggleVisibility = { onAction(SettingsAction.ToggleChatAgentApiKeyVisibility) },
        onSave = { onAction(SettingsAction.SaveChatAgentApiKey) },
        onRequestClear = { onAction(SettingsAction.RequestClearChatAgentApiKey) },
    )
}

@Composable
private fun ApiKeyCard(
    title: String,
    subtitle: String,
    hasKey: Boolean,
    draft: String,
    isVisible: Boolean,
    isSaving: Boolean,
    onUpdateDraft: (String) -> Unit,
    onToggleVisibility: () -> Unit,
    onSave: () -> Unit,
    onRequestClear: () -> Unit,
) {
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
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (hasKey) "Configured" else "Not configured",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (hasKey) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val keyFieldState = rememberTextFieldState(draft)
            LaunchedEffect(keyFieldState) {
                snapshotFlow { keyFieldState.text.toString() }
                    .collectLatest { value ->
                        onUpdateDraft(value)
                    }
            }
            LaunchedEffect(draft) {
                if (keyFieldState.text.toString() != draft) {
                    keyFieldState.setTextAndPlaceCursorAtEnd(draft)
                }
            }
            OutlinedSecureTextField(
                state = keyFieldState,
                label = { Text("Enter API Key") },
                textObfuscationMode = if (isVisible) {
                    TextObfuscationMode.Visible
                } else {
                    TextObfuscationMode.Hidden
                },
                trailingIcon = {
                    TextButton(onClick = onToggleVisibility) {
                        Text(if (isVisible) "Hide" else "Show")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            AppActionButton(
                text = "Save API Key",
                isLoading = isSaving,
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
            )
            if (hasKey) {
                AppOutlinedActionButton(
                    text = "Clear API Key",
                    isLoading = isSaving,
                    onClick = onRequestClear,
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
    enabled: Boolean = true,
) {
    OutlinedCard(
        onClick = onClick,
        enabled = enabled,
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
                    color = if (enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.Medium,
                )
            }
            if (enabled) {
                Text(
                    text = "Change",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun ReasoningEffortPickerRow(
    label: String,
    effort: ReasoningEffort,
    supportedEfforts: Set<ReasoningEffort>,
    onClick: () -> Unit,
) {
    val enabled = supportedEfforts.isNotEmpty()
    PickerSelectorRow(
        label = label,
        selectedValue = if (enabled) effort.label else "Unsupported",
        onClick = onClick,
        enabled = enabled,
    )
}

@Composable
private fun ReasoningEffortPickerDialog(
    title: String,
    supportedEfforts: Set<ReasoningEffort>,
    selectedEffort: ReasoningEffort,
    onSelect: (ReasoningEffort) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = listOf(ReasoningEffort.AUTO) +
        ReasoningEffort.entries.filter { it != ReasoningEffort.AUTO && it in supportedEfforts }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                options.forEach { option ->
                    val selected = selectedEffort == option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(option) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onSelect(option) },
                        )
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
internal fun StsReasoningEffortPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showStsReasoningEffortPicker) return
    ReasoningEffortPickerDialog(
        title = "Select STS Reasoning Effort",
        supportedEfforts = state.stsSupportedReasoningEfforts,
        selectedEffort = state.stsReasoningEffort,
        onSelect = { onAction(SettingsAction.SelectStsReasoningEffort(it)) },
        onDismiss = { onAction(SettingsAction.DismissStsReasoningEffortPicker) },
    )
}

@Composable
internal fun SummarizationReasoningEffortPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showSummarizationReasoningEffortPicker) return
    ReasoningEffortPickerDialog(
        title = "Select Summarization Reasoning Effort",
        supportedEfforts = state.summarizationSupportedReasoningEfforts,
        selectedEffort = state.summarizationReasoningEffort,
        onSelect = { onAction(SettingsAction.SelectSummarizationReasoningEffort(it)) },
        onDismiss = { onAction(SettingsAction.DismissSummarizationReasoningEffortPicker) },
    )
}

@Composable
internal fun ChatAgentReasoningEffortPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showChatAgentReasoningEffortPicker) return
    ReasoningEffortPickerDialog(
        title = "Select Chat Agent Reasoning Effort",
        supportedEfforts = state.chatAgentSupportedReasoningEfforts,
        selectedEffort = state.chatAgentReasoningEffort,
        onSelect = { onAction(SettingsAction.SelectChatAgentReasoningEffort(it)) },
        onDismiss = { onAction(SettingsAction.DismissChatAgentReasoningEffortPicker) },
    )
}

@Composable
internal fun ChatContextMessageLimitPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showChatContextMessageLimitPicker) return
    AlertDialog(
        onDismissRequest = { onAction(SettingsAction.DismissChatContextMessageLimitPicker) },
        title = { Text("Previous messages sent as context") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                AppSettings.CHAT_CONTEXT_MESSAGE_LIMIT_OPTIONS.forEach { option ->
                    val selected = state.chatContextMessageLimit == option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onAction(SettingsAction.SelectChatContextMessageLimit(option))
                            }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = {
                                onAction(SettingsAction.SelectChatContextMessageLimit(option))
                            },
                        )
                        Text(
                            text = option?.toString() ?: "Unlimited",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(SettingsAction.DismissChatContextMessageLimitPicker) }) {
                Text("Close")
            }
        },
    )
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
    SearchableModelPickerDialog(
        title = "Select Model",
        role = ModelRole.VOICE,
        providerId = state.providerId,
        defaultModels = state.availableModels,
        selectedId = state.modelName,
        state = state,
        onSelect = { onAction(SettingsAction.SelectModel(it)) },
        onDismiss = { onAction(SettingsAction.DismissModelPicker) },
        onAction = onAction,
    )
}

@Composable
internal fun SummarizationModelPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showSummarizationModelPicker) return
    SearchableModelPickerDialog(
        title = "Select Summarization Model",
        role = ModelRole.SUMMARIZATION,
        providerId = state.providerId,
        defaultModels = state.availableSummarizationModels,
        selectedId = state.summarizationModelName,
        state = state,
        onSelect = { onAction(SettingsAction.SelectSummarizationModel(it)) },
        onDismiss = { onAction(SettingsAction.DismissSummarizationModelPicker) },
        onAction = onAction,
    )
}

@Composable
private fun ChatReadinessBanner(
    state: SettingsUiState,
    modifier: Modifier = Modifier,
) {
    if (state.isReadyForChat) {
        HintCard(
            hintTitle = "Ready for Chat",
            modifier = modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Chat STT (${state.chatSttModelName}), Agent (${state.chatAgentModelName}), and TTS (${state.chatTtsModelName}) are configured.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    } else {
        HintCard(
            hintTitle = "Chat Setup Required",
            accentColor = MaterialTheme.colorScheme.tertiary,
            modifier = modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Configure OpenRouter API key, Chat Agent API key, and TTS Voice ID to enable Chat tutoring.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
internal fun ClearOpenRouterApiKeyDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (state.showClearOpenRouterApiKeyDialog) {
        AlertDialog(
            onDismissRequest = { onAction(SettingsAction.DismissClearOpenRouterApiKeyDialog) },
            title = { Text("Clear OpenRouter API Key?") },
            text = {
                Text("This removes the stored OpenRouter API key from secure storage.")
            },
            confirmButton = {
                TextButton(onClick = { onAction(SettingsAction.ConfirmClearOpenRouterApiKey) }) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(SettingsAction.DismissClearOpenRouterApiKeyDialog) }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
internal fun ClearChatAgentApiKeyDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (state.showClearChatAgentApiKeyDialog) {
        AlertDialog(
            onDismissRequest = { onAction(SettingsAction.DismissClearChatAgentApiKeyDialog) },
            title = { Text("Clear Chat Agent API Key?") },
            text = {
                Text("This removes the stored API key for '${state.chatAgentProviderId}' from secure storage.")
            },
            confirmButton = {
                TextButton(onClick = { onAction(SettingsAction.ConfirmClearChatAgentApiKey) }) {
                    Text("Clear")
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(SettingsAction.DismissClearChatAgentApiKeyDialog) }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
internal fun ChatSttModelPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showChatSttModelPicker) return
    SearchableModelPickerDialog(
        title = "Select Chat STT Model",
        role = ModelRole.CHAT_STT,
        providerId = state.chatSttProviderId,
        defaultModels = state.availableChatSttModels,
        selectedId = state.chatSttModelName,
        state = state,
        onSelect = { onAction(SettingsAction.SelectChatSttModel(it)) },
        onDismiss = { onAction(SettingsAction.DismissChatSttModelPicker) },
        onAction = onAction,
    )
}

@Composable
internal fun ChatTtsModelPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showChatTtsModelPicker) return
    SearchableModelPickerDialog(
        title = "Select Chat TTS Model",
        role = ModelRole.CHAT_TTS,
        providerId = state.chatTtsProviderId,
        defaultModels = state.availableChatTtsModels,
        selectedId = state.chatTtsModelName,
        state = state,
        onSelect = { onAction(SettingsAction.SelectChatTtsModel(it)) },
        onDismiss = { onAction(SettingsAction.DismissChatTtsModelPicker) },
        onAction = onAction,
    )
}

@Composable
internal fun ChatAgentProviderPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showChatAgentProviderPicker) return
    AlertDialog(
        onDismissRequest = { onAction(SettingsAction.DismissChatAgentProviderPicker) },
        title = { Text("Select Chat Agent Provider") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                state.availableChatAgentProviders.forEach { option ->
                    val selected = state.chatAgentProviderId == option.id
                    val hasKey = state.providerKeyStatus[option.id] == true
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAction(SettingsAction.SelectChatAgentProvider(option.id)) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(
                            selected = selected,
                            onClick = { onAction(SettingsAction.SelectChatAgentProvider(option.id)) },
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
            TextButton(onClick = { onAction(SettingsAction.DismissChatAgentProviderPicker) }) {
                Text("Close")
            }
        },
    )
}

@Composable
internal fun ChatAgentModelPickerDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    if (!state.showChatAgentModelPicker) return
    SearchableModelPickerDialog(
        title = "Select Chat Agent Model",
        role = ModelRole.CHAT_AGENT,
        providerId = state.chatAgentProviderId,
        defaultModels = state.availableChatAgentModels,
        selectedId = state.chatAgentModelName,
        state = state,
        onSelect = { onAction(SettingsAction.SelectChatAgentModel(it)) },
        onDismiss = { onAction(SettingsAction.DismissChatAgentModelPicker) },
        onAction = onAction,
    )
}

@Composable
private fun SearchableModelPickerDialog(
    title: String,
    role: ModelRole,
    providerId: String,
    defaultModels: List<ProviderModelOption>,
    selectedId: String,
    state: SettingsUiState,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    onAction: (SettingsAction) -> Unit,
) {
    val displayedModels = if (state.modelSearchQuery.isBlank() && state.modelSearchResults.isEmpty()) {
        defaultModels
    } else {
        state.modelSearchResults
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.modelSearchQuery,
                    onValueChange = { onAction(SettingsAction.UpdateModelSearchQuery(role, it)) },
                    label = { Text("Search models") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.isSearchingModels) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (displayedModels.isEmpty() && !state.isSearchingModels) {
                        Text(
                            text = "No matching models found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    } else {
                        displayedModels.forEach { option ->
                            val selected = selectedId == option.id
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(option.id) }
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSelect(option.id) },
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
                                    Text(
                                        text = option.pricing?.formatSummary() ?: "Unpriced",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (option.pricing?.hasAnyRate == true) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                                if (option.isCustom) {
                                    TextButton(
                                        onClick = {
                                            onAction(
                                                SettingsAction.DeleteCustomModel(
                                                    providerId = providerId,
                                                    role = role,
                                                    modelId = option.id,
                                                ),
                                            )
                                        },
                                    ) {
                                        Text("Delete")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(SettingsAction.OpenAddCustomModelDialog(role)) }) {
                Text("Add custom model")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

@Composable
internal fun AddCustomModelDialog(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    val role = state.customModelDialogRole ?: return
    AlertDialog(
        onDismissRequest = { onAction(SettingsAction.DismissAddCustomModelDialog) },
        title = { Text("Add Custom Model") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = state.customModelIdDraft,
                    onValueChange = { onAction(SettingsAction.UpdateCustomModelIdDraft(it)) },
                    label = { Text("Model ID (required)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.customModelNameDraft,
                    onValueChange = { onAction(SettingsAction.UpdateCustomModelNameDraft(it)) },
                    label = { Text("Display name (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (role == ModelRole.VOICE || role == ModelRole.SUMMARIZATION || role == ModelRole.CHAT_AGENT) {
                    OutlinedTextField(
                        value = state.customModelInputRateDraft,
                        onValueChange = { onAction(SettingsAction.UpdateCustomModelInputRateDraft(it)) },
                        label = { Text("Input USD / 1M tokens (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = state.customModelOutputRateDraft,
                        onValueChange = { onAction(SettingsAction.UpdateCustomModelOutputRateDraft(it)) },
                        label = { Text("Output USD / 1M tokens (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (role == ModelRole.VOICE || role == ModelRole.CHAT_STT) {
                    OutlinedTextField(
                        value = state.customModelPerMinuteRateDraft,
                        onValueChange = { onAction(SettingsAction.UpdateCustomModelPerMinuteRateDraft(it)) },
                        label = { Text("Per-minute USD (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (role == ModelRole.CHAT_TTS) {
                    OutlinedTextField(
                        value = state.customModelPer1KCharsRateDraft,
                        onValueChange = { onAction(SettingsAction.UpdateCustomModelPer1KCharsRateDraft(it)) },
                        label = { Text("Per 1K chars USD (optional)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = { onAction(SettingsAction.DismissAddCustomModelDialog) }) {
                Text("Cancel")
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(SettingsAction.SaveCustomModel) }) {
                Text("Save")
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
