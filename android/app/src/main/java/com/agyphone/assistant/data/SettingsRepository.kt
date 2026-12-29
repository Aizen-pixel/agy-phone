package com.agyphone.assistant.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom

class SettingsRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _token = MutableStateFlow(loadOrCreateToken())
    val token: StateFlow<String> = _token.asStateFlow()

    private val _selectedModel = MutableStateFlow(
        prefs.getString(KEY_SELECTED_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL,
    )
    val selectedModel: StateFlow<String> = _selectedModel.asStateFlow()

    private val _bridgeHost = MutableStateFlow(
        prefs.getString(KEY_BRIDGE_HOST, DEFAULT_BRIDGE_HOST) ?: DEFAULT_BRIDGE_HOST,
    )
    val bridgeHost: StateFlow<String> = _bridgeHost.asStateFlow()

    private val _bridgePort = MutableStateFlow(prefs.getInt(KEY_BRIDGE_PORT, DEFAULT_BRIDGE_PORT))
    val bridgePort: StateFlow<Int> = _bridgePort.asStateFlow()

    private val _mcpPort = MutableStateFlow(prefs.getInt(KEY_MCP_PORT, DEFAULT_MCP_PORT))
    val mcpPort: StateFlow<Int> = _mcpPort.asStateFlow()

    private val _ttsEnabled = MutableStateFlow(prefs.getBoolean(KEY_TTS_ENABLED, true))
    val ttsEnabled: StateFlow<Boolean> = _ttsEnabled.asStateFlow()

    private val _handsFreeDefault = MutableStateFlow(prefs.getBoolean(KEY_HANDS_FREE_DEFAULT, false))
    val handsFreeDefault: StateFlow<Boolean> = _handsFreeDefault.asStateFlow()

    private val _voiceLanguage = MutableStateFlow(
        prefs.getString(KEY_VOICE_LANGUAGE, DEFAULT_VOICE_LANGUAGE) ?: DEFAULT_VOICE_LANGUAGE,
    )
    val voiceLanguage: StateFlow<String> = _voiceLanguage.asStateFlow()

    private val _voiceEngine = MutableStateFlow(
        prefs.getString(KEY_VOICE_ENGINE, DEFAULT_VOICE_ENGINE) ?: DEFAULT_VOICE_ENGINE,
    )
    val voiceEngine: StateFlow<String> = _voiceEngine.asStateFlow()

    private val _silenceTimeoutMs = MutableStateFlow(
        prefs.getLong(KEY_SILENCE_TIMEOUT_MS, DEFAULT_SILENCE_TIMEOUT_MS),
    )
    val silenceTimeoutMs: StateFlow<Long> = _silenceTimeoutMs.asStateFlow()

    private val _prootDistroName = MutableStateFlow(
        prefs.getString(KEY_PROOT_DISTRO, DEFAULT_PROOT_DISTRO) ?: DEFAULT_PROOT_DISTRO,
    )
    val prootDistroName: StateFlow<String> = _prootDistroName.asStateFlow()

    private val _snowEnabled = MutableStateFlow(prefs.getBoolean(KEY_SNOW_ENABLED, true))
    val snowEnabled: StateFlow<Boolean> = _snowEnabled.asStateFlow()

    private val _engineDownloadUrl = MutableStateFlow(
        prefs.getString(KEY_ENGINE_DOWNLOAD_URL, DEFAULT_ENGINE_URL) ?: DEFAULT_ENGINE_URL,
    )
    val engineDownloadUrl: StateFlow<String> = _engineDownloadUrl.asStateFlow()

    private val _themePreset = MutableStateFlow(
        prefs.getString(KEY_THEME_PRESET, DEFAULT_THEME_PRESET) ?: DEFAULT_THEME_PRESET,
    )
    val themePreset: StateFlow<String> = _themePreset.asStateFlow()

    private val _showThinking = MutableStateFlow(prefs.getBoolean(KEY_SHOW_THINKING, true))
    val showThinking: StateFlow<Boolean> = _showThinking.asStateFlow()

    private val _miniWidthDp = MutableStateFlow(prefs.getInt(KEY_MINI_WIDTH_DP, DEFAULT_MINI_WIDTH_DP))
    val miniWidthDp: StateFlow<Int> = _miniWidthDp.asStateFlow()

    private val _miniHeightDp = MutableStateFlow(prefs.getInt(KEY_MINI_HEIGHT_DP, DEFAULT_MINI_HEIGHT_DP))
    val miniHeightDp: StateFlow<Int> = _miniHeightDp.asStateFlow()

    private val _safetyGuardrailsEnabled = MutableStateFlow(
        prefs.getBoolean(KEY_SAFETY_GUARDRAILS, true),
    )
    val safetyGuardrailsEnabled: StateFlow<Boolean> = _safetyGuardrailsEnabled.asStateFlow()

    private val _activeBackend = MutableStateFlow(
        prefs.getString(KEY_ACTIVE_BACKEND, DEFAULT_BACKEND) ?: DEFAULT_BACKEND,
    )
    val activeBackend: StateFlow<String> = _activeBackend.asStateFlow()

    private val _cachedQuota5h = MutableStateFlow(prefs.getInt(KEY_CACHED_QUOTA_5H, -1))
    val cachedQuota5h: StateFlow<Int> = _cachedQuota5h.asStateFlow()

    private val _cachedQuotaWeekly = MutableStateFlow(prefs.getInt(KEY_CACHED_QUOTA_WEEKLY, -1))
    val cachedQuotaWeekly: StateFlow<Int> = _cachedQuotaWeekly.asStateFlow()

    fun setToken(value: String) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return
        prefs.edit().putString(KEY_TOKEN, trimmed).apply()
        _token.value = trimmed
    }

    fun regenerateToken(): String {
        val fresh = generateHexToken()
        setToken(fresh)
        return fresh
    }

    fun setSelectedModel(value: String) {
        val trimmed = value.trim()
        if (trimmed.isEmpty()) return
        prefs.edit().putString(KEY_SELECTED_MODEL, trimmed).apply()
        _selectedModel.value = trimmed
    }

    fun setBridgeHost(value: String) {
        val trimmed = value.trim().ifEmpty { DEFAULT_BRIDGE_HOST }
        prefs.edit().putString(KEY_BRIDGE_HOST, trimmed).apply()
        _bridgeHost.value = trimmed
    }

    fun setBridgePort(value: Int) {
        if (value !in 1..65535) return
        prefs.edit().putInt(KEY_BRIDGE_PORT, value).apply()
        _bridgePort.value = value
    }

    fun setMcpPort(value: Int) {
        if (value !in 1..65535) return
        prefs.edit().putInt(KEY_MCP_PORT, value).apply()
        _mcpPort.value = value
    }

    fun setTtsEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_TTS_ENABLED, value).apply()
        _ttsEnabled.value = value
    }

    fun setHandsFreeDefault(value: Boolean) {
        prefs.edit().putBoolean(KEY_HANDS_FREE_DEFAULT, value).apply()
        _handsFreeDefault.value = value
    }

    fun setVoiceLanguage(value: String) {
        val trimmed = value.trim().ifEmpty { DEFAULT_VOICE_LANGUAGE }
        prefs.edit().putString(KEY_VOICE_LANGUAGE, trimmed).apply()
        _voiceLanguage.value = trimmed
    }

    fun setVoiceEngine(value: String) {
        val normalized = if (value.trim().lowercase() == "google") "google" else "whisper"
        prefs.edit().putString(KEY_VOICE_ENGINE, normalized).apply()
        _voiceEngine.value = normalized
    }

    fun setSilenceTimeoutMs(value: Long) {
        val clamped = value.coerceIn(400L, 5000L)
        prefs.edit().putLong(KEY_SILENCE_TIMEOUT_MS, clamped).apply()
        _silenceTimeoutMs.value = clamped
    }

    fun setProotDistroName(value: String) {
        val trimmed = value.trim().ifEmpty { DEFAULT_PROOT_DISTRO }
        prefs.edit().putString(KEY_PROOT_DISTRO, trimmed).apply()
        _prootDistroName.value = trimmed
    }

    fun setSnowEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_SNOW_ENABLED, value).apply()
        _snowEnabled.value = value
    }

    fun setEngineDownloadUrl(value: String) {
        val trimmed = value.trim().ifEmpty { DEFAULT_ENGINE_URL }
        prefs.edit().putString(KEY_ENGINE_DOWNLOAD_URL, trimmed).apply()
        _engineDownloadUrl.value = trimmed
    }

    fun setThemePreset(value: String) {
        val normalized = when (value.trim().lowercase()) {
            "amoled", "oled", "pure-black" -> "amoled"
            "midnight", "blue" -> "midnight"
            "tokyo", "tokyo-night" -> "tokyo"
            else -> "carbon"
        }
        prefs.edit().putString(KEY_THEME_PRESET, normalized).apply()
        _themePreset.value = normalized
    }

    fun setShowThinking(value: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_THINKING, value).apply()
        _showThinking.value = value
    }

    fun setMiniSizeDp(widthDp: Int, heightDp: Int) {
        val w = widthDp.coerceIn(240, 600)
        val h = heightDp.coerceIn(220, 900)
        prefs.edit()
            .putInt(KEY_MINI_WIDTH_DP, w)
            .putInt(KEY_MINI_HEIGHT_DP, h)
            .apply()
        _miniWidthDp.value = w
        _miniHeightDp.value = h
    }

    fun setSafetyGuardrailsEnabled(value: Boolean) {
        prefs.edit().putBoolean(KEY_SAFETY_GUARDRAILS, value).apply()
        _safetyGuardrailsEnabled.value = value
    }

    fun setActiveBackend(value: String) {
        val normalized = when (value.trim().lowercase()) {
            "claude", "codex", "opencode" -> value.trim().lowercase()
            else -> DEFAULT_BACKEND
        }
        prefs.edit().putString(KEY_ACTIVE_BACKEND, normalized).apply()
        _activeBackend.value = normalized
    }

    fun setCachedQuotas(fiveHourPercent: Int?, weeklyPercent: Int?) {
        val ed = prefs.edit()
        if (fiveHourPercent != null) {
            val clamped = fiveHourPercent.coerceIn(0, 100)
            ed.putInt(KEY_CACHED_QUOTA_5H, clamped)
            _cachedQuota5h.value = clamped
        }
        if (weeklyPercent != null) {
            val clamped = weeklyPercent.coerceIn(0, 100)
            ed.putInt(KEY_CACHED_QUOTA_WEEKLY, clamped)
            _cachedQuotaWeekly.value = clamped
        }
        ed.apply()
    }

    private fun loadOrCreateToken(): String {
        val existing = prefs.getString(KEY_TOKEN, null)
        if (!existing.isNullOrBlank()) return existing
        val created = generateHexToken()
        prefs.edit().putString(KEY_TOKEN, created).apply()
        return created
    }

    private fun generateHexToken(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val PREFS_NAME = "agy_phone_settings"
        private const val KEY_TOKEN = "token"
        private const val KEY_SELECTED_MODEL = "selected_model"
        private const val KEY_BRIDGE_HOST = "bridge_host"
        private const val KEY_BRIDGE_PORT = "bridge_port"
        private const val KEY_MCP_PORT = "mcp_port"
        private const val KEY_TTS_ENABLED = "tts_enabled"
        private const val KEY_HANDS_FREE_DEFAULT = "hands_free_default"
        private const val KEY_VOICE_LANGUAGE = "voice_language"
        private const val KEY_VOICE_ENGINE = "voice_engine"
        private const val KEY_SILENCE_TIMEOUT_MS = "silence_timeout_ms"
        private const val KEY_PROOT_DISTRO = "proot_distro"
        private const val KEY_SNOW_ENABLED = "snow_enabled"
        private const val KEY_ENGINE_DOWNLOAD_URL = "engine_download_url"
        private const val KEY_THEME_PRESET = "theme_preset"
        private const val KEY_SHOW_THINKING = "show_thinking"
        private const val KEY_MINI_WIDTH_DP = "mini_width_dp"
        private const val KEY_MINI_HEIGHT_DP = "mini_height_dp"
        private const val KEY_SAFETY_GUARDRAILS = "safety_guardrails"
        private const val KEY_ACTIVE_BACKEND = "active_backend"
        private const val KEY_CACHED_QUOTA_5H = "cached_quota_5h"
        private const val KEY_CACHED_QUOTA_WEEKLY = "cached_quota_weekly"

        const val DEFAULT_BACKEND = "agy"

        const val DEFAULT_THEME_PRESET = "carbon"
        const val DEFAULT_MINI_WIDTH_DP = 340
        const val DEFAULT_MINI_HEIGHT_DP = 450

        const val DEFAULT_MODEL = "gemini-4-neon-high"
        const val DEFAULT_BRIDGE_HOST = "127.0.0.1"
        const val DEFAULT_BRIDGE_PORT = 8765
        const val DEFAULT_MCP_PORT = 8766
        const val DEFAULT_VOICE_LANGUAGE = "auto"
        const val DEFAULT_VOICE_ENGINE = "whisper"
        const val DEFAULT_SILENCE_TIMEOUT_MS = 1200L
        const val DEFAULT_PROOT_DISTRO = "debian"
        const val DEFAULT_ENGINE_URL =
            "https://github.com/Aizen-pixel/agy-phone/releases/latest/download/agy-engine-arm64.tar.gz"
    }
}
