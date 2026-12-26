package de.franzsw.ststutor.chat.presentation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import de.franzsw.ststutor.chat.domain.ChatInputType
import de.franzsw.ststutor.chat.domain.ChatMessage
import de.franzsw.ststutor.chat.domain.ChatMessageRole
import de.franzsw.ststutor.chat.domain.ChatPlaybackState
import de.franzsw.ststutor.chat.domain.ChatSession
import de.franzsw.ststutor.chat.domain.ChatTurnStage
import de.franzsw.ststutor.chat.domain.ChatTurnUsage
import de.franzsw.ststutor.core.presentation.design_system.format.formatCompactCount
import de.franzsw.ststutor.core.presentation.design_system.format.formatUsdCost
import de.franzsw.ststutor.core.presentation.design_system.components.AppActionButton
import de.franzsw.ststutor.core.presentation.design_system.components.CustomElevatedCard
import de.franzsw.ststutor.core.presentation.design_system.components.ErrorCard
import de.franzsw.ststutor.core.presentation.design_system.components.HintCard
import de.franzsw.ststutor.core.presentation.design_system.components.LCHeadline
import de.franzsw.ststutor.core.presentation.navigation.ChatRoute
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.toLocalDateTime
import org.koin.compose.viewmodel.koinViewModel
import kotlin.time.Instant

fun EntryProviderScope<NavKey>.chatEntries(
    @Suppress("UNUSED_PARAMETER") backStack: NavBackStack<NavKey>,
    onNavigateToSettings: () -> Unit,
    pendingChatSessionId: String? = null,
    onConsumePendingChatSession: () -> Unit = {},
) {
    entry<ChatRoute> {
        ChatRoot(
            onNavigateToSettings = onNavigateToSettings,
            pendingChatSessionId = pendingChatSessionId,
            onConsumePendingChatSession = onConsumePendingChatSession,
        )
    }
}

@Composable
fun ChatRoot(
    onNavigateToSettings: () -> Unit,
    pendingChatSessionId: String? = null,
    onConsumePendingChatSession: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: ChatViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(pendingChatSessionId) {
        if (pendingChatSessionId != null) {
            viewModel.onAction(ChatAction.OpenSavedSession(pendingChatSessionId))
            onConsumePendingChatSession()
        }
    }
    ChatScreen(
        state = state,
        onAction = viewModel::onAction,
        onNavigateToSettings = onNavigateToSettings,
        modifier = modifier,
    )
}

@Composable
fun ChatScreen(
    state: ChatUiState,
    onAction: (ChatAction) -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val permissionRequester = rememberChatAudioPermissionRequester { result ->
        if (result == ChatAudioPermissionState.Granted) {
            onAction(ChatAction.StartRecording)
        }
    }

    val activeSession = state.activeSession
    // System back closes the open session (back to the lobby) instead of exiting the app.
    val navigationEventState = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    NavigationBackHandler(
        state = navigationEventState,
        isBackEnabled = activeSession != null,
        onBackCompleted = { onAction(ChatAction.ExitActiveSession) },
    )
    if (activeSession == null) {
        ChatLobbyContent(
            state = state,
            onAction = onAction,
            onNavigateToSettings = onNavigateToSettings,
            modifier = modifier,
        )
    } else {
        ChatConversationContent(
            session = activeSession,
            state = state,
            permissionState = permissionRequester.state,
            onRequestPermission = { permissionRequester.requestPermission() },
            onAction = onAction,
            onNavigateToSettings = onNavigateToSettings,
            modifier = modifier,
        )
    }

    if (state.pendingDeleteSessionId != null) {
        AlertDialog(
            onDismissRequest = { onAction(ChatAction.DismissDeleteSession) },
            title = { Text("Delete Chat Session?") },
            text = { Text("This permanently removes the saved messages and audio clips for this session.") },
            confirmButton = {
                TextButton(onClick = { onAction(ChatAction.ConfirmDeleteSession) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onAction(ChatAction.DismissDeleteSession) }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ChatLobbyContent(
    state: ChatUiState,
    onAction: (ChatAction) -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LCHeadline(name = "Chat Tutor")

        if (!state.isReadyForChat) {
            ChatSetupRequiredBanner(onNavigateToSettings = onNavigateToSettings)
        }

        CustomElevatedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LobbyToggleRow(
                    title = "Include vocabulary",
                    subtitle = "Reinforce tracked words and save new ones.",
                    checked = state.includeVocabulary,
                    onCheckedChange = { onAction(ChatAction.ToggleIncludeVocabulary(it)) },
                )
                HorizontalDivider()
                LobbyToggleRow(
                    title = "Save session permanently",
                    subtitle = "Keep messages and audio clips after leaving.",
                    checked = state.saveSessionPermanently,
                    onCheckedChange = { onAction(ChatAction.ToggleSaveSessionPermanently(it)) },
                )
            }
        }

        Text(
            text = "Previous Sessions",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
        ) {
            if (state.savedSessions.isEmpty()) {
                item {
                    Text(
                        text = "No saved chat sessions yet. Enable 'Save session permanently' to keep conversations.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                items(state.savedSessions, key = { it.id }) { session ->
                    SavedSessionCard(
                        session = session,
                        onOpen = { onAction(ChatAction.OpenSavedSession(session.id)) },
                        onDelete = { onAction(ChatAction.RequestDeleteSession(session.id)) },
                    )
                }
            }
        }

        AppActionButton(
            text = "New Session",
            isLoading = false,
            enabled = state.isReadyForChat,
            onClick = { onAction(ChatAction.StartNewSession) },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun LobbyToggleRow(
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
private fun SavedSessionCard(
    session: ChatSession,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    CustomElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onOpen,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = session.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${session.targetLanguage.uppercase()} · ${formatDateTime(session.updatedAtEpochMs)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onDelete) {
                Text(
                    text = "✕",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ChatSetupRequiredBanner(
    onNavigateToSettings: () -> Unit,
) {
    HintCard(
        hintTitle = "Chat Setup Required",
        accentColor = MaterialTheme.colorScheme.tertiary,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Configure OpenRouter and Chat Agent API keys in Settings -> Setup to start chatting.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = onNavigateToSettings) {
                Text("Open Settings")
            }
        }
    }
}

@Composable
private fun ChatConversationContent(
    session: ChatSession,
    state: ChatUiState,
    permissionState: ChatAudioPermissionState,
    onRequestPermission: () -> Unit,
    onAction: (ChatAction) -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(state.isKeyboardInputVisible) {
                    if (state.isKeyboardInputVisible) {
                        detectTapGestures {
                            focusManager.clearFocus()
                        }
                    }
                },
        ) {
            Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = { onAction(ChatAction.ExitActiveSession) }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = session.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${state.targetLanguage.uppercase()} · ${state.cefrLevelCode}" +
                                if (state.isActiveSessionPermanent) " · Saved" else " · Ephemeral",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ChatHeaderUsageChip(
                        sessionTokens = state.sessionUsage.totalTokens,
                        sessionCostUsd = state.sessionUsage.costUsd,
                        dailyCostUsd = state.dailyUsage.costUsd,
                    )
                }
            }

            if (!state.isReadyForChat) {
                Box(modifier = Modifier.padding(12.dp)) {
                    ChatSetupRequiredBanner(onNavigateToSettings = onNavigateToSettings)
                }
            }

            if (state.turnStage != ChatTurnStage.IDLE) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = when (state.turnStage) {
                            ChatTurnStage.TRANSCRIBING -> "Transcribing..."
                            ChatTurnStage.THINKING -> "Thinking..."
                            ChatTurnStage.SYNTHESIZING -> "Generating audio..."
                            ChatTurnStage.IDLE -> ""
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            if (state.turnStage == ChatTurnStage.IDLE && state.canResendLastTurn && !state.turnErrorMessage.isNullOrBlank()) {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    ErrorCard(
                        title = "Something went wrong",
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = state.turnErrorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            OutlinedButton(
                                onClick = { onAction(ChatAction.ResendLastTurn) },
                                enabled = state.isReadyForChat,
                            ) {
                                Text("Resend")
                            }
                        }
                    }
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.messages.isEmpty()) {
                    item {
                        Text(
                            text = "Tap Talk to send a voice message, or tap Keyboard to type.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                } else {
                    items(state.messages, key = { it.id }) { message ->
                        ChatMessageBubbleRow(
                            message = message,
                            playbackState = state.playbackState,
                            isTranscriptExpanded = message.id in state.expandedTranscriptIds,
                            onTogglePlayPause = {
                                val path = message.audioPath ?: return@ChatMessageBubbleRow
                                onAction(ChatAction.TogglePlayPause(message.id, path))
                            },
                            onLongPressAudio = {
                                onAction(ChatAction.ToggleTranscriptExpanded(message.id))
                            },
                        )
                    }
                }
            }
        }

        ChatInputBottomBar(
            state = state,
            permissionState = permissionState,
            onRequestPermission = onRequestPermission,
            onAction = onAction,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatMessageBubbleRow(
    message: ChatMessage,
    playbackState: ChatPlaybackState,
    isTranscriptExpanded: Boolean,
    onTogglePlayPause: () -> Unit,
    onLongPressAudio: () -> Unit,
) {
    val isUser = message.role == ChatMessageRole.USER
    val isPlayingThis = playbackState.playingMessageId == message.id && playbackState.isPlaying
    val bubbleColor = if (isUser) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = if (isUser) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = bubbleColor,
            contentColor = contentColor,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp,
            ),
            tonalElevation = 1.dp,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .then(
                    if (message.inputType == ChatInputType.AUDIO) {
                        Modifier.combinedClickable(
                            onClick = {},
                            onLongClick = onLongPressAudio,
                        )
                    } else {
                        Modifier
                    },
                ),
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (message.inputType == ChatInputType.AUDIO) {
                    AudioBubbleHeader(
                        isPlaying = isPlayingThis,
                        durationMs = if (playbackState.playingMessageId == message.id && playbackState.durationMs > 0L) {
                            playbackState.durationMs
                        } else {
                            message.audioDurationMs ?: 0L
                        },
                        timestampMs = message.createdAtEpochMs,
                        tint = contentColor,
                        onTogglePlayPause = onTogglePlayPause,
                    )

                    AnimatedVisibility(visible = isTranscriptExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            HorizontalDivider(color = contentColor.copy(alpha = 0.2f))
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                } else {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = formatTime(message.createdAtEpochMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.75f),
                    )
                }

                if (!isUser) {
                    HorizontalDivider(color = contentColor.copy(alpha = 0.25f))
                    AgentCorrectionsSection(
                        corrections = message.corrections,
                        contentColor = contentColor,
                    )
                    message.turnUsage?.let { turnUsage ->
                        ChatTurnUsageCaption(
                            usage = turnUsage,
                            contentColor = contentColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatHeaderUsageChip(
    sessionTokens: Long,
    sessionCostUsd: Double,
    dailyCostUsd: Double,
) {
    val label = buildString {
        if (sessionTokens > 0L || sessionCostUsd > 0.0) {
            append("${formatCompactCount(sessionTokens)} tok · ${formatUsdCost(sessionCostUsd)}")
        } else {
            append("Today: ${formatUsdCost(dailyCostUsd)}")
        }
    }
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun ChatTurnUsageCaption(
    usage: ChatTurnUsage,
    contentColor: Color,
) {
    val parts = buildList {
        add(formatUsdCost(usage.totalCostUsd))
        usage.stt?.let { add("STT ${it.seconds}s") }
        usage.agent?.let { add("Agent ${formatCompactCount(it.totalTokens)} tok") }
        usage.tts?.let { add("TTS ${formatCompactCount(it.characters)} ch") }
    }
    Text(
        text = parts.joinToString(" · "),
        style = MaterialTheme.typography.labelSmall,
        color = contentColor.copy(alpha = 0.7f),
    )
}

@Composable
private fun AudioBubbleHeader(
    isPlaying: Boolean,
    durationMs: Long,
    timestampMs: Long,
    tint: Color,
    onTogglePlayPause: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            FilledIconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier.size(40.dp),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Text(
                    text = if (isPlaying) "⏸" else "▶",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            AudioSoundWaveBars(
                isAnimating = isPlaying,
                barColor = tint,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (durationMs > 0L) formatDuration(durationMs) else "Audio",
                style = MaterialTheme.typography.labelSmall,
                color = tint.copy(alpha = 0.8f),
            )
            Text(
                text = formatTime(timestampMs),
                style = MaterialTheme.typography.labelSmall,
                color = tint.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun AudioSoundWaveBars(
    isAnimating: Boolean,
    barColor: Color,
    modifier: Modifier = Modifier,
) {
    val staticHeights = listOf(0.35f, 0.7f, 0.5f, 0.9f, 0.6f, 0.85f, 0.4f, 0.75f, 0.55f, 0.8f, 0.45f, 0.65f)
    val transition = rememberInfiniteTransition(label = "soundWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 550),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "soundWavePhase",
    )

    Row(
        modifier = modifier.height(28.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        staticHeights.forEachIndexed { index, base ->
            val factor = if (isAnimating) {
                val offset = if (index % 2 == 0) phase else (1f - phase)
                (0.25f + (base * 0.45f) + (offset * 0.35f)).coerceIn(0.2f, 1f)
            } else {
                base
            }
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((26f * factor).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor.copy(alpha = if (isAnimating) 0.95f else 0.55f)),
            )
        }
    }
}

@Composable
private fun AgentCorrectionsSection(
    corrections: List<String>,
    contentColor: Color,
) {
    if (corrections.isEmpty()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "✓",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFF2E7D32),
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "No corrections",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF2E7D32),
                fontWeight = FontWeight.SemiBold,
            )
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            corrections.forEach { item ->
                Text(
                    text = "• $item",
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatInputBottomBar(
    state: ChatUiState,
    permissionState: ChatAudioPermissionState,
    onRequestPermission: () -> Unit,
    onAction: (ChatAction) -> Unit,
) {
    val isBusy = state.turnStage != ChatTurnStage.IDLE
    val canInteract = state.isReadyForChat && !isBusy
    val focusManager = LocalFocusManager.current
    val hintLocales = remember(state.targetLanguage) {
        val tag = state.targetLanguage.trim()
        if (tag.isNotEmpty()) {
            runCatching { LocaleList(tag) }.getOrDefault(LocaleList.Empty)
        } else {
            LocaleList.Empty
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = state.isKeyboardInputVisible && !state.isRecording,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = tween(durationMillis = 220),
            ) + expandVertically(
                expandFrom = Alignment.Bottom,
                animationSpec = tween(durationMillis = 220),
            ) + fadeIn(animationSpec = tween(durationMillis = 180)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = tween(durationMillis = 180),
            ) + shrinkVertically(
                shrinkTowards = Alignment.Bottom,
                animationSpec = tween(durationMillis = 180),
            ) + fadeOut(animationSpec = tween(durationMillis = 150)),
        ) {
            val focusRequester = remember { FocusRequester() }
            val keyboardController = LocalSoftwareKeyboardController.current
            var hasEverBeenFocused by remember { mutableStateOf(false) }
            var hasImeOpened by remember { mutableStateOf(false) }
            val isImeVisible = WindowInsets.isImeVisible

            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
                keyboardController?.show()
            }

            LaunchedEffect(isImeVisible) {
                if (isImeVisible) {
                    hasImeOpened = true
                } else if (hasImeOpened) {
                    focusManager.clearFocus()
                }
            }

            Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = state.textDraft,
                        onValueChange = { onAction(ChatAction.UpdateTextDraft(it)) },
                        placeholder = { Text("Type a message...") },
                        singleLine = false,
                        maxLines = 4,
                        enabled = canInteract,
                        keyboardOptions = KeyboardOptions(
                            imeAction = ImeAction.Send,
                            hintLocales = hintLocales,
                        ),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (canInteract && state.textDraft.isNotBlank()) {
                                    onAction(ChatAction.SendTextMessage)
                                }
                            },
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focusRequester)
                            .onFocusChanged { focusState ->
                                if (focusState.isFocused) {
                                    hasEverBeenFocused = true
                                } else if (hasEverBeenFocused) {
                                    keyboardController?.hide()
                                    onAction(ChatAction.CloseKeyboardInput)
                                }
                            },
                    )
                    FilledIconButton(
                        onClick = { onAction(ChatAction.SendTextMessage) },
                        enabled = canInteract && state.textDraft.isNotBlank(),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                        )
                    }
                }
            }
        }

        Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.isRecording) {
                    Button(
                        onClick = { onAction(ChatAction.StopAndSendRecording) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onError),
                            )
                            Text(
                                text = "Recording ${formatDuration(state.recordingElapsedMs)} · Tap to Send",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { onAction(ChatAction.CancelRecording) },
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Cancel")
                    }
                } else {
                    Button(
                        onClick = {
                            if (state.isKeyboardInputVisible) {
                                focusManager.clearFocus()
                            }
                            if (permissionState == ChatAudioPermissionState.Granted) {
                                onAction(ChatAction.StartRecording)
                            } else {
                                onRequestPermission()
                            }
                        },
                        enabled = canInteract,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text(
                            text = "Talk",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    OutlinedButton(
                        onClick = { onAction(ChatAction.OpenKeyboardInput) },
                        enabled = canInteract,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text("Keyboard")
                    }
                }
            }
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}

private fun formatTime(epochMs: Long): String {
    val local = Instant.fromEpochMilliseconds(epochMs)
        .toLocalDateTime(TimeZoneContext.System.currentTimeZone())
    val hour = local.hour.toString().padStart(2, '0')
    val minute = local.minute.toString().padStart(2, '0')
    return "$hour:$minute"
}

private fun formatDateTime(epochMs: Long): String {
    val local = Instant.fromEpochMilliseconds(epochMs)
        .toLocalDateTime(TimeZoneContext.System.currentTimeZone())
    val month = local.month.name.take(3).lowercase().replaceFirstChar { it.uppercase() }
    val day = local.day.toString().padStart(2, '0')
    val hour = local.hour.toString().padStart(2, '0')
    val minute = local.minute.toString().padStart(2, '0')
    return "$month $day, $hour:$minute"
}
