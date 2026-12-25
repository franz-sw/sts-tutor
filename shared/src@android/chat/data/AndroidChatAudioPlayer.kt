package de.franzsw.ststutor.chat.data

import android.media.MediaPlayer
import de.franzsw.ststutor.chat.domain.ChatAudioPlayer
import de.franzsw.ststutor.chat.domain.ChatPlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class AndroidChatAudioPlayer : ChatAudioPlayer {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _playbackState = MutableStateFlow(ChatPlaybackState())
    override val playbackState: Flow<ChatPlaybackState> = _playbackState.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null

    override suspend fun togglePlayPause(messageId: String, filePath: String) {
        val current = _playbackState.value
        val activePlayer = mediaPlayer
        if (current.playingMessageId == messageId && activePlayer != null) {
            if (current.isPlaying) {
                activePlayer.pause()
                progressJob?.cancel()
                _playbackState.value = current.copy(
                    isPlaying = false,
                    positionMs = activePlayer.currentPosition.toLong(),
                )
            } else {
                activePlayer.start()
                _playbackState.value = current.copy(isPlaying = true)
                startProgressUpdates()
            }
        } else {
            play(messageId, filePath)
        }
    }

    override suspend fun play(messageId: String, filePath: String) {
        releasePlayer()
        runCatching {
            val player = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                setOnCompletionListener {
                    progressJob?.cancel()
                    _playbackState.value = ChatPlaybackState()
                    releasePlayer()
                }
                start()
            }
            mediaPlayer = player
            _playbackState.value = ChatPlaybackState(
                playingMessageId = messageId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = player.duration.toLong().coerceAtLeast(0L),
            )
            startProgressUpdates()
        }.onFailure {
            releasePlayer()
            _playbackState.value = ChatPlaybackState()
        }
    }

    override suspend fun stop() {
        releasePlayer()
        _playbackState.value = ChatPlaybackState()
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (isActive) {
                val player = mediaPlayer ?: break
                if (player.isPlaying) {
                    _playbackState.value = _playbackState.value.copy(
                        positionMs = player.currentPosition.toLong().coerceAtLeast(0L),
                        durationMs = player.duration.toLong().coerceAtLeast(0L),
                    )
                }
                delay(100L)
            }
        }
    }

    private fun releasePlayer() {
        progressJob?.cancel()
        progressJob = null
        try {
            mediaPlayer?.release()
        } catch (_: RuntimeException) {
            // Ignore cleanup errors
        } finally {
            mediaPlayer = null
        }
    }
}
