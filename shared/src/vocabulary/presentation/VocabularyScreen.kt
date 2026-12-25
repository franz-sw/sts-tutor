package de.franzsw.ststutor.vocabulary.presentation

import androidx.compose.foundation.clickable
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import de.franzsw.ststutor.vocabulary.domain.ChatHistorySession
import de.franzsw.ststutor.vocabulary.domain.LiveHistorySummary
import de.franzsw.ststutor.vocabulary.domain.VocabularyItem
import de.franzsw.ststutor.vocabulary.domain.VocabularyReinforcementEngine
import de.franzsw.ststutor.vocabulary.domain.VocabularyStatus
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Instant

fun EntryProviderScope<NavKey>.vocabularyEntries(
    @Suppress("UNUSED_PARAMETER") backStack: NavBackStack<NavKey>,
    onOpenChatSession: (String) -> Unit = {},
) {
    entry<VocabularyRoute> {
        VocabularyRoot(onOpenChatSession = onOpenChatSession)
    }
}

@Composable
fun VocabularyRoot(
    onOpenChatSession: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: VocabularyViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    VocabularyScreen(
        state = state,
        onAction = viewModel::onAction,
        onOpenChatSession = onOpenChatSession,
        modifier = modifier,
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VocabularyScreen(
    state: VocabularyUiState,
    onAction: (VocabularyAction) -> Unit,
    onOpenChatSession: (String) -> Unit = {},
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
                name = "Data",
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

        Spacer(modifier = Modifier.height(12.dp))

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            DataTabSection.entries.forEachIndexed { index, section ->
                SegmentedButton(
                    selected = state.selectedSection == section,
                    onClick = { onAction(VocabularyAction.SelectSection(section)) },
                    shape = SegmentedButtonDefaults.itemShape(
                        index = index,
                        count = DataTabSection.entries.size,
                    ),
                    label = { Text(section.label) },
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        when (state.selectedSection) {
            DataTabSection.VOCABULARY -> VocabularySectionContent(
                state = state,
                onAction = onAction,
            )

            DataTabSection.CHAT -> ChatHistorySectionContent(
                sessions = state.chatSessions,
                onOpenSession = onOpenChatSession,
                onRequestDeleteSession = { onAction(VocabularyAction.RequestDeleteChatSession(it)) },
                onRequestDeleteAll = { onAction(VocabularyAction.RequestDeleteAllChatSessions) },
            )

            DataTabSection.LIVE -> LiveHistorySectionContent(
                summaries = state.liveSummaries,
                expandedIds = state.expandedLiveSummaryIds,
                onToggleExpanded = { onAction(VocabularyAction.ToggleLiveSummaryExpanded(it)) },
                onRequestDeleteSummary = { onAction(VocabularyAction.RequestDeleteLiveSummary(it)) },
                onRequestDeleteAll = { onAction(VocabularyAction.RequestDeleteAllLiveSummaries) },
            )
        }
    }

    state.pendingDeleteConfirmation?.let { pending ->
        val (title, message) = when (pending) {
            is DataDeleteConfirmation.VocabularyWord -> {
                "Delete Word?" to "Permanently remove \"${pending.item.term}\" and its practice history?"
            }

            is DataDeleteConfirmation.ChatSession -> {
                val label = pending.session.title.ifBlank { "Untitled Chat" }
                "Delete Chat Session?" to "Permanently delete \"$label\" and its audio files?"
            }

            DataDeleteConfirmation.AllChatSessions -> {
                val lang = state.targetLanguage.uppercase().ifBlank { "this language" }
                "Delete All Chat Sessions?" to
                    "Permanently delete all ${state.chatSessions.size} saved chat sessions and their audio files for $lang?"
            }

            is DataDeleteConfirmation.LiveSummary -> {
                val topic = pending.summary.topic.ifBlank { "Live Session" }
                "Delete Live Summary?" to "Permanently delete the summary for \"$topic\"?"
            }

            DataDeleteConfirmation.AllLiveSummaries -> {
                val lang = state.targetLanguage.uppercase().ifBlank { "this language" }
                "Delete All Live Summaries?" to
                    "Permanently delete all ${state.liveSummaries.size} saved live session summaries for $lang?"
            }
        }

        AlertDialog(
            onDismissRequest = { onAction(VocabularyAction.DismissDeleteDialog) },
            title = { Text(title) },
            text = { Text(message) },
            confirmButton = {
                TextButton(
                    onClick = { onAction(VocabularyAction.ConfirmDelete) },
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VocabularySectionContent(
    state: VocabularyUiState,
    onAction: (VocabularyAction) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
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
}

@Composable
private fun ChatHistorySectionContent(
    sessions: List<ChatHistorySession>,
    onOpenSession: (String) -> Unit,
    onRequestDeleteSession: (ChatHistorySession) -> Unit,
    onRequestDeleteAll: () -> Unit,
) {
    if (sessions.isEmpty()) {
        HintCard(
            hintTitle = "No Saved Chats",
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Saved chat sessions for this target language will appear here. Tap any saved session to reopen it in the Chat tab.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${sessions.size} saved ${if (sessions.size == 1) "session" else "sessions"}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onRequestDeleteAll) {
                Text("Delete All", color = MaterialTheme.colorScheme.error)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = sessions,
                key = { it.id },
            ) { session ->
                ChatHistoryCard(
                    session = session,
                    onClick = { onOpenSession(session.id) },
                    onRequestDelete = { onRequestDeleteSession(session) },
                )
            }
        }
    }
}

@Composable
private fun ChatHistoryCard(
    session: ChatHistorySession,
    onClick: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CustomElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = session.title.ifBlank { "Untitled Chat" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Updated ${formatTimestamp(Instant.fromEpochMilliseconds(session.updatedAtEpochMs))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onRequestDelete) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun LiveHistorySectionContent(
    summaries: List<LiveHistorySummary>,
    expandedIds: Set<String>,
    onToggleExpanded: (String) -> Unit,
    onRequestDeleteSummary: (LiveHistorySummary) -> Unit,
    onRequestDeleteAll: () -> Unit,
) {
    if (summaries.isEmpty()) {
        HintCard(
            hintTitle = "No Live Summaries",
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "Summarized live tutoring sessions for this target language will appear here for review.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${summaries.size} saved ${if (summaries.size == 1) "summary" else "summaries"}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onRequestDeleteAll) {
                Text("Delete All", color = MaterialTheme.colorScheme.error)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(
                items = summaries,
                key = { it.id },
            ) { summary ->
                LiveHistoryCard(
                    summary = summary,
                    isExpanded = summary.id in expandedIds,
                    onClick = { onToggleExpanded(summary.id) },
                    onRequestDelete = { onRequestDeleteSummary(summary) },
                )
            }
        }
    }
}

@Composable
private fun LiveHistoryCard(
    summary: LiveHistorySummary,
    isExpanded: Boolean,
    onClick: () -> Unit,
    onRequestDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    CustomElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = summary.topic.ifBlank { "Live Session" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = formatTimestamp(Instant.fromEpochMilliseconds(summary.createdAtEpochMs)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onRequestDelete) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            }

            if (isExpanded) {
                Text(
                    text = summary.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                Text(
                    text = "Tap to view summary",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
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
