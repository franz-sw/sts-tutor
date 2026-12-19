package de.franzsw.ststutor.vocabulary.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import de.franzsw.ststutor.core.presentation.design_system.components.CustomElevatedCard
import de.franzsw.ststutor.core.presentation.design_system.components.DefaultLoadingScreen
import de.franzsw.ststutor.core.presentation.design_system.components.HintCard
import de.franzsw.ststutor.core.presentation.design_system.components.LCHeadline
import de.franzsw.ststutor.core.presentation.navigation.VocabularyRoute
import de.franzsw.ststutor.vocabulary.domain.VocabularyItem
import de.franzsw.ststutor.vocabulary.domain.VocabularyReinforcementEngine
import de.franzsw.ststutor.vocabulary.domain.VocabularyStatus
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Instant

fun EntryProviderScope<NavKey>.vocabularyEntries(backStack: NavBackStack<NavKey>) {
    entry<VocabularyRoute> {
        VocabularyRoot()
    }
}

@Composable
fun VocabularyRoot(
    modifier: Modifier = Modifier,
    viewModel: VocabularyViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    VocabularyScreen(
        state = state,
        onAction = viewModel::onAction,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VocabularyScreen(
    state: VocabularyUiState,
    onAction: (VocabularyAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.isLoading) {
        DefaultLoadingScreen(modifier = modifier)
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LCHeadline(
                name = "Vocabulary",
                modifier = Modifier.weight(1f),
            )
            if (state.targetLanguage.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = state.targetLanguage.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            VocabularyFilter.entries.forEach { filter ->
                val count = when (filter) {
                    VocabularyFilter.ALL -> state.allItems.size
                    VocabularyFilter.ACTIVE_TARGETING -> state.activeCount
                    VocabularyFilter.MAINTENANCE -> state.maintenanceCount
                }
                FilterChip(
                    selected = state.selectedFilter == filter,
                    onClick = { onAction(VocabularyAction.SelectFilter(filter)) },
                    label = { Text("${filter.label} ($count)") },
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.filteredItems.isEmpty()) {
            HintCard(
                hintTitle = "No Tracked Words",
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Unknown words encountered during live tutoring sessions will appear here for 3-hit active targeting and spaced maintenance.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    items = state.filteredItems,
                    key = { it.id },
                ) { item ->
                    VocabularyItemCard(
                        item = item,
                        onReset = { onAction(VocabularyAction.ResetItem(item.id)) },
                        onRequestDelete = { onAction(VocabularyAction.RequestDeleteItem(item)) },
                    )
                }
            }
        }
    }

    state.itemPendingDelete?.let { pending ->
        AlertDialog(
            onDismissRequest = { onAction(VocabularyAction.DismissDeleteDialog) },
            title = { Text("Delete Word?") },
            text = {
                Text("Permanently remove \"${pending.term}\" and its practice history?")
            },
            confirmButton = {
                TextButton(
                    onClick = { onAction(VocabularyAction.ConfirmDeleteItem) },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { onAction(VocabularyAction.DismissDeleteDialog) },
                ) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun VocabularyItemCard(
    item: VocabularyItem,
    onReset: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isActive = item.status == VocabularyStatus.ACTIVE_TARGETING
    val badgeContainerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val badgeContentColor = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    val progressLabel = if (isActive) {
        "${item.practiceCount.coerceAtMost(VocabularyReinforcementEngine.ACTIVE_TARGETING_TARGET_COUNT)}/" +
            "${VocabularyReinforcementEngine.ACTIVE_TARGETING_TARGET_COUNT}"
    } else {
        "${item.practiceCount} practiced"
    }

    CustomElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = item.term,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = badgeContainerColor,
                ) {
                    Text(
                        text = if (isActive) "Active Targeting · $progressLabel" else "Maintenance · $progressLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = badgeContentColor,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }

            if (item.explanation.isNotBlank()) {
                Text(
                    text = item.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Last practiced: ${item.lastPracticedAt?.let(::formatTimestamp) ?: "Never"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Next due: ${formatTimestamp(item.nextDueAt)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onReset) {
                    Text("Reset")
                }
                TextButton(onClick = onRequestDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

private fun formatTimestamp(instant: Instant): String {
    val local = instant.toLocalDateTime(TimeZoneContext.System.currentTimeZone())
    val month = local.month.number.toString().padStart(2, '0')
    val day = local.day.toString().padStart(2, '0')
    val hour = local.hour.toString().padStart(2, '0')
    val minute = local.minute.toString().padStart(2, '0')
    return "${local.year}-$month-$day $hour:$minute"
}
