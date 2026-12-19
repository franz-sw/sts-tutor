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

        SettingsFeedbackSection(state = state, onAction = onAction)

        AdditionalSystemPromptCard(state = state, onAction = onAction)

        PromptHistoryCard(
            history = state.promptHistory,
            onSelect = { onAction(SettingsAction.SelectPromptHistoryEntry(it)) },
            onDelete = { onAction(SettingsAction.DeletePromptHistoryEntry(it)) },
        )

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun AdditionalSystemPromptCard(
    state: SettingsUiState,
    onAction: (SettingsAction) -> Unit,
) {
    val isSaving = state.isSavingAdditionalSystemPrompt
    CustomElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OutlinedTextField(
                value = state.additionalSystemPromptDraft,
                onValueChange = { onAction(SettingsAction.UpdateAdditionalSystemPromptDraft(it)) },
                label = { Text("Additional System Prompt") },
                supportingText = { Text("Optional instructions for new live sessions.") },
                minLines = 3,
                maxLines = 8,
                enabled = !isSaving,
                modifier = Modifier.fillMaxWidth(),
            )
            AppActionButton(
                text = "Save",
                isLoading = isSaving,
                onClick = { onAction(SettingsAction.SaveAdditionalSystemPrompt) },
                modifier = Modifier.fillMaxWidth(),
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    enabled = !isSaving,
                    onClick = { onAction(SettingsAction.ResetAdditionalSystemPrompt) },
                ) {
                    Text("Reset to default")
                }
                TextButton(
                    enabled = !isSaving,
                    onClick = { onAction(SettingsAction.ClearAdditionalSystemPrompt) },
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
                    text = "Tap a saved prompt to apply it to new live sessions.",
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
