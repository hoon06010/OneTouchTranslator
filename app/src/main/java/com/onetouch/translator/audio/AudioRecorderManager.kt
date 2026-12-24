package com.onetouch.translator.audio

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.sqrt

/**
 * Manages low-bitrate AAC/MP4 voice recording with 100ms polling RMS-based VAD.
 *
 * Automatically stops recording after [SILENCE_DURATION_TO_STOP_MS] of continuous silence
 * following detected speech, or respects manual stop taps via [stopRecording].
 */
class AudioRecorderManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val lock = Any()
    private var mediaRecorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var vadJob: Job? = null
    private var isRecording = false

    fun startRecording(
        targetFile: File,
        onAmplitudeChanged: (normalizedLevel: Float, speechDetected: Boolean) -> Unit,
        onAutoStop: (recordedFile: File?) -> Unit,
        onNoSpeechDetected: () -> Unit,
        onError: (Throwable) -> Unit
    ) {
        cancelRecording()

        val recorder = createMediaRecorder()
        try {
            targetFile.parentFile?.mkdirs()
            if (targetFile.exists()) {
                targetFile.delete()
            }

            // Strict Android MediaRecorder state-machine configuration order.
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(SAMPLE_RATE_HZ)
                setAudioChannels(CHANNEL_COUNT_MONO)
                setAudioEncodingBitRate(BIT_RATE_BPS)
                setOutputFile(targetFile.absolutePath)
                prepare()
                start()
            }

            synchronized(lock) {
                mediaRecorder = recorder
                outputFile = targetFile
                isRecording = true
            }
        } catch (t: Throwable) {
            safelyRelease(recorder)
            if (targetFile.exists()) {
                targetFile.delete()
            }
            onError(t)
            return
        }

        vadJob = scope.launch(Dispatchers.Default) {
            // Isolate startup haptic vibration motor spike before arming speech detection.
            delay(STARTUP_HAPTIC_ISOLATION_MS)
            readMaxAmplitudeSafely()

            val rmsWindow = ArrayDeque<Int>(RMS_WINDOW_SIZE)
            var hasDetectedSpeech = false
            var silenceDurationMs = 0L
            var elapsedSinceArmMs = 0L

            while (isActive) {
                delay(POLL_INTERVAL_MS)
                elapsedSinceArmMs += POLL_INTERVAL_MS

                val peak = readMaxAmplitudeSafely() ?: break
                if (rmsWindow.size >= RMS_WINDOW_SIZE) {
                    rmsWindow.removeFirst()
                }
                rmsWindow.addLast(peak)

                val rms = sqrt(rmsWindow.sumOf { sample -> sample.toDouble() * sample } / rmsWindow.size)
                val normalizedLevel = (rms / NORMALIZATION_MAX_AMPLITUDE).toFloat().coerceIn(0f, 1f)

                if (rms >= SPEECH_ONSET_RMS_THRESHOLD || peak >= SPEECH_ONSET_PEAK_THRESHOLD) {
                    hasDetectedSpeech = true
                    silenceDurationMs = 0L
                } else if (hasDetectedSpeech) {
                    if (rms < SILENCE_RMS_THRESHOLD && peak < SILENCE_PEAK_THRESHOLD) {
                        silenceDurationMs += POLL_INTERVAL_MS
                    } else {
                        silenceDurationMs = 0L
                    }
                }

                onAmplitudeChanged(normalizedLevel, hasDetectedSpeech)

                if (hasDetectedSpeech && silenceDurationMs >= SILENCE_DURATION_TO_STOP_MS) {
                    val file = stopRecordingInternal(fromVadJob = true)
                    onAutoStop(file)
                    return@launch
                }

                if (elapsedSinceArmMs >= MAX_TOTAL_DURATION_MS) {
                    val file = stopRecordingInternal(fromVadJob = true)
                    onAutoStop(file)
                    return@launch
                }

                if (!hasDetectedSpeech && elapsedSinceArmMs >= MAX_INITIAL_SILENCE_MS) {
                    cancelRecordingInternal(fromVadJob = true)
                    onNoSpeechDetected()
                    return@launch
                }
            }
        }
    }

    /**
     * Stops the active recording cleanly and returns the validated `.m4a` file,
     * or `null` if no valid audio data was captured.
     */
    fun stopRecording(): File? = stopRecordingInternal(fromVadJob = false)

    /**
     * Aborts the active recording and deletes the incomplete output file.
     */
    fun cancelRecording() {
        cancelRecordingInternal(fromVadJob = false)
    }

    private fun stopRecordingInternal(fromVadJob: Boolean): File? {
        val recorder: MediaRecorder?
        val file: File?
        val jobToCancel: Job?

        synchronized(lock) {
            if (!isRecording) {
                return null
            }
            isRecording = false
            recorder = mediaRecorder
            file = outputFile
            mediaRecorder = null
            outputFile = null
            jobToCancel = if (fromVadJob) null else vadJob
            vadJob = null
        }

        jobToCancel?.cancel()

        if (recorder != null) {
            try {
                recorder.stop()
            } catch (_: RuntimeException) {
                // Can occur if stopped before the first AAC frame is flushed (< ~250ms).
            } finally {
                safelyRelease(recorder)
            }
        }

        return if (file != null && file.exists() && file.length() >= MIN_VALID_FILE_BYTES) {
            file
        } else {
            file?.delete()
            null
        }
    }

    private fun cancelRecordingInternal(fromVadJob: Boolean) {
        val recorder: MediaRecorder?
        val file: File?
        val jobToCancel: Job?

        synchronized(lock) {
            isRecording = false
            recorder = mediaRecorder
            file = outputFile
            mediaRecorder = null
            outputFile = null
            jobToCancel = if (fromVadJob) null else vadJob
            vadJob = null
        }

        jobToCancel?.cancel()

        if (recorder != null) {
            try {
                recorder.stop()
            } catch (_: RuntimeException) {
                // Ignore invalid state when aborting early.
            } finally {
                safelyRelease(recorder)
            }
        }

        if (file != null && file.exists()) {
            file.delete()
        }
    }

    private fun readMaxAmplitudeSafely(): Int? {
        val recorder = synchronized(lock) {
            if (isRecording) mediaRecorder else null
        } ?: return null

        return try {
            recorder.maxAmplitude
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun createMediaRecorder(): MediaRecorder {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context.applicationContext)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }

    private fun safelyRelease(recorder: MediaRecorder) {
        try {
            recorder.reset()
        } catch (_: RuntimeException) {
            // Safe best-effort reset before release.
        }
        try {
            recorder.release()
        } catch (_: RuntimeException) {
            // Safe best-effort release.
        }
    }

    private companion object {
        const val SAMPLE_RATE_HZ = 16_000
        const val CHANNEL_COUNT_MONO = 1
        const val BIT_RATE_BPS = 32_000

        const val STARTUP_HAPTIC_ISOLATION_MS = 180L
        const val POLL_INTERVAL_MS = 100L
        const val RMS_WINDOW_SIZE = 3

        const val SPEECH_ONSET_RMS_THRESHOLD = 1_450.0
        const val SPEECH_ONSET_PEAK_THRESHOLD = 2_200
        const val SILENCE_RMS_THRESHOLD = 900.0
        const val SILENCE_PEAK_THRESHOLD = 1_400

        const val SILENCE_DURATION_TO_STOP_MS = 1_200L
        const val MAX_TOTAL_DURATION_MS = 30_000L
        const val MAX_INITIAL_SILENCE_MS = 15_000L

        const val NORMALIZATION_MAX_AMPLITUDE = 12_000.0
        const val MIN_VALID_FILE_BYTES = 256L
    }
}
