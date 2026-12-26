package de.franzsw.ststutor.settings.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.franzsw.ststutor.core.presentation.design_system.components.CustomElevatedCard
import de.franzsw.ststutor.core.presentation.design_system.components.DefaultLoadingScreen
import de.franzsw.ststutor.core.presentation.design_system.components.LCHeadline

@Composable
fun SettingsStatsScreen(
    state: SettingsUiState,
    modifier: Modifier = Modifier,
) {
    if (state.isLoading) {
        DefaultLoadingScreen(modifier = modifier)
        return
    }

    val projection = state.statsProjection

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LCHeadline(name = "Stats")

        LiveStatsCard(projection = projection)

        ChatStatsCard(projection = projection)

        TotalStatsCard(projection = projection)

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun LiveStatsCard(
    projection: SettingsStatsProjection,
    modifier: Modifier = Modifier,
) {
    CustomElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Live",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!projection.hasLiveUsage) {
                    EmptyStatsHint()
                } else {
                    if (projection.liveStsRows.isNotEmpty()) {
                        SectionLabel("STS")
                        projection.liveStsRows.forEach { row ->
                            StatsModelRowView(row = row)
                        }
                    }
                    if (projection.liveStsRows.isNotEmpty() && projection.liveSummarizationRows.isNotEmpty()) {
                        HorizontalDivider()
                    }
                    if (projection.liveSummarizationRows.isNotEmpty()) {
                        SectionLabel("Summarization")
                        projection.liveSummarizationRows.forEach { row ->
                            StatsModelRowView(row = row)
                        }
                    }
                }
            }
            projection.liveAccumulatedCosts?.let { accumulatedCosts ->
                AccumulatedCostRow(costs = accumulatedCosts)
            }
        }
    }
}

@Composable
private fun ChatStatsCard(
    projection: SettingsStatsProjection,
    modifier: Modifier = Modifier,
) {
    CustomElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Chat",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!projection.hasChatUsage) {
                    EmptyStatsHint()
                } else {
                    val sections = listOf(
                        "STT" to projection.chatSttRows,
                        "TTS" to projection.chatTtsRows,
                        "Agent" to projection.chatAgentRows,
                    ).filter { it.second.isNotEmpty() }

                    sections.forEachIndexed { index, (title, rows) ->
                        if (index > 0) {
                            HorizontalDivider()
                        }
                        SectionLabel(title)
                        rows.forEach { row ->
                            StatsModelRowView(row = row)
                        }
                    }
                }
            }
            projection.chatAccumulatedCosts?.let { accumulatedCosts ->
                AccumulatedCostRow(costs = accumulatedCosts)
            }
        }
    }
}

@Composable
private fun TotalStatsCard(
    projection: SettingsStatsProjection,
    modifier: Modifier = Modifier,
) {
    CustomElevatedCard(modifier = modifier.fillMaxWidth()) {
        Column {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Total",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!projection.hasTotalUsage) {
                    EmptyStatsHint()
                } else {
                    val rows = listOfNotNull(
                        projection.totalStsRow,
                        projection.totalTtsRow,
                        projection.totalSttRow,
                        projection.totalLlmRow,
                    )
                    rows.forEachIndexed { index, row ->
                        if (index > 0) {
                            HorizontalDivider()
                        }
                        StatsModelRowView(row = row)
                    }
                }
            }
            projection.totalAccumulatedCosts?.let { accumulatedCosts ->
                AccumulatedCostRow(costs = accumulatedCosts)
            }
        }
    }
}

@Composable
private fun AccumulatedCostRow(costs: AccumulatedCosts) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Text(
                    text = costs.today,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                Text(
                    text = costs.month,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Box(modifier = Modifier.weight(1f)) {
                Text(
                    text = costs.total,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
private fun EmptyStatsHint() {
    Text(
        text = "No usage recorded yet.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun StatsModelRowView(row: StatsModelRow) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = row.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            UsageMetricColumn(
                label = "Today",
                cell = row.today,
                modifier = Modifier.weight(1f),
            )
            UsageMetricColumn(
                label = "This month",
                cell = row.month,
                modifier = Modifier.weight(1f),
            )
            UsageMetricColumn(
                label = "Total",
                cell = row.total,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun UsageMetricColumn(
    label: String,
    cell: UsageCellProjection,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = cell.primaryUnits,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
        Text(
            text = cell.costUsd,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
        )
    }
}
