package de.franzsw.ststutor.livetutor.data

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import de.franzsw.ststutor.livetutor.domain.AudioController
import de.franzsw.ststutor.livetutor.domain.AudioFormat
import de.franzsw.ststutor.livetutor.domain.AudioPermissionChecker
import de.franzsw.ststutor.livetutor.domain.AudioPermissionDeniedException
import de.franzsw.ststutor.livetutor.domain.AudioPermissionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.media.AudioFormat as AndroidAudioFormat

class AndroidAudioController(
    private val permissionChecker: AudioPermissionChecker,
) : AudioController {

    private val _isMuted = MutableStateFlow(false)
    override val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _capturedChunks = MutableSharedFlow<ByteArray>(
        extraBufferCapacity = CAPTURE_BUFFER_CAPACITY,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    override val capturedChunks: Flow<ByteArray> = _capturedChunks.asSharedFlow()

    private val lifecycleLock = Any()
    private val playbackLock = Any()

    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var sessionScope: CoroutineScope? = null
    private var playbackChannel: Channel<ByteArray>? = null

    @SuppressLint("MissingPermission")
    override suspend fun start(format: AudioFormat) {
        if (permissionChecker.checkPermission() != AudioPermissionState.Granted) {
            throw AudioPermissionDeniedException()
        }

        stop()

        val inChannelMask = if (format.channels == 1) {
            AndroidAudioFormat.CHANNEL_IN_MONO
        } else {
            AndroidAudioFormat.CHANNEL_IN_STEREO
        }
        val outChannelMask = if (format.channels == 1) {
            AndroidAudioFormat.CHANNEL_OUT_MONO
        } else {
            AndroidAudioFormat.CHANNEL_OUT_STEREO
        }
        val encoding = AndroidAudioFormat.ENCODING_PCM_16BIT

        val minRecordSize = AudioRecord.getMinBufferSize(
            format.sampleRateHz,
            inChannelMask,
            encoding,
        ).coerceAtLeast(DEFAULT_FRAME_BYTES)
        val recordBufferSize = maxOf(minRecordSize, DEFAULT_FRAME_BYTES * 2)

        val record = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            format.sampleRateHz,
            inChannelMask,
            encoding,
            recordBufferSize,
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            throw IllegalStateException("Failed to initialize AudioRecord for format $format")
        }

        val aec = if (AcousticEchoCanceler.isAvailable()) {
            runCatching {
                AcousticEchoCanceler.create(record.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
        } else {
            null
        }

        val ns = if (NoiseSuppressor.isAvailable()) {
            runCatching {
                NoiseSuppressor.create(record.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
        } else {
            null
        }

        val minTrackSize = AudioTrack.getMinBufferSize(
            format.sampleRateHz,
            outChannelMask,
            encoding,
        ).coerceAtLeast(DEFAULT_FRAME_BYTES)
        val trackBufferSize = maxOf(minTrackSize, DEFAULT_FRAME_BYTES * 2)

        val trackBuilder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AndroidAudioFormat.Builder()
                    .setSampleRate(format.sampleRateHz)
                    .setChannelMask(outChannelMask)
                    .setEncoding(encoding)
                    .build()
            )
            .setBufferSizeInBytes(trackBufferSize)
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            trackBuilder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }

        val track = trackBuilder.build()
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            track.release()
            aec?.release()
            ns?.release()
            record.release()
            throw IllegalStateException("Failed to initialize AudioTrack for format $format")
        }

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val channel = Channel<ByteArray>(Channel.UNLIMITED)

        synchronized(lifecycleLock) {
            audioRecord = record
            audioTrack = track
            echoCanceler = aec
            noiseSuppressor = ns
            sessionScope = scope
            playbackChannel = channel
        }

        record.startRecording()
        track.play()

        scope.launch {
            val buffer = ByteArray(DEFAULT_FRAME_BYTES)
            while (isActive) {
                val read = record.read(buffer, 0, buffer.size)
                if (read > 0 && !_isMuted.value) {
                    _capturedChunks.tryEmit(buffer.copyOf(read))
                }
            }
        }

        scope.launch {
            for (chunk in channel) {
                if (!isActive) break
                synchronized(playbackLock) {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) {
                        track.write(chunk, 0, chunk.size)
                    }
                }
            }
        }
    }

    override suspend fun stop() {
        val scopeToCancel: CoroutineScope?
        val channelToClose: Channel<ByteArray>?
        val recordToRelease: AudioRecord?
        val trackToRelease: AudioTrack?
        val aecToRelease: AcousticEchoCanceler?
        val nsToRelease: NoiseSuppressor?

        synchronized(lifecycleLock) {
            scopeToCancel = sessionScope
            channelToClose = playbackChannel
            recordToRelease = audioRecord
            trackToRelease = audioTrack
            aecToRelease = echoCanceler
            nsToRelease = noiseSuppressor

            sessionScope = null
            playbackChannel = null
            audioRecord = null
            audioTrack = null
            echoCanceler = null
            noiseSuppressor = null
        }

        channelToClose?.close()
        scopeToCancel?.cancel()

        try { aecToRelease?.release() } catch (_: Throwable) {}
        try { nsToRelease?.release() } catch (_: Throwable) {}

        try {
            if (recordToRelease?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                recordToRelease.stop()
            }
        } catch (_: Throwable) {}
        try { recordToRelease?.release() } catch (_: Throwable) {}

        synchronized(playbackLock) {
            try {
                if (trackToRelease?.state == AudioTrack.STATE_INITIALIZED) {
                    trackToRelease.pause()
                    trackToRelease.flush()
                    trackToRelease.stop()
                }
            } catch (_: Throwable) {}
            try { trackToRelease?.release() } catch (_: Throwable) {}
        }
    }

    override fun setMuted(muted: Boolean) {
        _isMuted.value = muted
    }

    override fun playAudioChunk(pcmBytes: ByteArray) {
        if (pcmBytes.isEmpty()) return
        playbackChannel?.trySend(pcmBytes)
    }

    override fun flushPlayback() {
        val channel = playbackChannel
        if (channel != null) {
            while (channel.tryReceive().isSuccess) {
                // Drain queued audio chunks on barge-in
            }
        }
        synchronized(playbackLock) {
            val track = audioTrack ?: return
            if (track.state == AudioTrack.STATE_INITIALIZED) {
                track.pause()
                track.flush()
                track.play()
            }
        }
    }

    companion object {
        // 20ms at 24kHz 16-bit mono = 960 bytes
        private const val DEFAULT_FRAME_BYTES = 960
        private const val CAPTURE_BUFFER_CAPACITY = 64
    }
}
