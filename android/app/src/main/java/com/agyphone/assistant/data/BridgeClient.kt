package com.agyphone.assistant.data

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class BridgeClient(
    private val settings: SettingsRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val _connectionState = MutableStateFlow(ConnectionState.DISCONNECTED)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _health = MutableStateFlow<BridgeHealth?>(null)
    val health: StateFlow<BridgeHealth?> = _health.asStateFlow()

    private val _models = MutableStateFlow<List<ModelOption>>(DEFAULT_MODELS)
    val models: StateFlow<List<ModelOption>> = _models.asStateFlow()

    private val _conversations = MutableStateFlow<List<ConversationSummary>>(emptyList())
    val conversations: StateFlow<List<ConversationSummary>> = _conversations.asStateFlow()

    private val _currentConversationId = MutableStateFlow<String?>(null)
    val currentConversationId: StateFlow<String?> = _currentConversationId.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _activeToolName = MutableStateFlow<String?>(null)
    val activeToolName: StateFlow<String?> = _activeToolName.asStateFlow()

    private val _lastCompletedReply = MutableSharedFlow<Pair<String, String>>(extraBufferCapacity = 16)
    val lastCompletedReply: SharedFlow<Pair<String, String>> = _lastCompletedReply.asSharedFlow()

    private val _errors = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val errors: SharedFlow<String> = _errors.asSharedFlow()

    @Volatile
    private var webSocket: WebSocket? = null
    private val shouldReconnect = AtomicBoolean(false)
    private var reconnectJob: Job? = null
    @Volatile
    private var reconnectAttempt = 0

    private fun baseHttpUrl(): String =
        "http://${settings.bridgeHost.value}:${settings.bridgePort.value}"

    private fun baseWsUrl(): String {
        val encodedToken = URLEncoder.encode(settings.token.value, "UTF-8")
        return "ws://${settings.bridgeHost.value}:${settings.bridgePort.value}/ws?token=$encodedToken"
    }

    private fun authedRequestBuilder(path: String): Request.Builder {
        return Request.Builder()
            .url("${baseHttpUrl()}$path")
            .header("Authorization", "Bearer ${settings.token.value}")
    }

    fun connect() {
        shouldReconnect.set(true)
        if (_connectionState.value == ConnectionState.CONNECTED ||
            _connectionState.value == ConnectionState.CONNECTING
        ) {
            return
        }
        reconnectJob?.cancel()
        openWebSocket()
    }

    fun disconnect() {
        shouldReconnect.set(false)
        reconnectJob?.cancel()
        reconnectJob = null
        reconnectAttempt = 0
        try {
            webSocket?.close(1000, "Client disconnect")
        } catch (_: Exception) {
        }
        webSocket = null
        _connectionState.value = ConnectionState.DISCONNECTED
        _isBusy.value = false
        _activeToolName.value = null
    }

    private fun openWebSocket() {
        if (!shouldReconnect.get()) return
        _connectionState.value = ConnectionState.CONNECTING
        val request = Request.Builder()
            .url(baseWsUrl())
            .header("Authorization", "Bearer ${settings.token.value}")
            .build()

        val ws = httpClient.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    if (this@BridgeClient.webSocket !== webSocket) return
                    reconnectAttempt = 0
                    _connectionState.value = ConnectionState.CONNECTED
                    refreshHealth()
                    refreshModels()
                    refreshConversations()
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    if (this@BridgeClient.webSocket !== webSocket) return
                    handleWsEvent(text)
                }

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(1000, null)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    if (this@BridgeClient.webSocket !== webSocket) return
                    this@BridgeClient.webSocket = null
                    _connectionState.value = ConnectionState.DISCONNECTED
                    _isBusy.value = false
                    _activeToolName.value = null
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    if (this@BridgeClient.webSocket !== webSocket) return
                    Log.w(TAG, "WebSocket failure: ${t.message}")
                    this@BridgeClient.webSocket = null
                    _connectionState.value = ConnectionState.DISCONNECTED
                    _isBusy.value = false
                    _activeToolName.value = null
                    scheduleReconnect()
                }
            },
        )
        webSocket = ws
    }

    private fun scheduleReconnect() {
        if (!shouldReconnect.get()) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            val attempt = reconnectAttempt++
            val backoffMs = (1000L * (1L shl attempt.coerceAtMost(4))).coerceAtMost(15_000L)
            delay(backoffMs)
            if (isActive && shouldReconnect.get()) {
                openWebSocket()
            }
        }
    }

    fun refreshHealth() {
        scope.launch {
            try {
                val request = Request.Builder()
                    .url("${baseHttpUrl()}/health")
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful && body.isNotBlank()) {
                        val obj = json.parseToJsonElement(body).jsonObject
                        _health.value = BridgeHealth(
                            ok = obj["ok"]?.jsonPrimitive?.booleanOrNull == true,
                            agyVersion = obj["agy"]?.jsonPrimitive?.contentOrNull,
                            whisperUp = obj["whisper"]?.jsonPrimitive?.contentOrNull == "up",
                            phoneMcpUp = obj["phoneMcp"]?.jsonPrimitive?.contentOrNull == "up",
                        )
                    } else {
                        _health.value = BridgeHealth(
                            ok = false,
                            agyVersion = null,
                            whisperUp = false,
                            phoneMcpUp = false,
                        )
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "refreshHealth failed: ${e.message}")
                _health.value = BridgeHealth(
                    ok = false,
                    agyVersion = null,
                    whisperUp = false,
                    phoneMcpUp = false,
                )
            }
        }
    }

    fun refreshModels() {
        scope.launch {
            try {
                val request = authedRequestBuilder("/models").get().build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful || body.isBlank()) return@use
                    val obj = json.parseToJsonElement(body).jsonObject
                    val list = obj["models"]?.jsonArray?.mapNotNull { el ->
                        val m = el.jsonObject
                        val id = m["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val label = m["label"]?.jsonPrimitive?.contentOrNull ?: id
                        ModelOption(id = id, label = label)
                    }.orEmpty()
                    if (list.isNotEmpty()) {
                        _models.value = list
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "refreshModels failed: ${e.message}")
            }
        }
    }

    fun refreshConversations() {
        scope.launch {
            try {
                val request = authedRequestBuilder("/conversations").get().build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful || body.isBlank()) return@use
                    val obj = json.parseToJsonElement(body).jsonObject
                    val list = obj["conversations"]?.jsonArray?.mapNotNull { el ->
                        parseConversation(el.jsonObject)
                    }.orEmpty().sortedByDescending { it.updatedAt }
                    _conversations.value = list
                    val current = _currentConversationId.value
                    if (current == null && list.isNotEmpty()) {
                        selectConversation(list.first().id)
                    } else if (current != null && list.none { it.id == current }) {
                        _currentConversationId.value = list.firstOrNull()?.id
                        if (_currentConversationId.value != null) {
                            loadMessages(_currentConversationId.value!!)
                        } else {
                            _messages.value = emptyList()
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "refreshConversations failed: ${e.message}")
            }
        }
    }

    fun createConversation(title: String? = null) {
        scope.launch {
            val created = createConversationSync(title)
            if (created != null) {
                _conversations.update { listOf(created) + it.filterNot { c -> c.id == created.id } }
                _currentConversationId.value = created.id
                _messages.value = emptyList()
            }
        }
    }

    private suspend fun createConversationSync(title: String? = null): ConversationSummary? =
        withContext(Dispatchers.IO) {
            try {
                val payload = buildJsonObject {
                    if (!title.isNullOrBlank()) put("title", title)
                    put("model", settings.selectedModel.value)
                }.toString()
                val request = authedRequestBuilder("/conversations")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful || body.isBlank()) {
                        _errors.tryEmit("Failed to create conversation (HTTP ${response.code})")
                        return@withContext null
                    }
                    val obj = json.parseToJsonElement(body).jsonObject
                    val convObj = obj["conversation"]?.jsonObject ?: obj
                    parseConversation(convObj)
                }
            } catch (e: Exception) {
                Log.e(TAG, "createConversationSync failed", e)
                _errors.tryEmit("Bridge unreachable: ${e.message}")
                null
            }
        }

    fun selectConversation(id: String) {
        _currentConversationId.value = id
        scope.launch {
            loadMessages(id)
        }
    }

    private suspend fun loadMessages(conversationId: String) = withContext(Dispatchers.IO) {
        try {
            val encodedId = URLEncoder.encode(conversationId, "UTF-8")
            val request = authedRequestBuilder("/conversations/$encodedId/messages").get().build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful || body.isBlank()) return@use
                val obj = json.parseToJsonElement(body).jsonObject
                val parsed = obj["messages"]?.jsonArray?.mapNotNull { el ->
                    val m = el.jsonObject
                    val id = m["id"]?.jsonPrimitive?.contentOrNull ?: UUID.randomUUID().toString()
                    val role = m["role"]?.jsonPrimitive?.contentOrNull ?: "assistant"
                    val text = m["text"]?.jsonPrimitive?.contentOrNull ?: ""
                    val timestamp = m["timestamp"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
                    val tools = m["tools"]?.jsonArray?.mapIndexedNotNull { idx, toolEl ->
                        val t = toolEl.jsonObject
                        val name = t["name"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null
                        ToolActivity(
                            stepIndex = t["stepIndex"]?.jsonPrimitive?.intOrNull ?: idx,
                            name = name,
                            state = t["state"]?.jsonPrimitive?.contentOrNull ?: "DONE",
                            params = t["params"]?.jsonPrimitive?.contentOrNull ?: "",
                            output = t["output"]?.jsonPrimitive?.contentOrNull ?: "",
                        )
                    }.orEmpty()
                    ChatMessage(
                        id = id,
                        role = role,
                        text = text,
                        tools = tools,
                        timestamp = timestamp,
                        isStreaming = false,
                    )
                }.orEmpty()
                if (_currentConversationId.value == conversationId) {
                    _messages.value = parsed
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "loadMessages($conversationId) failed: ${e.message}")
        }
    }

    fun deleteConversation(id: String) {
        scope.launch {
            try {
                val encodedId = URLEncoder.encode(id, "UTF-8")
                val request = authedRequestBuilder("/conversations/$encodedId").delete().build()
                httpClient.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val remaining = _conversations.value.filterNot { it.id == id }
                        _conversations.value = remaining
                        if (_currentConversationId.value == id) {
                            val next = remaining.firstOrNull()?.id
                            _currentConversationId.value = next
                            if (next != null) {
                                loadMessages(next)
                            } else {
                                _messages.value = emptyList()
                            }
                        }
                    } else {
                        _errors.tryEmit("Failed to delete conversation (HTTP ${response.code})")
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "deleteConversation failed", e)
                _errors.tryEmit("Delete failed: ${e.message}")
            }
        }
    }

    fun sendMessage(text: String, voiceMode: Boolean = false) {
        sendTurnInternal(type = "send_message", text = text, voiceMode = voiceMode)
    }

    fun steer(text: String, voiceMode: Boolean = false) {
        sendTurnInternal(type = "steer", text = text, voiceMode = voiceMode)
    }

    private fun sendTurnInternal(type: String, text: String, voiceMode: Boolean) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        scope.launch {
            var convId = _currentConversationId.value
            if (convId == null) {
                val created = createConversationSync(trimmed.take(40))
                if (created == null) return@launch
                _conversations.update { listOf(created) + it.filterNot { c -> c.id == created.id } }
                _currentConversationId.value = created.id
                convId = created.id
            }

            val userMsg = ChatMessage(
                id = "local-${UUID.randomUUID()}",
                role = "user",
                text = trimmed,
                timestamp = System.currentTimeMillis(),
                isStreaming = false,
            )
            _messages.update { it + userMsg }

            val payload = buildJsonObject {
                put("type", type)
                put("conversationId", convId)
                put("text", trimmed)
                put("model", settings.selectedModel.value)
                put("voiceMode", voiceMode)
            }.toString()

            val sent = webSocket?.send(payload) == true
            if (!sent) {
                _errors.tryEmit("Bridge WebSocket is not connected")
                connect()
            } else {
                _isBusy.value = true
            }
        }
    }

    fun stopCurrentTurn() {
        val convId = _currentConversationId.value ?: return
        val payload = buildJsonObject {
            put("type", "stop")
            put("conversationId", convId)
        }.toString()
        webSocket?.send(payload)
        _isBusy.value = false
        _activeToolName.value = null
    }

    fun setModel(modelId: String) {
        settings.setSelectedModel(modelId)
        val convId = _currentConversationId.value ?: return
        val payload = buildJsonObject {
            put("type", "set_model")
            put("conversationId", convId)
            put("model", modelId)
        }.toString()
        webSocket?.send(payload)
    }

    suspend fun transcribeWav(
        wavBytes: ByteArray,
        language: String = "auto",
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedLang = URLEncoder.encode(language.ifBlank { "auto" }, "UTF-8")
            val request = authedRequestBuilder("/transcribe?language=$encodedLang")
                .post(wavBytes.toRequestBody(WAV_MEDIA_TYPE))
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Transcription failed (HTTP ${response.code}): $body")
                }
                val obj = json.parseToJsonElement(body).jsonObject
                obj["text"]?.jsonPrimitive?.contentOrNull?.trim() ?: ""
            }
        }
    }

    suspend fun registerPhoneMcp(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val mcpUrl = "http://127.0.0.1:${settings.mcpPort.value}/mcp"
            val payload = buildJsonObject {
                put("mcpUrl", mcpUrl)
                put("token", settings.token.value)
            }.toString()
            val request = authedRequestBuilder("/mcp/register")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("MCP registration failed (HTTP ${response.code}): $body")
                }
            }
            refreshHealth()
        }
    }

    private fun handleWsEvent(raw: String) {
        val obj = try {
            json.parseToJsonElement(raw).jsonObject
        } catch (e: Exception) {
            Log.w(TAG, "Malformed WS JSON: ${e.message}")
            return
        }

        val type = obj["type"]?.jsonPrimitive?.contentOrNull ?: return
        val convId = obj["conversationId"]?.jsonPrimitive?.contentOrNull
        val isCurrentConv = convId == null || convId == _currentConversationId.value

        when (type) {
            "turn_start" -> {
                _isBusy.value = true
                if (!isCurrentConv) return
                val messageId = obj["messageId"]?.jsonPrimitive?.contentOrNull
                    ?: UUID.randomUUID().toString()
                _messages.update { list ->
                    if (list.any { it.id == messageId }) {
                        list
                    } else {
                        list + ChatMessage(
                            id = messageId,
                            role = "assistant",
                            text = "",
                            tools = emptyList(),
                            timestamp = System.currentTimeMillis(),
                            isStreaming = true,
                        )
                    }
                }
            }

            "text_delta" -> {
                if (!isCurrentConv) return
                val messageId = obj["messageId"]?.jsonPrimitive?.contentOrNull ?: return
                val delta = obj["delta"]?.jsonPrimitive?.contentOrNull ?: return
                _messages.update { list ->
                    val idx = list.indexOfFirst { it.id == messageId }
                    if (idx >= 0) {
                        val existing = list[idx]
                        list.toMutableList().apply {
                            this[idx] = existing.copy(
                                text = existing.text + delta,
                                isStreaming = true,
                            )
                        }
                    } else {
                        list + ChatMessage(
                            id = messageId,
                            role = "assistant",
                            text = delta,
                            isStreaming = true,
                        )
                    }
                }
            }

            "tool_update" -> {
                val stepIndex = obj["stepIndex"]?.jsonPrimitive?.intOrNull ?: 0
                val toolName = obj["toolName"]?.jsonPrimitive?.contentOrNull ?: "tool"
                val state = obj["state"]?.jsonPrimitive?.contentOrNull ?: "ACTIVE"
                val params = obj["params"]?.jsonPrimitive?.contentOrNull ?: ""
                val output = obj["output"]?.jsonPrimitive?.contentOrNull ?: ""

                if (state == "ACTIVE") {
                    _activeToolName.value = toolName
                } else if (_activeToolName.value == toolName) {
                    _activeToolName.value = null
                }

                if (!isCurrentConv) return
                val messageId = obj["messageId"]?.jsonPrimitive?.contentOrNull ?: return
                val activity = ToolActivity(
                    stepIndex = stepIndex,
                    name = toolName,
                    state = state,
                    params = params,
                    output = output,
                )
                _messages.update { list ->
                    val idx = list.indexOfFirst { it.id == messageId }
                    if (idx >= 0) {
                        val existing = list[idx]
                        val updatedTools = existing.tools.toMutableList()
                        val toolIdx = updatedTools.indexOfFirst { it.stepIndex == stepIndex && it.name == toolName }
                        if (toolIdx >= 0) {
                            updatedTools[toolIdx] = activity
                        } else {
                            updatedTools.add(activity)
                        }
                        list.toMutableList().apply {
                            this[idx] = existing.copy(tools = updatedTools)
                        }
                    } else {
                        list + ChatMessage(
                            id = messageId,
                            role = "assistant",
                            text = "",
                            tools = listOf(activity),
                            isStreaming = true,
                        )
                    }
                }
            }

            "turn_done" -> {
                _isBusy.value = false
                _activeToolName.value = null
                val messageId = obj["messageId"]?.jsonPrimitive?.contentOrNull ?: ""
                val finalText = obj["text"]?.jsonPrimitive?.contentOrNull ?: ""
                val status = obj["status"]?.jsonPrimitive?.contentOrNull ?: "SUCCESS"
                val errorMsg = obj["error"]?.jsonPrimitive?.contentOrNull

                if (isCurrentConv && messageId.isNotEmpty()) {
                    _messages.update { list ->
                        val idx = list.indexOfFirst { it.id == messageId }
                        if (idx >= 0) {
                            val existing = list[idx]
                            val resolvedText = finalText.ifEmpty { existing.text }
                            list.toMutableList().apply {
                                this[idx] = existing.copy(
                                    text = resolvedText,
                                    isStreaming = false,
                                )
                            }
                        } else if (finalText.isNotEmpty()) {
                            list + ChatMessage(
                                id = messageId,
                                role = "assistant",
                                text = finalText,
                                isStreaming = false,
                            )
                        } else {
                            list
                        }
                    }
                }

                if (status == "SUCCESS") {
                    val replyText = finalText.ifEmpty {
                        _messages.value.firstOrNull { it.id == messageId }?.text.orEmpty()
                    }
                    if (replyText.isNotBlank()) {
                        _lastCompletedReply.tryEmit(messageId to replyText)
                    }
                } else if (status == "ERROR" && !errorMsg.isNullOrBlank()) {
                    _errors.tryEmit(errorMsg)
                }

                refreshConversations()
            }

            "status" -> {
                _isBusy.value = obj["busy"]?.jsonPrimitive?.booleanOrNull == true
                _activeToolName.value = obj["activeTool"]?.jsonPrimitive?.contentOrNull
            }

            "error" -> {
                _isBusy.value = false
                _activeToolName.value = null
                val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: "Unknown bridge error"
                _errors.tryEmit(msg)
            }
        }
    }

    private fun parseConversation(obj: JsonObject): ConversationSummary? {
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        return ConversationSummary(
            id = id,
            agyConversationId = obj["agyConversationId"]?.jsonPrimitive?.contentOrNull,
            title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "New Chat",
            model = obj["model"]?.jsonPrimitive?.contentOrNull ?: settings.selectedModel.value,
            updatedAt = obj["updatedAt"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
            messageCount = obj["messageCount"]?.jsonPrimitive?.intOrNull ?: 0,
        )
    }

    companion object {
        private const val TAG = "BridgeClient"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val WAV_MEDIA_TYPE = "audio/wav".toMediaType()

        private val DEFAULT_MODELS = listOf(
            ModelOption("gemini-4-neon-high", "Gemini Neon (High)"),
            ModelOption("gemini-4-neon-low", "Gemini Neon (Low)"),
            ModelOption("gemini-4-helium", "Gemini Helium"),
            ModelOption("gemini-4-carbon", "Gemini Carbon"),
        )
    }
}
