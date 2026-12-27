package com.agyphone.assistant.voice

import android.content.Context
import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.VoiceLoopState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Central voice controller supporting:
 * 1. Push-to-talk single turn (listen -> local whisper.cpp -> agy -> optional TTS)
 * 2. Continuous hands-free loop (auto-resumes listening after TTS finishes)
 * 3. Instant barge-in interrupt ([interruptAndListen]) and full stop ([stopAll])
 */
object VoiceLoopManager {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var recorder: AudioVadRecorder? = null
    private var ttsSpeaker: TtsSpeaker? = null
    private var initialized = false

    private var loopJob: Job? = null
    private var stopObserverJob: Job? = null

    private val _state = MutableStateFlow(VoiceLoopState.IDLE)
    val state: StateFlow<VoiceLoopState> = _state.asStateFlow()

    private val _handsFreeEnabled = MutableStateFlow(false)
    val handsFreeEnabled: StateFlow<Boolean> = _handsFreeEnabled.asStateFlow()

    private val _amplitude = MutableStateFlow(0f)
    val amplitude: StateFlow<Float> = _amplitude.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _statusHint = MutableStateFlow<String?>(null)
    val statusHint: StateFlow<String?> = _statusHint.asStateFlow()

    private val ignoredTranscripts = setOf(
        "[blank_audio]",
        "(blank audio)",
        "[silence]",
        "(silence)",
        "[music]",
        "(music)",
        "you",
        "thank you.",
        "."
    )

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val appCtx = context.applicationContext
        recorder = AudioVadRecorder(appCtx)
        ttsSpeaker = TtsSpeaker(appCtx)
        initialized = true

        stopObserverJob?.cancel()
        stopObserverJob = scope.launch {
            AppBus.stopRequested.collect {
                stopAll()
            }
        }
    }

    fun hasAudioPermission(): Boolean = recorder?.hasAudioPermission() == true

    fun clearError() {
        _lastError.value = null
    }

    /**
     * Toggle continuous hands-free voice loop.
     */
    fun toggleHandsFree() {
        setHandsFree(!_handsFreeEnabled.value)
    }

    fun setHandsFree(enabled: Boolean) {
        if (enabled) {
            if (!hasAudioPermission()) {
                _lastError.value = "Microphone permission required for voice mode"
                _handsFreeEnabled.value = false
                return
            }
            _handsFreeEnabled.value = true
            _lastError.value = null
            startLoop(continuous = true)
        } else {
            _handsFreeEnabled.value = false
            stopAll()
        }
    }

    /**
     * Trigger a single push-to-talk turn (or commit current utterance if already listening,
     * or barge-in if currently speaking/thinking).
     */
    fun onMicButtonTap() {
        when (_state.value) {
            VoiceLoopState.IDLE -> startSingleTurn()
            VoiceLoopState.LISTENING -> finishListeningNow()
            VoiceLoopState.SPEAKING, VoiceLoopState.THINKING -> interruptAndListen()
            VoiceLoopState.TRANSCRIBING -> Unit
        }
    }

    fun startSingleTurn() {
        if (!hasAudioPermission()) {
            _lastError.value = "Microphone permission required"
            return
        }
        _lastError.value = null
        startLoop(continuous = _handsFreeEnabled.value)
    }

    /**
     * Commits whatever speech has been recorded so far and proceeds straight to transcription.
     */
    fun finishListeningNow() {
        recorder?.finishNow()
    }

    /**
     * Instant barge-in: stops TTS, cancels any in-flight recording/turn, and immediately begins listening.
     */
    fun interruptAndListen() {
        val keepHandsFree = _handsFreeEnabled.value
        ttsSpeaker?.stop()
        recorder?.cancel()
        if (_state.value == VoiceLoopState.THINKING || AppContainer.bridgeClient.isBusy.value) {
            AppContainer.bridgeClient.stopCurrentTurn()
        }
        loopJob?.cancel()
        loopJob = null
        _amplitude.value = 0f
        _lastError.value = null
        _handsFreeEnabled.value = keepHandsFree
        startLoop(continuous = keepHandsFree)
    }

    /**
     * Stops everything: disables hands-free, cancels recording, stops TTS, resets state to IDLE.
     */
    fun stopAll() {
        _handsFreeEnabled.value = false
        recorder?.cancel()
        ttsSpeaker?.stop()
        loopJob?.cancel()
        loopJob = null
        _amplitude.value = 0f
        _statusHint.value = null
        _state.value = VoiceLoopState.IDLE
    }

    fun speakText(text: String) {
        val speaker = ttsSpeaker ?: return
        val lang = AppContainer.settings.voiceLanguage.value
        speaker.speak(text, lang)
    }

    fun stopSpeaking() {
        ttsSpeaker?.stop()
        if (_state.value == VoiceLoopState.SPEAKING) {
            _state.value = VoiceLoopState.IDLE
        }
    }

    private fun startLoop(continuous: Boolean) {
        loopJob?.cancel()
        loopJob = scope.launch {
            try {
                do {
                    runOneVoiceTurn(isContinuous = continuous || _handsFreeEnabled.value)
                    if (!isActive) break
                    if (_handsFreeEnabled.value) {
                        // Brief pause before reopening mic so speaker echo dissipates
                        delay(280L)
                    }
                } while (isActive && _handsFreeEnabled.value)
            } catch (_: CancellationException) {
                // Normal interruption/stop
            } catch (e: SecurityException) {
                _lastError.value = "Microphone permission required"
                _handsFreeEnabled.value = false
            } catch (e: Exception) {
                _lastError.value = e.message ?: "Voice loop error"
            } finally {
                _amplitude.value = 0f
                _statusHint.value = null
                _state.value = VoiceLoopState.IDLE
            }
        }
    }

    private suspend fun runOneVoiceTurn(isContinuous: Boolean) {
        val rec = recorder ?: throw IllegalStateException("VoiceLoopManager not initialized")
        val settings = AppContainer.settings
        val bridge = AppContainer.bridgeClient

        // 1. Listen with VAD
        _state.value = VoiceLoopState.LISTENING
        _statusHint.value = if (isContinuous) "Listening (hands-free)..." else "Listening..."

        val wavBytes = rec.recordUtterance(
            silenceTimeoutMs = settings.silenceTimeoutMs.value,
            maxIdleWaitMs = if (isContinuous) 180_000L else 15_000L,
            onAmplitude = { amp -> _amplitude.value = amp }
        )
        _amplitude.value = 0f

        if (wavBytes == null || wavBytes.size <= 44) {
            return
        }

        // 2. Transcribe via local whisper.cpp on Termux bridge
        _state.value = VoiceLoopState.TRANSCRIBING
        _statusHint.value = "Transcribing..."

        val language = settings.voiceLanguage.value
        val transcriptResult = bridge.transcribeWav(wavBytes, language)
        val transcript = transcriptResult.getOrElse { err ->
            _lastError.value = "Transcription failed: ${err.message ?: "bridge unavailable"}"
            if (!isContinuous) return
            delay(800L)
            return
        }.trim()

        if (transcript.isBlank() || isIgnoredWhisperArtifact(transcript)) {
            return
        }

        // 3. Send to agy and await completed reply
        _state.value = VoiceLoopState.THINKING
        _statusHint.value = "Thinking..."

        val replyDeferred = CompletableDeferred<String>()
        val replyCollector = scope.launch {
            try {
                val (_, replyText) = bridge.lastCompletedReply.first()
                replyDeferred.complete(replyText)
            } catch (e: Exception) {
                replyDeferred.completeExceptionally(e)
            }
        }

        try {
            bridge.sendMessage(transcript, voiceMode = true)
            // Wait up to 5 minutes for multi-step tool turns
            val replyText = withTimeoutOrNull(300_000L) {
                replyDeferred.await()
            } ?: ""

            // 4. Speak reply via TTS if enabled
            if (replyText.isNotBlank() && settings.ttsEnabled.value) {
                _state.value = VoiceLoopState.SPEAKING
                _statusHint.value = "Speaking..."
                speakAndSuspend(replyText, language)
            }
        } finally {
            replyCollector.cancel()
        }
    }

    private suspend fun speakAndSuspend(text: String, language: String) {
        val speaker = ttsSpeaker ?: return
        suspendCancellableCoroutine<Unit> { cont ->
            cont.invokeOnCancellation {
                speaker.stop()
            }
            speaker.speak(text, language) {
                if (cont.isActive) {
                    cont.resume(Unit)
                }
            }
        }
    }

    private fun isIgnoredWhisperArtifact(text: String): Boolean {
        val normalized = text.trim().lowercase()
        if (normalized in ignoredTranscripts) return true
        if (normalized.startsWith("[") && normalized.endsWith("]") && normalized.length < 24) return true
        if (normalized.startsWith("(") && normalized.endsWith(")") && normalized.length < 24) return true
        return false
    }
}
