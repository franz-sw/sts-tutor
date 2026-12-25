package de.franzsw.ststutor.livetutor.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import de.franzsw.ststutor.core.presentation.design_system.components.CustomElevatedCard
import de.franzsw.ststutor.core.presentation.design_system.components.LCHeadline
import de.franzsw.ststutor.core.presentation.design_system.format.formatCompactCount
import de.franzsw.ststutor.core.presentation.design_system.format.formatUsageDuration
import de.franzsw.ststutor.core.presentation.design_system.format.formatUsdCost
import de.franzsw.ststutor.core.usage.domain.UsageMetrics
import de.franzsw.ststutor.core.presentation.navigation.LiveTutorRoute
import de.franzsw.ststutor.livetutor.domain.AudioPermissionState
import de.franzsw.ststutor.livetutor.domain.MinorIssueFeedback
import de.franzsw.ststutor.livetutor.domain.SessionSummary
import de.franzsw.ststutor.livetutor.domain.TutorConnectionState
import de.franzsw.ststutor.livetutor.domain.VocabularyActivityNotification
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant
import org.koin.compose.viewmodel.koinViewModel

fun EntryProviderScope<NavKey>.livetutorEntries(
    backStack: NavBackStack<NavKey>,
    onNavigateToSettings: () -> Unit = {},
) {
    entry<LiveTutorRoute> {
        LiveTutorRoot(onNavigateToSettings = onNavigateToSettings)
    }
}

@Composable
fun LiveTutorRoot(
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LiveTutorViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionRequester = rememberAudioPermissionRequester { permissionState ->
        viewModel.onAction(LiveTutorAction.AudioPermissionResult(permissionState))
    }

    DisposableEffect(viewModel) {
        onDispose {
            viewModel.onScreenDisposed()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppStopped()
    }

    LiveTutorScreen(
        state = state,
        onAction = { action ->
            when (action) {
                LiveTutorAction.StartSession,
                LiveTutorAction.RetrySession,
                -> {
                    if (permissionRequester.state == AudioPermissionState.Granted) {
                        viewModel.onAction(action)
                    } else {
                        permissionRequester.requestPermission()
                    }
                }
                else -> viewModel.onAction(action)
            }
        },
        onNavigateToSettings = onNavigateToSettings,
        modifier = modifier,
    )
}

@Composable
fun LiveTutorScreen(
    state: LiveTutorUiState,
    onAction: (LiveTutorAction) -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val minorIssuesListState = rememberLazyListState()
    val isActiveSession = state.connectionState == TutorConnectionState.CONNECTING ||
        state.connectionState == TutorConnectionState.CONNECTED
    val hasMinorFeedback = state.visibleMinorIssues.isNotEmpty()
    val showMinorFeedbackSection = isActiveSession || hasMinorFeedback
    val newestMinorIssueId = state.visibleMinorIssues.firstOrNull()?.id
    LaunchedEffect(newestMinorIssueId) {
        if (newestMinorIssueId != null) {
            minorIssuesListState.animateScrollToItem(0)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
        ) {
        Spacer(modifier = Modifier.height(16.dp))

        LiveTutorHeader(state = state)

        Spacer(modifier = Modifier.height(12.dp))

        if (!state.isConfigured) {
            SetupGuardrailCard(
                onNavigateToSettings = onNavigateToSettings,
            )
            Spacer(modifier = Modifier.height(12.dp))
        }

        state.permissionErrorMessage?.let { permissionMessage ->
            PermissionErrorBanner(
                message = permissionMessage,
                onDismiss = { onAction(LiveTutorAction.ClearPermissionError) },
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        AnimatedVisibility(
            visible = state.activeVocabularyBanner != null,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            state.activeVocabularyBanner?.let { banner ->
                VocabularyActivityBanner(
                    notification = banner,
                    onDismiss = { onAction(LiveTutorAction.DismissVocabularyBanner) },
                )
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        VoiceStatusSection(
            state = state,
            onAction = onAction,
        )

        Spacer(modifier = Modifier.height(16.dp))

        if (showMinorFeedbackSection) {
            MinorIssuesFeedHeader(issueCount = state.visibleMinorIssues.size)

            Spacer(modifier = Modifier.height(8.dp))
        }

        if (state.visibleMinorIssues.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (isActiveSession) {
                    Text(
                        text = "Minor grammar or vocabulary tips will appear here without interrupting your conversation.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 16.dp, start = 12.dp, end = 12.dp),
                    )
                } else {
                    PreviousSessionSelectorSection(
                        selectedSummary = state.selectedPreviousSummary,
                        onOpenSheet = { onAction(LiveTutorAction.OpenPreviousSessionSheet) },
                        onClear = { onAction(LiveTutorAction.ClearPreviousSummary) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                state = minorIssuesListState,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 56.dp),
            ) {
                items(
                    items = state.visibleMinorIssues,
                    key = { it.id },
                ) { issue ->
                    MinorIssueCard(
                        issue = issue,
                        onDismiss = { onAction(LiveTutorAction.DismissMinorIssue(issue.id)) },
                    )
                }
            }
        }
        }

        DailyUsageChip(
            modelName = state.modelName,
            dailyUsage = state.dailyUsage,
            liveSessionUsage = state.liveSessionUsage,
            isSessionActive = state.connectionState == TutorConnectionState.CONNECTED ||
                state.connectionState == TutorConnectionState.CONNECTING,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 12.dp),
        )
    }

    if (state.isPreviousSessionSheetVisible) {
        PreviousSessionPickerSheet(
            targetLanguage = state.targetLanguage,
            summaries = state.savedSummaries,
            onSelect = { summary -> onAction(LiveTutorAction.SelectPreviousSummary(summary)) },
            onDismiss = { onAction(LiveTutorAction.DismissPreviousSessionSheet) },
        )
    }
}

@Composable
private fun DailyUsageChip(
    modelName: String,
    dailyUsage: UsageMetrics,
    liveSessionUsage: UsageMetrics,
    isSessionActive: Boolean,
    modifier: Modifier = Modifier,
) {
    val todayParts = buildList {
        add(formatUsageDuration(dailyUsage.seconds))
        if (dailyUsage.totalTokens > 0L) {
            add("${formatCompactCount(dailyUsage.totalTokens)} tok")
        }
        if (dailyUsage.costUsd > 0.0) {
            add(formatUsdCost(dailyUsage.costUsd))
        }
    }.joinToString(" · ")

    val sessionParts = if (isSessionActive || liveSessionUsage.totalTokens > 0L || liveSessionUsage.costUsd > 0.0) {
        buildList {
            if (liveSessionUsage.seconds > 0L) {
                add(formatUsageDuration(liveSessionUsage.seconds))
            }
            if (liveSessionUsage.totalTokens > 0L) {
                add("${formatCompactCount(liveSessionUsage.totalTokens)} tok")
            }
            if (liveSessionUsage.costUsd > 0.0) {
                add(formatUsdCost(liveSessionUsage.costUsd))
            }
        }.joinToString(" · ").takeIf { it.isNotEmpty() }
    } else {
        null
    }

    val label = buildString {
        if (sessionParts != null) {
            append("Session: ")
            append(sessionParts)
            append("  |  ")
        }
        if (modelName.isNotBlank()) {
            append("Today ($modelName): ")
        } else {
            append("Today: ")
        }
        append(todayParts)
    }
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun LiveTutorHeader(state: LiveTutorUiState) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LCHeadline(
            name = "Live Tutor",
            modifier = Modifier.weight(1f),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.targetLanguage.isNotBlank()) {
                MetadataBadge(
                    text = state.targetLanguage.uppercase(),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
            if (state.cefrLevelCode.isNotBlank()) {
                MetadataBadge(
                    text = state.cefrLevelCode.uppercase(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            ConnectionStatusBadge(
                connectionState = state.connectionState,
                hasError = state.voiceVisualState == VoiceVisualState.Error,
            )
        }
    }
}

@Composable
private fun MetadataBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
) {
    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ConnectionStatusBadge(
    connectionState: TutorConnectionState,
    hasError: Boolean,
) {
    val (label, dotColor) = when {
        hasError -> "Error" to MaterialTheme.colorScheme.error
        connectionState == TutorConnectionState.CONNECTED -> "Connected" to Color(0xFF2E7D32)
        connectionState == TutorConnectionState.CONNECTING -> "Connecting" to MaterialTheme.colorScheme.tertiary
        else -> "Disconnected" to MaterialTheme.colorScheme.outline
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SetupGuardrailCard(
    onNavigateToSettings: () -> Unit,
) {
    CustomElevatedCard {
        Text(
            text = "Finish setup to start speaking",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Configure your target language, CEFR level, and voice provider API key in Settings before starting a live tutoring session.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Button(onClick = onNavigateToSettings) {
            Text("Open Settings")
        }
    }
}

@Composable
private fun PermissionErrorBanner(
    message: String,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    }
}

@Composable
private fun VocabularyActivityBanner(
    notification: VocabularyActivityNotification,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = notification.message,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }
    }
}

@Composable
private fun VoiceStatusSection(
    state: LiveTutorUiState,
    onAction: (LiveTutorAction) -> Unit,
) {
    val isActiveSession = state.connectionState == TutorConnectionState.CONNECTING ||
        state.connectionState == TutorConnectionState.CONNECTED

    val targetColor = when (state.voiceVisualState) {
        VoiceVisualState.Idle -> MaterialTheme.colorScheme.surfaceVariant
        VoiceVisualState.Connecting -> MaterialTheme.colorScheme.secondaryContainer
        VoiceVisualState.Listening -> MaterialTheme.colorScheme.primaryContainer
        VoiceVisualState.UserSpeaking -> MaterialTheme.colorScheme.primary
        VoiceVisualState.TutorSpeaking -> MaterialTheme.colorScheme.tertiary
        VoiceVisualState.Error -> MaterialTheme.colorScheme.errorContainer
    }
    val indicatorColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 300),
    )

    val shouldPulse = state.voiceVisualState == VoiceVisualState.Listening ||
        state.voiceVisualState == VoiceVisualState.UserSpeaking ||
        state.voiceVisualState == VoiceVisualState.TutorSpeaking

    val infiniteTransition = rememberInfiniteTransition()
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = if (shouldPulse) 1.08f else 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse,
        ),
    )

    val (title, subtitle) = when (state.voiceVisualState) {
        VoiceVisualState.Idle -> "Idle" to "Tap Start Session to practice speaking."
        VoiceVisualState.Connecting -> "Connecting" to "Opening real-time voice session..."
        VoiceVisualState.Listening -> "Listening" to if (state.isMuted) {
            "Microphone is muted."
        } else {
            "Speak naturally in ${state.targetLanguage.ifBlank { "your target language" }.uppercase()}."
        }
        VoiceVisualState.UserSpeaking -> "User Speaking" to "Tutor is listening to you..."
        VoiceVisualState.TutorSpeaking -> "Tutor Speaking" to "Tap Stop Speaking to interrupt."
        VoiceVisualState.Error -> "Error" to (state.errorMessage ?: "Voice session failed.")
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .graphicsLayer {
                        val scale = if (shouldPulse) pulseScale else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(CircleShape)
                    .background(indicatorColor),
                contentAlignment = Alignment.Center,
            ) {
                if (state.voiceVisualState == VoiceVisualState.Connecting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(32.dp),
                        strokeWidth = 3.dp,
                    )
                } else {
                    val labelColor = when (state.voiceVisualState) {
                        VoiceVisualState.UserSpeaking -> MaterialTheme.colorScheme.onPrimary
                        VoiceVisualState.TutorSpeaking -> MaterialTheme.colorScheme.onTertiary
                        VoiceVisualState.Error -> MaterialTheme.colorScheme.onErrorContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = when (state.voiceVisualState) {
                            VoiceVisualState.Idle -> "READY"
                            VoiceVisualState.Listening -> if (state.isMuted) "MUTED" else "MIC ON"
                            VoiceVisualState.UserSpeaking -> "YOU"
                            VoiceVisualState.TutorSpeaking -> "TUTOR"
                            VoiceVisualState.Error -> "!"
                            VoiceVisualState.Connecting -> "..."
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = labelColor,
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.voiceVisualState == VoiceVisualState.Error) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                textAlign = TextAlign.Center,
            )

            if (isActiveSession) {
                Spacer(modifier = Modifier.height(8.dp))
                SessionElapsedCounter(
                    sessionStartedAtEpochMs = state.sessionStartedAtEpochMs,
                    connectionState = state.connectionState,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!isActiveSession) {
                    val isError = state.voiceVisualState == VoiceVisualState.Error
                    Button(
                        onClick = {
                            onAction(
                                if (isError) LiveTutorAction.RetrySession else LiveTutorAction.StartSession,
                            )
                        },
                        enabled = state.isConfigured,
                    ) {
                        Text(if (isError) "Retry" else "Start Session")
                    }
                } else {
                    OutlinedButton(
                        onClick = { onAction(LiveTutorAction.EndSession) },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Text("End Session")
                    }

                    FilledTonalButton(
                        onClick = { onAction(LiveTutorAction.ToggleMute) },
                    ) {
                        Text(if (state.isMuted) "Unmute" else "Mute")
                    }

                    if (state.isAssistantSpeaking) {
                        Button(
                            onClick = { onAction(LiveTutorAction.InterruptAssistant) },
                        ) {
                            Text("Stop Speaking")
                        }
                    }
                }
            }

            if (!isActiveSession) {
                if (state.showSummarizeSession) {
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = { onAction(LiveTutorAction.SummarizeSession) },
                        enabled = !state.isSummarizing,
                    ) {
                        if (state.isSummarizing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Summarizing...")
                        } else {
                            Text("Summarize Session")
                        }
                    }
                }
                state.lastSummaryUsage?.let { summaryUsage ->
                    if (!state.showSummarizeSession) {
                        Spacer(modifier = Modifier.height(8.dp))
                        val usageSummary = buildList {
                            if (summaryUsage.totalTokens > 0L) {
                                add("${formatCompactCount(summaryUsage.totalTokens)} tokens")
                            }
                            if (summaryUsage.costUsd > 0.0) {
                                add(formatUsdCost(summaryUsage.costUsd))
                            }
                        }.joinToString(" · ")
                        Text(
                            text = if (usageSummary.isNotEmpty()) {
                                "Summary saved · $usageSummary"
                            } else {
                                "Summary saved"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                state.summarizationError?.let { sumError ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = sumError,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SessionToggleRow(
                        title = "Include vocabulary",
                        subtitle = "Reinforce tracked words and save new ones.",
                        checked = state.includeVocabularyInSession,
                        onCheckedChange = { enabled ->
                            onAction(LiveTutorAction.SetIncludeVocabularyInSession(enabled))
                        },
                    )
                    HorizontalDivider()
                    SessionToggleRow(
                        title = "Use additional prompt",
                        subtitle = "Apply your custom system prompt instructions.",
                        checked = state.useAdditionalSystemPrompt,
                        onCheckedChange = { enabled ->
                            onAction(LiveTutorAction.SetUseAdditionalSystemPrompt(enabled))
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SessionElapsedCounter(
    sessionStartedAtEpochMs: Long?,
    connectionState: TutorConnectionState,
    modifier: Modifier = Modifier,
) {
    var nowEpochMs by remember { mutableStateOf(Clock.System.now().toEpochMilliseconds()) }
    LaunchedEffect(sessionStartedAtEpochMs, connectionState) {
        while (true) {
            nowEpochMs = Clock.System.now().toEpochMilliseconds()
            delay(1_000L)
        }
    }
    val elapsedSeconds = if (sessionStartedAtEpochMs == null) {
        0L
    } else {
        ((nowEpochMs - sessionStartedAtEpochMs) / 1_000L).coerceAtLeast(0L)
    }
    Text(
        text = formatUsageDuration(elapsedSeconds),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

@Composable
private fun SessionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}

@Composable
private fun MinorIssuesFeedHeader(issueCount: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Minor Feedback",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        if (issueCount > 0) {
            Text(
                text = "$issueCount",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun MinorIssueCard(
    issue: MinorIssueFeedback,
    onDismiss: () -> Unit,
) {
    CustomElevatedCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (issue.category.isNotBlank()) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = issue.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            } else {
                Spacer(modifier = Modifier.width(1.dp))
            }
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        }

        Text(
            text = issue.userUtterance,
            style = MaterialTheme.typography.bodyMedium.copy(
                textDecoration = TextDecoration.LineThrough,
            ),
            color = MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = issue.correctedUtterance,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = issue.explanationInUserLanguage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PreviousSessionSelectorSection(
    selectedSummary: SessionSummary?,
    onOpenSheet: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (selectedSummary == null) {
            OutlinedButton(onClick = onOpenSheet) {
                Text("Select previous session")
            }
        } else {
            CustomElevatedCard(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = selectedSummary.topic,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = selectedSummary.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onOpenSheet) {
                        Text("Change")
                    }
                    TextButton(onClick = onClear) {
                        Text("Clear")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PreviousSessionPickerSheet(
    targetLanguage: String,
    summaries: List<SessionSummary>,
    onSelect: (SessionSummary) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text(
                text = "Previous Sessions (${targetLanguage.ifBlank { "—" }.uppercase()})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(8.dp))
            if (summaries.isEmpty()) {
                Text(
                    text = "No saved session summaries for ${targetLanguage.ifBlank { "this language" }.uppercase()} yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(
                        items = summaries,
                        key = { it.id },
                    ) { summary ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelect(summary) }
                                .padding(vertical = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = summary.topic,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = formatSummaryTimestamp(summary.createdAtEpochMs),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = summary.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

private fun formatSummaryTimestamp(epochMs: Long): String {
    val dt = Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(TimeZoneContext.System.currentTimeZone())
    val month = dt.month.number.toString().padStart(2, '0')
    val day = dt.day.toString().padStart(2, '0')
    val hour = dt.hour.toString().padStart(2, '0')
    val minute = dt.minute.toString().padStart(2, '0')
    return "${dt.year}-$month-$day $hour:$minute"
}
