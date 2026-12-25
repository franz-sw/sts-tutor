package de.franzsw.ststutor.chat.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import de.franzsw.ststutor.chat.domain.ChatAudioRecorder
import de.franzsw.ststutor.chat.domain.RecordedAudioClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class AndroidChatAudioRecorder(
    private val context: Context,
) : ChatAudioRecorder {

    private var recorder: MediaRecorder? = null
    private var currentOutputPath: String? = null
    private var startTimeMs: Long = 0L

    override suspend fun startRecording(outputPath: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            releaseRecorder()
            val file = File(outputPath)
            file.parentFile?.mkdirs()

            val instance = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context.applicationContext)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            instance.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(16_000)
                setAudioEncodingBitRate(48_000)
                setAudioChannels(1)
                setOutputFile(outputPath)
                prepare()
                start()
            }
            recorder = instance
            currentOutputPath = outputPath
            startTimeMs = System.currentTimeMillis()
        }.onFailure {
            releaseRecorder()
            File(outputPath).delete()
            currentOutputPath = null
        }
    }

    override suspend fun stopRecording(): Result<RecordedAudioClip> = withContext(Dispatchers.IO) {
        val activeRecorder = recorder
            ?: return@withContext Result.failure(IllegalStateException("No active recording."))
        val path = currentOutputPath
            ?: return@withContext Result.failure(IllegalStateException("Missing recording output path."))

        return@withContext runCatching {
            try {
                activeRecorder.stop()
            } finally {
                releaseRecorder()
                currentOutputPath = null
            }
            val durationMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
            val file = File(path)
            val bytes = file.readBytes()
            if (bytes.isEmpty()) {
                file.delete()
                error("Recorded audio file is empty.")
            }
            RecordedAudioClip(
                filePath = path,
                durationMs = durationMs,
                bytes = bytes,
            )
        }.onFailure {
            File(path).delete()
        }
    }

    override suspend fun cancelRecording() {
        withContext(Dispatchers.IO) {
            val path = currentOutputPath
            try {
                recorder?.stop()
            } catch (_: RuntimeException) {
                // MediaRecorder.stop() can throw if stopped immediately after start()
            } finally {
                releaseRecorder()
                currentOutputPath = null
            }
            if (path != null) {
                File(path).delete()
            }
        }
    }

    private fun releaseRecorder() {
        try {
            recorder?.reset()
            recorder?.release()
        } catch (_: RuntimeException) {
            // Ignore cleanup errors
        } finally {
            recorder = null
        }
    }
}
