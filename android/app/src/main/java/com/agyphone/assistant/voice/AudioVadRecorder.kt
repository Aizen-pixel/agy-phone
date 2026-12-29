package com.agyphone.assistant.voice

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 16kHz 16-bit mono PCM AudioRecord capture with RMS energy-based Voice Activity Detection (VAD).
 *
 * - Auto-calibrates ambient noise floor during initial ~320ms
 * - Keeps a short pre-roll buffer (~300ms) so initial syllables aren't clipped
 * - Detects speech onset when RMS exceeds adaptive threshold for consecutive frames
 * - Ends utterance after [silenceTimeoutMs] of silence
 * - Discards noise bursts shorter than [minSpeechDurationMs] (default 350ms)
 * - Encodes output with a standard 44-byte RIFF/WAVE header
 */
class AudioVadRecorder(
    private val context: Context
) {
    companion object {
        const val SAMPLE_RATE = 16_000
        const val CHANNELS = 1
        const val BITS_PER_SAMPLE = 16
        private const val FRAME_MS = 20
        private const val FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000 // 320 samples
        private const val CALIBRATION_FRAMES = 16 // 320ms ambient floor calibration
        private const val PRE_ROLL_FRAMES = 15 // 300ms pre-roll
        private const val ONSET_CONSECUTIVE_FRAMES = 3 // 60ms sustained energy
        private const val MIN_SPEECH_RMS = 420.0
        private const val ONSET_MULTIPLIER = 2.6
        private const val CONTINUATION_MULTIPLIER = 1.75
        private const val MIN_SPEECH_DURATION_MS = 350L
        private const val MAX_UTTERANCE_MS = 45_000L
        private const val MAX_IDLE_WAIT_MS = 120_000L
    }

    @Volatile
    private var stopRequested = false

    @Volatile
    private var finishNowRequested = false

    fun cancel() {
        stopRequested = true
    }

    /**
     * For push-to-talk release or manual early commit: if speech has been captured,
     * stops recording and returns the WAV immediately.
     */
    fun finishNow() {
        finishNowRequested = true
    }

    fun hasAudioPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Captures a single utterance and returns WAV bytes, or null if cancelled / no valid speech detected.
     * Invokes [onChunkWav] roughly every [chunkIntervalMs] while speech is in progress so callers can
     * stream live partial transcripts immediately as the user talks.
     */
    @SuppressLint("MissingPermission")
    suspend fun recordUtterance(
        silenceTimeoutMs: Long = 1200L,
        maxIdleWaitMs: Long = MAX_IDLE_WAIT_MS,
        chunkIntervalMs: Long = 1000L,
        onAmplitude: (Float) -> Unit = {},
        onChunkWav: ((ByteArray) -> Unit)? = null,
    ): ByteArray? = withContext(Dispatchers.IO) {
        if (!hasAudioPermission()) {
            throw SecurityException("RECORD_AUDIO permission not granted")
        }

        stopRequested = false
        finishNowRequested = false

        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(FRAME_SAMPLES * 2 * 4)

        val audioSource = MediaRecorder.AudioSource.VOICE_RECOGNITION
        val recorder = AudioRecord(
            audioSource,
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf
        )

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            throw IllegalStateException("AudioRecord failed to initialize")
        }

        val pcmBuffer = ShortArray(FRAME_SAMPLES)
        val preRoll = ArrayDeque<ShortArray>(PRE_ROLL_FRAMES + 1)
        val capturedPcm = ByteArrayOutputStream(SAMPLE_RATE * 2 * 4)

        var ambientRms = 260.0
        var calibrationCount = 0
        var calibrationSum = 0.0

        var speechDetected = false
        var consecutiveSpeechFrames = 0
        var speechDurationMs = 0L
        var silenceDurationMs = 0L
        var totalSpeechEnergyMs = 0L
        var idleWaitMs = 0L
        var lastChunkEmittedAtMs = 0L

        try {
            recorder.startRecording()

            while (isActive && !stopRequested) {
                val read = recorder.read(pcmBuffer, 0, FRAME_SAMPLES)
                if (read <= 0) continue

                val rms = computeRms(pcmBuffer, read)
                val normalizedAmp = ((rms - ambientRms * 0.8) / 4500.0)
                    .coerceIn(0.0, 1.0)
                    .toFloat()
                onAmplitude(normalizedAmp)

                // Phase 1: Initial ambient noise floor calibration
                if (calibrationCount < CALIBRATION_FRAMES) {
                    calibrationSum += rms
                    calibrationCount++
                    if (calibrationCount == CALIBRATION_FRAMES) {
                        ambientRms = (calibrationSum / CALIBRATION_FRAMES).coerceIn(120.0, 1800.0)
                    }
                    pushPreRoll(preRoll, pcmBuffer.copyOf(read))
                    continue
                }

                val onsetThreshold = max(MIN_SPEECH_RMS, ambientRms * ONSET_MULTIPLIER)
                val continueThreshold = max(MIN_SPEECH_RMS * 0.72, ambientRms * CONTINUATION_MULTIPLIER)

                if (!speechDetected) {
                    pushPreRoll(preRoll, pcmBuffer.copyOf(read))
                    idleWaitMs += FRAME_MS

                    if (rms >= onsetThreshold) {
                        consecutiveSpeechFrames++
                        if (consecutiveSpeechFrames >= ONSET_CONSECUTIVE_FRAMES) {
                            speechDetected = true
                            silenceDurationMs = 0L
                            speechDurationMs = (consecutiveSpeechFrames * FRAME_MS).toLong()
                            totalSpeechEnergyMs = speechDurationMs
                            // Flush pre-roll into captured PCM
                            for (chunk in preRoll) {
                                writeShortsLittleEndian(capturedPcm, chunk, chunk.size)
                            }
                            preRoll.clear()
                        }
                    } else {
                        consecutiveSpeechFrames = 0
                        // Gently adapt ambient floor upward/downward during quiet periods
                        ambientRms = (ambientRms * 0.96 + rms * 0.04).coerceIn(100.0, 2000.0)
                    }

                    if (finishNowRequested || idleWaitMs >= maxIdleWaitMs) {
                        break
                    }
                } else {
                    writeShortsLittleEndian(capturedPcm, pcmBuffer, read)
                    speechDurationMs += FRAME_MS

                    if (rms >= continueThreshold) {
                        silenceDurationMs = 0L
                        totalSpeechEnergyMs += FRAME_MS
                    } else {
                        silenceDurationMs += FRAME_MS
                    }

                    if (onChunkWav != null &&
                        chunkIntervalMs > 0L &&
                        speechDurationMs - lastChunkEmittedAtMs >= chunkIntervalMs &&
                        totalSpeechEnergyMs >= 300L
                    ) {
                        lastChunkEmittedAtMs = speechDurationMs
                        val snapPcm = capturedPcm.toByteArray()
                        if (snapPcm.isNotEmpty()) {
                            onChunkWav(encodeWav(snapPcm, SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE))
                        }
                    }

                    if (finishNowRequested) {
                        break
                    }

                    if (silenceDurationMs >= silenceTimeoutMs) {
                        // Guard against short transient noise bursts (< 350ms of actual speech)
                        if (totalSpeechEnergyMs < MIN_SPEECH_DURATION_MS) {
                            capturedPcm.reset()
                            speechDetected = false
                            consecutiveSpeechFrames = 0
                            speechDurationMs = 0L
                            silenceDurationMs = 0L
                            totalSpeechEnergyMs = 0L
                            continue
                        }
                        break
                    }

                    if (speechDurationMs >= MAX_UTTERANCE_MS) {
                        break
                    }
                }
            }
        } finally {
            onAmplitude(0f)
            try {
                if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    recorder.stop()
                }
            } catch (_: Exception) {
            }
            recorder.release()
        }

        if (stopRequested || !speechDetected || totalSpeechEnergyMs < MIN_SPEECH_DURATION_MS) {
            return@withContext null
        }

        val rawPcm = capturedPcm.toByteArray()
        if (rawPcm.isEmpty()) return@withContext null

        encodeWav(rawPcm, SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE)
    }

    private fun pushPreRoll(queue: ArrayDeque<ShortArray>, frame: ShortArray) {
        if (queue.size >= PRE_ROLL_FRAMES) {
            queue.removeFirst()
        }
        queue.addLast(frame)
    }

    private fun computeRms(samples: ShortArray, count: Int): Double {
        if (count <= 0) return 0.0
        var sumSq = 0.0
        for (i in 0 until count) {
            val s = samples[i].toDouble()
            sumSq += s * s
        }
        return sqrt(sumSq / count)
    }

    private fun writeShortsLittleEndian(out: ByteArrayOutputStream, samples: ShortArray, count: Int) {
        val bytes = ByteArray(count * 2)
        for (i in 0 until count) {
            val v = samples[i].toInt()
            bytes[i * 2] = (v and 0xFF).toByte()
            bytes[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
        }
        out.write(bytes)
    }

    fun encodeWav(
        pcmData: ByteArray,
        sampleRate: Int = SAMPLE_RATE,
        channels: Int = CHANNELS,
        bitsPerSample: Int = BITS_PER_SAMPLE
    ): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = (channels * bitsPerSample / 8).toShort()
        val dataSize = pcmData.size
        val chunkSize = 36 + dataSize

        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            // RIFF chunk descriptor
            put('R'.code.toByte())
            put('I'.code.toByte())
            put('F'.code.toByte())
            put('F'.code.toByte())
            putInt(chunkSize)
            put('W'.code.toByte())
            put('A'.code.toByte())
            put('V'.code.toByte())
            put('E'.code.toByte())
            // fmt sub-chunk
            put('f'.code.toByte())
            put('m'.code.toByte())
            put('t'.code.toByte())
            put(' '.code.toByte())
            putInt(16) // PCM subchunk1 size
            putShort(1) // AudioFormat = 1 (PCM)
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort(blockAlign)
            putShort(bitsPerSample.toShort())
            // data sub-chunk
            put('d'.code.toByte())
            put('a'.code.toByte())
            put('t'.code.toByte())
            put('a'.code.toByte())
            putInt(dataSize)
        }.array()

        return ByteArray(44 + dataSize).also { wav ->
            System.arraycopy(header, 0, wav, 0, 44)
            System.arraycopy(pcmData, 0, wav, 44, min(dataSize, pcmData.size))
        }
    }
}
