package de.franzsw.ststutor.settings.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.franzsw.ststutor.core.presentation.design_system.components.AppActionButton
import de.franzsw.ststutor.core.presentation.design_system.components.CustomElevatedCard
import de.franzsw.ststutor.core.presentation.design_system.components.DefaultClickableItem
import de.franzsw.ststutor.core.presentation.design_system.components.DefaultLoadingScreen
import de.franzsw.ststutor.core.presentation.design_system.components.LCHeadline
import de.franzsw.ststutor.settings.domain.PromptHistoryEntry

@Composable
fun SettingsPromptScreen(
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
        LCHeadline(name = "Prompt")

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = state.selectedPromptTab == PromptEditorTab.LIVE,
                onClick = { onAction(SettingsAction.SelectPromptEditorTab(PromptEditorTab.LIVE)) },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                label = { Text("Live Tutor") },
            )
            SegmentedButton(
                selected = state.selectedPromptTab == PromptEditorTab.CHAT,
                onClick = { onAction(SettingsAction.SelectPromptEditorTab(PromptEditorTab.CHAT)) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                label = { Text("Chat") },
            )
        }

        SettingsFeedbackSection(state = state, onAction = onAction)

        if (state.selectedPromptTab == PromptEditorTab.LIVE) {
            AdditionalSystemPromptCard(
                label = "Additional System Prompt (Live Tutor)",
                supportingText = "Optional instructions for new live sessions.",
                draft = state.additionalSystemPromptDraft,
                isSaving = state.isSavingAdditionalSystemPrompt,
                onUpdateDraft = { onAction(SettingsAction.UpdateAdditionalSystemPromptDraft(it)) },
                onSave = { onAction(SettingsAction.SaveAdditionalSystemPrompt) },
                onReset = { onAction(SettingsAction.ResetAdditionalSystemPrompt) },
                onClear = { onAction(SettingsAction.ClearAdditionalSystemPrompt) },
            )

            PromptHistoryCard(
                history = state.promptHistory,
                subtitle = "Tap a saved prompt to apply it to new live sessions.",
                onSelect = { onAction(SettingsAction.SelectPromptHistoryEntry(it)) },
                onDelete = { onAction(SettingsAction.DeletePromptHistoryEntry(it)) },
            )

            AdditionalSystemPromptCard(
                label = "Summarization Prompt (Live Tutor)",
                supportingText = "Instructions for post-session summaries. The target language and JSON format are added automatically.",
                draft = state.summarizationSystemPromptDraft,
                isSaving = state.isSavingSummarizationSystemPrompt,
                onUpdateDraft = { onAction(SettingsAction.UpdateSummarizationSystemPromptDraft(it)) },
                onSave = { onAction(SettingsAction.SaveSummarizationSystemPrompt) },
                onReset = { onAction(SettingsAction.ResetSummarizationSystemPrompt) },
                onClear = { onAction(SettingsAction.ClearSummarizationSystemPrompt) },
            )
        } else {
            AdditionalSystemPromptCard(
                label = "Additional System Prompt (Chat)",
                supportingText = "Optional instructions for Chat voice-message turns.",
                draft = state.chatAdditionalSystemPromptDraft,
                isSaving = state.isSavingChatAdditionalSystemPrompt,
                onUpdateDraft = { onAction(SettingsAction.UpdateChatAdditionalSystemPromptDraft(it)) },
                onSave = { onAction(SettingsAction.SaveChatAdditionalSystemPrompt) },
                onReset = { onAction(SettingsAction.ResetChatAdditionalSystemPrompt) },
                onClear = { onAction(SettingsAction.ClearChatAdditionalSystemPrompt) },
            )

            PromptHistoryCard(
                history = state.chatPromptHistory,
                subtitle = "Tap a saved prompt to apply it to Chat turns.",
                onSelect = { onAction(SettingsAction.SelectChatPromptHistoryEntry(it)) },
                onDelete = { onAction(SettingsAction.DeleteChatPromptHistoryEntry(it)) },
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AdditionalSystemPromptCard(
    label: String,
    supportingText: String,
    draft: String,
    isSaving: Boolean,
    onUpdateDraft: (String) -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
    onClear: () -> Unit,
) {
    CustomElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = onUpdateDraft,
                label = { Text(label) },
                supportingText = { Text(supportingText) },
                minLines = 3,
                maxLines = 8,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            AppActionButton(
                text = "Save",
                isLoading = isSaving,
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    enabled = !isSaving,
                    onClick = onReset,
                ) {
                    Text("Reset to default")
                }
                TextButton(
                    enabled = !isSaving,
                    onClick = onClear,
                ) {
                    Text("Clear")
                }
            }
        }
    }
}

@Composable
private fun PromptHistoryCard(
    history: List<PromptHistoryEntry>,
    subtitle: String,
    onSelect: (String) -> Unit,
    onDelete: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    CustomElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "History",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (history.isEmpty()) {
                Text(
                    text = "No saved custom prompts yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    history.forEachIndexed { index, entry ->
                        key(entry.id) {
                            DefaultClickableItem(
                                icon = null,
                                description = entry.text,
                                maxLines = 2,
                                hasDivider = index < history.lastIndex,
                                onClick = { onSelect(entry.id) },
                                trailingContent = {
                                    IconButton(
                                        onClick = { onDelete(entry.id) },
                                        modifier = Modifier.semantics {
                                            contentDescription = "Delete prompt"
                                        },
                                    ) {
                                        Text(
                                            text = "✕",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
