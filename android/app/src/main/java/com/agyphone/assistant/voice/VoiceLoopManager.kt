package com.agyphone.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Central voice controller with REAL-TIME word-by-word streaming speech-to-text:
 * 1. Primary live STT: Android [SpeechRecognizer] with EXTRA_PARTIAL_RESULTS=true (words stream into
 *    [liveTranscript] every ~150-250ms while talking!).
 * 2. Automatic offline streaming fallback: Chunked local whisper.cpp (streams partial transcripts every ~1s
 *    while speaking so words still appear immediately even without Google Speech services).
 * 3. Dictation mode (tap Mic): streams live words directly into the composer text box without waiting
 *    for full talk; user sees every word in real time and can tap Send or keep editing.
 * 4. Hands-Free mode (Headset): streams live words into the composer as you talk, then auto-sends on
 *    utterance end and speaks the reply via TTS.
 */
object VoiceLoopManager {

    private const val TAG = "VoiceLoopManager"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var appContext: Context? = null
    private var recorder: AudioVadRecorder? = null
    private var ttsSpeaker: TtsSpeaker? = null
    private var initialized = false

    private var loopJob: Job? = null
    private var stopObserverJob: Job? = null

    @Volatile
    private var activeSpeechRecognizer: SpeechRecognizer? = null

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

    /** Real-time partial/final spoken text streaming immediately into composer while talking. */
    private val _liveTranscript = MutableStateFlow("")
    val liveTranscript: StateFlow<String> = _liveTranscript.asStateFlow()

    /** Increments at the start of each new dictation utterance so UI captures existing composer prefix. */
    private val _dictationSessionId = MutableStateFlow(0)
    val dictationSessionId: StateFlow<Int> = _dictationSessionId.asStateFlow()

    private val sessionCounter = AtomicInteger(0)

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
        appContext = appCtx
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

    fun clearLiveTranscript() {
        _liveTranscript.value = ""
    }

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
     * Tap Mic:
     * - If IDLE: start live streaming dictation directly into the composer!
     * - If LISTENING: stop listening now and keep the streamed words in the composer (or send in hands-free).
     * - If SPEAKING/THINKING: barge-in and start listening immediately.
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

    fun finishListeningNow() {
        recorder?.finishNow()
        scope.launch(Dispatchers.Main) {
            runCatching { activeSpeechRecognizer?.stopListening() }
        }
    }

    fun interruptAndListen() {
        val keepHandsFree = _handsFreeEnabled.value
        ttsSpeaker?.stop()
        recorder?.cancel()
        destroySpeechRecognizerAsync()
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

    fun stopAll() {
        _handsFreeEnabled.value = false
        recorder?.cancel()
        destroySpeechRecognizerAsync()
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

    private fun destroySpeechRecognizerAsync() {
        scope.launch(Dispatchers.Main) {
            val sr = activeSpeechRecognizer
            activeSpeechRecognizer = null
            if (sr != null) {
                runCatching { sr.cancel() }
                runCatching { sr.destroy() }
            }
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
        val settings = AppContainer.settings
        val bridge = AppContainer.bridgeClient
        val language = settings.voiceLanguage.value
        val preferWhisper = settings.voiceEngine.value != "google"

        _liveTranscript.value = ""
        _dictationSessionId.value = sessionCounter.incrementAndGet()
        _state.value = VoiceLoopState.LISTENING
        _statusHint.value = if (preferWhisper) {
            if (isContinuous) "Whisper listening (hands-free)…" else "Whisper live listening…"
        } else {
            if (isContinuous) "Listening (hands-free)…" else "Listening live…"
        }

        val transcript = if (preferWhisper) {
            // Primary: Fast live-streaming local Whisper (Large-v3-Turbo q5_0, multilingual code-switching!)
            val whisperText = runStreamingWhisper(isContinuous, language)
            if (whisperText.isNotBlank()) {
                whisperText
            } else if (bridge.health.value?.whisperUp != true) {
                // Automatic fallback to Google Speech if whisper-server is down
                tryNativeStreamingStt(language).text.trim()
            } else {
                ""
            }
        } else {
            // Optional Google Speech mode (selected in Settings)
            val nativeOutcome = tryNativeStreamingStt(language)
            if (nativeOutcome.handled) {
                nativeOutcome.text.trim()
            } else {
                runStreamingWhisper(isContinuous, language)
            }
        }

        _amplitude.value = 0f

        if (transcript.isBlank() || isIgnoredWhisperArtifact(transcript)) {
            return
        }

        _liveTranscript.value = transcript

        // In normal Push-to-Talk Dictation mode (NOT hands-free), keep the live-written words in the composer
        // so the user sees every word immediately and can tap Send or edit before sending!
        if (!isContinuous) {
            _state.value = VoiceLoopState.IDLE
            return
        }

        // Hands-free mode: auto-send to Agy and speak the reply
        _state.value = VoiceLoopState.THINKING
        _statusHint.value = "Thinking…"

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
            _liveTranscript.value = ""
            val replyText = withTimeoutOrNull(300_000L) {
                replyDeferred.await()
            } ?: ""

            if (replyText.isNotBlank() && settings.ttsEnabled.value) {
                _state.value = VoiceLoopState.SPEAKING
                _statusHint.value = "Speaking…"
                speakAndSuspend(replyText, language)
            }
        } finally {
            replyCollector.cancel()
        }
    }

    private data class NativeSttOutcome(
        val handled: Boolean,
        val text: String = "",
        val fallbackReason: String = "",
    )

    private suspend fun tryNativeStreamingStt(language: String): NativeSttOutcome {
        val ctx = appContext ?: return NativeSttOutcome(false, fallbackReason = "no context")
        val available = withContext(Dispatchers.Main) {
            runCatching { SpeechRecognizer.isRecognitionAvailable(ctx) }.getOrDefault(false)
        }
        if (!available) {
            return NativeSttOutcome(false, fallbackReason = "SpeechRecognizer unavailable")
        }

        return withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val finished = AtomicBoolean(false)
                var latestPartial = ""

                fun finishOnce(outcome: NativeSttOutcome) {
                    if (!finished.compareAndSet(false, true)) return
                    val sr = activeSpeechRecognizer
                    activeSpeechRecognizer = null
                    if (sr != null) {
                        runCatching { sr.destroy() }
                    }
                    _amplitude.value = 0f
                    if (cont.isActive) cont.resume(outcome)
                }

                val sr = try {
                    SpeechRecognizer.createSpeechRecognizer(ctx)
                } catch (e: Exception) {
                    finishOnce(NativeSttOutcome(false, fallbackReason = "create failed: ${e.message}"))
                    return@suspendCancellableCoroutine
                }
                activeSpeechRecognizer = sr

                cont.invokeOnCancellation {
                    finished.set(true)
                    activeSpeechRecognizer = null
                    runCatching { sr.cancel() }
                    runCatching { sr.destroy() }
                }

                sr.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        Log.i(TAG, "SpeechRecognizer onReadyForSpeech (live word streaming active)")
                        _statusHint.value = "Speak now (live)…"
                    }

                    override fun onBeginningOfSpeech() {}

                    override fun onRmsChanged(rmsdB: Float) {
                        val norm = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _amplitude.value = norm
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _amplitude.value = 0f
                    }

                    override fun onError(error: Int) {
                        Log.w(TAG, "SpeechRecognizer onError=$error latestPartial='${latestPartial.take(40)}'")
                        // If we already captured live partial words before timeout/no-match, keep them!
                        if (latestPartial.isNotBlank() &&
                            (error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || error == SpeechRecognizer.ERROR_NO_MATCH)
                        ) {
                            finishOnce(NativeSttOutcome(true, text = latestPartial))
                            return
                        }
                        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
                            finishOnce(NativeSttOutcome(true, text = ""))
                            return
                        }
                        // Network/client/service unavailable -> immediately fall back to local streaming whisper.cpp!
                        finishOnce(NativeSttOutcome(false, fallbackReason = "SpeechRecognizer error=$error"))
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty().ifBlank { latestPartial }
                        Log.i(TAG, "SpeechRecognizer onResults len=${text.length}")
                        if (text.isNotBlank()) {
                            _liveTranscript.value = text
                        }
                        finishOnce(NativeSttOutcome(true, text = text))
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val stable = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        val unstable = partialResults
                            ?.getStringArrayList("android.speech.extra.UNSTABLE_TEXT")
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        val combined = when {
                            stable.isNotBlank() && unstable.isNotBlank() && !stable.endsWith(unstable, ignoreCase = true) ->
                                "$stable $unstable"
                            stable.isNotBlank() -> stable
                            else -> unstable
                        }.trim()
                        if (combined.isNotBlank()) {
                            latestPartial = combined
                            _liveTranscript.value = combined
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    if (language.isNotBlank() && !language.equals("auto", ignoreCase = true)) {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                    } else {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                    }
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2200L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
                }
                try {
                    sr.startListening(intent)
                } catch (e: Exception) {
                    finishOnce(NativeSttOutcome(false, fallbackReason = "startListening: ${e.message}"))
                }
            }
        }
    }

    private suspend fun runStreamingWhisper(isContinuous: Boolean, language: String): String {
        val rec = recorder ?: return ""
        val settings = AppContainer.settings
        val bridge = AppContainer.bridgeClient
        val chunkInFlight = AtomicBoolean(false)
        val latestPendingWav = AtomicReference<ByteArray?>(null)

        fun fireChunk(wav: ByteArray) {
            if (!chunkInFlight.compareAndSet(false, true)) {
                latestPendingWav.set(wav)
                return
            }
            scope.launch {
                var currentWav: ByteArray? = wav
                try {
                    while (currentWav != null && _state.value == VoiceLoopState.LISTENING) {
                        val toSend = currentWav
                        latestPendingWav.set(null)
                        bridge.transcribeWav(toSend, language, partial = true).onSuccess { partialText ->
                            val cleaned = partialText.trim()
                            if (cleaned.isNotBlank() && !isIgnoredWhisperArtifact(cleaned)) {
                                _liveTranscript.value = cleaned
                            }
                        }
                        currentWav = latestPendingWav.getAndSet(null)
                    }
                } finally {
                    chunkInFlight.set(false)
                    // Drain one more pending chunk if it raced right before set(false)
                    val raced = latestPendingWav.getAndSet(null)
                    if (raced != null && _state.value == VoiceLoopState.LISTENING) {
                        fireChunk(raced)
                    }
                }
            }
        }

        val wavBytes = rec.recordUtterance(
            silenceTimeoutMs = settings.silenceTimeoutMs.value,
            maxIdleWaitMs = if (isContinuous) 180_000L else 20_000L,
            chunkIntervalMs = 550L,
            onAmplitude = { amp -> _amplitude.value = amp },
            onChunkWav = { partialWav -> fireChunk(partialWav) },
        )
        _amplitude.value = 0f

        if (wavBytes == null || wavBytes.size <= 44) {
            return _liveTranscript.value.trim()
        }

        _state.value = VoiceLoopState.TRANSCRIBING
        _statusHint.value = "Finalizing…"

        val transcriptResult = bridge.transcribeWav(wavBytes, language, partial = false)
        return transcriptResult.getOrElse { err ->
            if (_liveTranscript.value.isNotBlank()) {
                _liveTranscript.value
            } else {
                _lastError.value = "Transcription failed: ${err.message ?: "bridge unavailable"}"
                ""
            }
        }.trim()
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
