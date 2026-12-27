package com.agyphone.assistant.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Android TextToSpeech wrapper with Markdown cleanup, automatic/explicit language selection,
 * chunked utterance playback, and reactive [isSpeaking] state.
 */
class TtsSpeaker(context: Context) {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null

    @Volatile
    private var initialized = false

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val completionCallbacks = ConcurrentHashMap<String, () -> Unit>()
    private var pendingSpeak: Triple<String, String, (() -> Unit)?>? = null

    init {
        initEngine()
    }

    private fun initEngine() {
        tts = TextToSpeech(appContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                initialized = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        val cb = utteranceId?.let { completionCallbacks.remove(it) }
                        if (cb != null) {
                            _isSpeaking.value = false
                            cb.invoke()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        val cb = utteranceId?.let { completionCallbacks.remove(it) }
                        _isSpeaking.value = false
                        cb?.invoke()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        val cb = utteranceId?.let { completionCallbacks.remove(it) }
                        _isSpeaking.value = false
                        cb?.invoke()
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        val cb = utteranceId?.let { completionCallbacks.remove(it) }
                        _isSpeaking.value = false
                        cb?.invoke()
                    }
                })
                pendingSpeak?.let { (text, lang, onDone) ->
                    pendingSpeak = null
                    speak(text, lang, onDone)
                }
            }
        }
    }

    fun speak(text: String, language: String = "auto", onDone: (() -> Unit)? = null) {
        val cleaned = stripMarkdown(text)
        if (cleaned.isBlank()) {
            _isSpeaking.value = false
            onDone?.invoke()
            return
        }

        val engine = tts
        if (!initialized || engine == null) {
            pendingSpeak = Triple(cleaned, language, onDone)
            if (engine == null) initEngine()
            return
        }

        stopInternal(invokeCallbacks = false)
        applyLanguage(engine, cleaned, language)

        val maxLen = TextToSpeech.getMaxSpeechInputLength().coerceAtLeast(1000) - 100
        val chunks = splitIntoChunks(cleaned, maxLen)
        if (chunks.isEmpty()) {
            _isSpeaking.value = false
            onDone?.invoke()
            return
        }

        _isSpeaking.value = true
        val params = Bundle()
        chunks.forEachIndexed { index, chunk ->
            val utteranceId = "agy_${UUID.randomUUID()}"
            val isLast = index == chunks.lastIndex
            if (isLast && onDone != null) {
                completionCallbacks[utteranceId] = onDone
            } else if (isLast) {
                completionCallbacks[utteranceId] = {}
            }
            val queueMode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val result = engine.speak(chunk, queueMode, params, utteranceId)
            if (result == TextToSpeech.ERROR && isLast) {
                completionCallbacks.remove(utteranceId)
                _isSpeaking.value = false
                onDone?.invoke()
            }
        }
    }

    fun stop() {
        pendingSpeak = null
        stopInternal(invokeCallbacks = true)
    }

    private fun stopInternal(invokeCallbacks: Boolean) {
        val callbacks = completionCallbacks.values.toList()
        completionCallbacks.clear()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        _isSpeaking.value = false
        if (invokeCallbacks) {
            callbacks.forEach { it.invoke() }
        }
    }

    fun shutdown() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        initialized = false
    }

    private fun applyLanguage(engine: TextToSpeech, text: String, language: String) {
        val locale = when (language.lowercase(Locale.ROOT).trim()) {
            "", "auto" -> {
                if (containsCjk(text)) Locale.SIMPLIFIED_CHINESE else Locale.getDefault()
            }
            "zh", "zh-cn", "zh_cn" -> Locale.SIMPLIFIED_CHINESE
            "zh-tw", "zh_tw" -> Locale.TRADITIONAL_CHINESE
            "en", "en-us" -> Locale.US
            "en-gb" -> Locale.UK
            else -> Locale.forLanguageTag(language)
        }
        val availability = engine.isLanguageAvailable(locale)
        if (availability >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = locale
        } else {
            engine.language = Locale.getDefault()
        }
    }

    private fun containsCjk(text: String): Boolean {
        var cjkCount = 0
        for (ch in text) {
            if (ch in '\u4E00'..'\u9FFF') {
                cjkCount++
                if (cjkCount >= 3) return true
            }
        }
        return false
    }

    private fun splitIntoChunks(text: String, maxLen: Int): List<String> {
        if (text.length <= maxLen) return listOf(text)
        val result = mutableListOf<String>()
        val sentences = text.split(Regex("(?<=[.!?。！？])\\s+"))
        val current = StringBuilder()
        for (sentence in sentences) {
            if (sentence.length > maxLen) {
                if (current.isNotEmpty()) {
                    result.add(current.toString().trim())
                    current.clear()
                }
                var idx = 0
                while (idx < sentence.length) {
                    val end = (idx + maxLen).coerceAtMost(sentence.length)
                    result.add(sentence.substring(idx, end).trim())
                    idx = end
                }
            } else if (current.length + sentence.length + 1 > maxLen) {
                result.add(current.toString().trim())
                current.clear()
                current.append(sentence)
            } else {
                if (current.isNotEmpty()) current.append(' ')
                current.append(sentence)
            }
        }
        if (current.isNotEmpty()) {
            result.add(current.toString().trim())
        }
        return result.filter { it.isNotBlank() }
    }

    companion object {
        private val CODE_BLOCK_REGEX = Regex("```[\\s\\S]*?```")
        private val INLINE_CODE_REGEX = Regex("`([^`]+)`")
        private val MD_LINK_REGEX = Regex("\\[([^\\]]+)]\\([^)]+\\)")
        private val RAW_URL_REGEX = Regex("https?://\\S+")
        private val HEADING_REGEX = Regex("(?m)^#{1,6}\\s*")
        private val BULLET_REGEX = Regex("(?m)^\\s*[-*+]\\s+")
        private val TABLE_SEP_REGEX = Regex("(?m)^\\s*\\|?[\\s:-]+\\|[\\s|:-]*$")
        private val EMPHASIS_REGEX = Regex("(\\*\\*|__|~~|\\*|_|>)")
        private val MULTI_SPACE_REGEX = Regex("\\s+")

        fun stripMarkdown(raw: String): String {
            return raw
                .replace(CODE_BLOCK_REGEX, " ")
                .replace(MD_LINK_REGEX, "$1")
                .replace(RAW_URL_REGEX, "")
                .replace(INLINE_CODE_REGEX, "$1")
                .replace(TABLE_SEP_REGEX, " ")
                .replace("|", ", ")
                .replace(HEADING_REGEX, "")
                .replace(BULLET_REGEX, "")
                .replace(EMPHASIS_REGEX, "")
                .replace(MULTI_SPACE_REGEX, " ")
                .trim()
        }
    }
}
