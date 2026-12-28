package com.agyphone.assistant.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import android.util.LruCache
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
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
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

    private val _turnStartedAtMs = MutableStateFlow(0L)
    val turnStartedAtMs: StateFlow<Long> = _turnStartedAtMs.asStateFlow()

    private val imageByteCache = LruCache<String, ByteArray>(24)

    private val _permissionMode = MutableStateFlow("turbo")
    val permissionMode: StateFlow<String> = _permissionMode.asStateFlow()

    private val _conversationUsage = MutableStateFlow(ConversationUsage())
    val conversationUsage: StateFlow<ConversationUsage> = _conversationUsage.asStateFlow()

    private val _usageSnapshot = MutableStateFlow<UsageSnapshot?>(null)
    val usageSnapshot: StateFlow<UsageSnapshot?> = _usageSnapshot.asStateFlow()

    private val _isLoadingUsage = MutableStateFlow(false)
    val isLoadingUsage: StateFlow<Boolean> = _isLoadingUsage.asStateFlow()

    private val _authStatus = MutableStateFlow(AuthStatus())
    val authStatus: StateFlow<AuthStatus> = _authStatus.asStateFlow()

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
        reconnectAttempt = 0
        if (_connectionState.value == ConnectionState.CONNECTED ||
            _connectionState.value == ConnectionState.CONNECTING
        ) {
            return
        }
        reconnectJob?.cancel()
        openWebSocket()
    }

    fun pollUntilConnected(attempts: Int = 12, intervalMs: Long = 1000L) {
        scope.launch {
            repeat(attempts) {
                if (_connectionState.value == ConnectionState.CONNECTED) {
                    refreshHealth()
                    return@launch
                }
                connect()
                refreshHealth()
                delay(intervalMs)
            }
        }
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
                    refreshAuthStatus()
                    refreshModels()
                    refreshPermissions()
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

    fun refreshAuthStatus() {
        scope.launch {
            try {
                val request = authedRequestBuilder("/auth/status").get().build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful || body.isBlank()) return@use
                    val obj = json.parseToJsonElement(body).jsonObject
                    _authStatus.value = parseAuthStatus(obj)
                }
            } catch (e: Exception) {
                Log.w(TAG, "refreshAuthStatus failed: ${e.message}")
            }
        }
    }

    suspend fun startAntigravityLogin(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val request = authedRequestBuilder("/auth/login/start")
                .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = runCatching {
                        json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull
                    }.getOrNull()
                    error(errMsg ?: "Failed to start sign-in (HTTP ${response.code})")
                }
                val obj = json.parseToJsonElement(body).jsonObject
                val url = obj["authUrl"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (url.isEmpty()) error("Bridge did not return a sign-in URL")
                _authStatus.update { it.copy(pendingAuthUrl = url, checked = true) }
                url
            }
        }
    }

    suspend fun completeAntigravityLogin(code: String): Result<AuthStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = code.trim()
            if (cleaned.isEmpty()) error("Paste the authorization code first")
            val payload = buildJsonObject { put("code", cleaned) }.toString()
            val request = authedRequestBuilder("/auth/login/complete")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (!response.isSuccessful) {
                    val errMsg = obj?.get("error")?.jsonPrimitive?.contentOrNull
                    error(errMsg ?: "Sign-in failed (HTTP ${response.code})")
                }
                val parsed = if (obj != null) parseAuthStatus(obj) else AuthStatus(signedIn = true, checked = true)
                _authStatus.value = parsed
                refreshHealth()
                refreshModels()
                refreshConversations()
                refreshUsage(forceRefresh = true)
                parsed
            }
        }
    }

    suspend fun logoutAntigravity(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val request = authedRequestBuilder("/auth/logout")
                .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Sign out failed (HTTP ${response.code})")
                }
            }
            _authStatus.value = AuthStatus(signedIn = false, account = null, message = "Signed out", checked = true)
        }
    }

    fun refreshPermissions() {
        scope.launch {
            try {
                val request = authedRequestBuilder("/permissions").get().build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful || body.isBlank()) return@use
                    val obj = json.parseToJsonElement(body).jsonObject
                    val mode = obj["mode"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                    if (mode.isNotEmpty()) {
                        _permissionMode.value = mode
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "refreshPermissions failed: ${e.message}")
            }
        }
    }

    fun setPermissionMode(mode: String) {
        val cleaned = mode.trim().lowercase()
        if (cleaned.isEmpty()) return
        val previous = _permissionMode.value
        _permissionMode.value = cleaned
        scope.launch {
            try {
                val payload = buildJsonObject { put("mode", cleaned) }.toString()
                val request = authedRequestBuilder("/permissions")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (response.isSuccessful && body.isNotBlank()) {
                        val obj = json.parseToJsonElement(body).jsonObject
                        val saved = obj["mode"]?.jsonPrimitive?.contentOrNull ?: cleaned
                        _permissionMode.value = saved
                    } else {
                        _permissionMode.value = previous
                        _errors.tryEmit("Failed to update permission mode (HTTP ${response.code})")
                    }
                }
            } catch (e: Exception) {
                _permissionMode.value = previous
                _errors.tryEmit("Permission update failed: ${e.message}")
            }
        }
    }

    fun refreshUsage(forceRefresh: Boolean = false) {
        scope.launch {
            _isLoadingUsage.value = true
            try {
                val params = buildList {
                    val convId = _currentConversationId.value
                    if (!convId.isNullOrBlank()) {
                        add("conversationId=${URLEncoder.encode(convId, "UTF-8")}")
                    }
                    if (forceRefresh) {
                        add("refresh=1")
                    }
                }
                val qs = if (params.isEmpty()) "" else "?${params.joinToString("&")}"
                val requestedConvId = _currentConversationId.value
                val request = authedRequestBuilder("/usage$qs").get().build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful || body.isBlank()) return@use
                    val obj = json.parseToJsonElement(body).jsonObject
                    val quotas = obj["quotas"]?.jsonArray?.mapNotNull { el ->
                        val q = el.jsonObject
                        val group = q["group"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val metric = q["metric"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        val pct = q["percentRemaining"]?.jsonPrimitive?.intOrNull ?: return@mapNotNull null
                        val resetAt = q["resetAt"]?.jsonPrimitive?.contentOrNull ?: ""
                        QuotaBucket(group = group, metric = metric, percentRemaining = pct, resetAt = resetAt)
                    }.orEmpty()
                    val perm = obj["permissionMode"]?.jsonPrimitive?.contentOrNull ?: _permissionMode.value
                    val convUsage = obj["conversationUsage"]?.jsonObject?.let(::parseUsage) ?: ConversationUsage()
                    val totalsObj = obj["totals"]?.jsonObject
                    _permissionMode.value = perm
                    if (requestedConvId != null && requestedConvId == _currentConversationId.value) {
                        _conversationUsage.value = convUsage
                    }
                    _usageSnapshot.value = UsageSnapshot(
                        quotas = quotas,
                        permissionMode = perm,
                        conversationUsage = convUsage,
                        totalConversations = totalsObj?.get("conversations")?.jsonPrimitive?.intOrNull ?: _conversations.value.size,
                        totalMessages = totalsObj?.get("messages")?.jsonPrimitive?.intOrNull ?: 0,
                        totalTokens = totalsObj?.get("totalTokens")?.jsonPrimitive?.longOrNull ?: 0L,
                        totalToolCalls = totalsObj?.get("toolCalls")?.jsonPrimitive?.intOrNull ?: 0,
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "refreshUsage failed: ${e.message}")
            } finally {
                _isLoadingUsage.value = false
            }
        }
    }

    suspend fun compactCurrentConversation(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val convId = _currentConversationId.value ?: error("No active conversation")
            val encodedId = URLEncoder.encode(convId, "UTF-8")
            val request = authedRequestBuilder("/conversations/$encodedId/compact")
                .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    error("Compact failed (HTTP ${response.code}): $body")
                }
                val obj = json.parseToJsonElement(body).jsonObject
                refreshUsage(forceRefresh = false)
                obj["output"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Conversation compacted." }
                    ?: "Conversation compacted."
            }
        }
    }

    suspend fun fetchRemoteImageBytes(remotePath: String): ByteArray? = withContext(Dispatchers.IO) {
        val key = remotePath.trim()
        if (key.isEmpty()) return@withContext null
        imageByteCache.get(key)?.let { return@withContext it }
        try {
            val encoded = URLEncoder.encode(key, "UTF-8")
            val request = authedRequestBuilder("/files?path=$encoded").get().build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bytes = response.body?.bytes() ?: return@withContext null
                if (bytes.isEmpty()) return@withContext null
                if (bytes.size <= 8 * 1024 * 1024) {
                    imageByteCache.put(key, bytes)
                }
                bytes
            }
        } catch (e: Exception) {
            Log.w(TAG, "fetchRemoteImageBytes($key) failed: ${e.message}")
            null
        }
    }

    suspend fun uploadAttachment(context: Context, uri: Uri): Result<ChatAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() }
                    ?: "application/octet-stream"
                var fileName = "attachment"
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { fileName = it }
                        }
                    }
                }
                if (fileName == "attachment") {
                    uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }?.let { fileName = it }
                }
                val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Could not read selected file")
                if (bytes.isEmpty()) error("Selected file is empty")
                if (bytes.size > 20 * 1024 * 1024) error("File exceeds 20 MB limit")

                val encName = URLEncoder.encode(fileName, "UTF-8")
                val encMime = URLEncoder.encode(mime, "UTF-8")
                val mediaType = mime.toMediaType()
                val request = authedRequestBuilder("/upload?name=$encName&mime=$encMime")
                    .post(bytes.toRequestBody(mediaType))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val body = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        error("Upload failed (HTTP ${response.code}): $body")
                    }
                    val obj = json.parseToJsonElement(body).jsonObject
                    ChatAttachment(
                        id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "",
                        path = obj["path"]?.jsonPrimitive?.contentOrNull ?: error("Missing uploaded path"),
                        name = obj["name"]?.jsonPrimitive?.contentOrNull ?: fileName,
                        mime = obj["mime"]?.jsonPrimitive?.contentOrNull ?: mime,
                        size = obj["size"]?.jsonPrimitive?.longOrNull ?: bytes.size.toLong(),
                        isImage = obj["isImage"]?.jsonPrimitive?.booleanOrNull == true || mime.startsWith("image/"),
                        localUri = uri.toString(),
                    )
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
                _conversationUsage.value = ConversationUsage(
                    contextLimit = if (settings.selectedModel.value.contains("claude", ignoreCase = true)) 200_000L else 1_000_000L
                )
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
            refreshUsage(forceRefresh = false)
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
                            durationSeconds = t["durationSeconds"]?.jsonPrimitive?.doubleOrNull,
                        )
                    }.orEmpty()
                    val attachments = m["attachments"]?.jsonArray?.mapNotNull { attEl ->
                        val a = attEl.jsonObject
                        val path = a["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        ChatAttachment(
                            id = a["id"]?.jsonPrimitive?.contentOrNull ?: "",
                            path = path,
                            name = a["name"]?.jsonPrimitive?.contentOrNull ?: path.substringAfterLast('/'),
                            mime = a["mime"]?.jsonPrimitive?.contentOrNull ?: "application/octet-stream",
                            size = a["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                            isImage = a["isImage"]?.jsonPrimitive?.booleanOrNull == true,
                        )
                    }.orEmpty()
                    val durationSeconds = m["durationSeconds"]?.jsonPrimitive?.doubleOrNull
                    ChatMessage(
                        id = id,
                        role = role,
                        text = text,
                        tools = tools,
                        attachments = attachments,
                        durationSeconds = durationSeconds,
                        timestamp = timestamp,
                        isStreaming = false,
                    )
                }.orEmpty()
                if (_currentConversationId.value == conversationId) {
                    _messages.value = parsed
                    obj["usage"]?.jsonObject?.let { usageObj ->
                        _conversationUsage.value = parseUsage(usageObj)
                    }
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

    fun sendMessage(
        text: String,
        voiceMode: Boolean = false,
        attachments: List<ChatAttachment> = emptyList(),
    ) {
        sendTurnInternal(type = "send_message", text = text, voiceMode = voiceMode, attachments = attachments)
    }

    fun steer(
        text: String,
        voiceMode: Boolean = false,
        attachments: List<ChatAttachment> = emptyList(),
    ) {
        sendTurnInternal(type = "steer", text = text, voiceMode = voiceMode, attachments = attachments)
    }

    private fun sendTurnInternal(
        type: String,
        text: String,
        voiceMode: Boolean,
        attachments: List<ChatAttachment>,
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() && attachments.isEmpty()) return

        scope.launch {
            var convId = _currentConversationId.value
            if (convId == null) {
                val titleHint = trimmed.ifEmpty { attachments.firstOrNull()?.name ?: "Attachment" }.take(40)
                val created = createConversationSync(titleHint)
                if (created == null) return@launch
                _conversations.update { listOf(created) + it.filterNot { c -> c.id == created.id } }
                _currentConversationId.value = created.id
                convId = created.id
            }

            val userMsg = ChatMessage(
                id = "local-${UUID.randomUUID()}",
                role = "user",
                text = trimmed,
                attachments = attachments,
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
                if (attachments.isNotEmpty()) {
                    putJsonArray("attachments") {
                        attachments.forEach { att ->
                            addJsonObject {
                                put("id", att.id)
                                put("path", att.path)
                                put("name", att.name)
                                put("mime", att.mime)
                                put("size", att.size)
                                put("isImage", att.isImage)
                            }
                        }
                    }
                }
            }.toString()

            val sent = webSocket?.send(payload) == true
            if (!sent) {
                _errors.tryEmit("Bridge WebSocket is not connected")
                connect()
            } else {
                _isBusy.value = true
                _turnStartedAtMs.value = System.currentTimeMillis()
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
        _turnStartedAtMs.value = 0L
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
                if (_turnStartedAtMs.value == 0L) {
                    _turnStartedAtMs.value = System.currentTimeMillis()
                }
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

            "thinking_update" -> {
                if (!isCurrentConv) return
                val messageId = obj["messageId"]?.jsonPrimitive?.contentOrNull ?: return
                val summary = obj["text"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (summary.isEmpty()) return
                _messages.update { list ->
                    val idx = list.indexOfFirst { it.id == messageId }
                    if (idx >= 0) {
                        val existing = list[idx]
                        list.toMutableList().apply {
                            this[idx] = existing.copy(thinkingSummary = summary)
                        }
                    } else {
                        list + ChatMessage(
                            id = messageId,
                            role = "assistant",
                            text = "",
                            thinkingSummary = summary,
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
                val durationSeconds = obj["durationSeconds"]?.jsonPrimitive?.doubleOrNull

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
                    durationSeconds = durationSeconds,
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
                _turnStartedAtMs.value = 0L
                val messageId = obj["messageId"]?.jsonPrimitive?.contentOrNull ?: ""
                val finalText = obj["text"]?.jsonPrimitive?.contentOrNull ?: ""
                val status = obj["status"]?.jsonPrimitive?.contentOrNull ?: "SUCCESS"
                val errorMsg = obj["error"]?.jsonPrimitive?.contentOrNull
                val durationSeconds = obj["durationSeconds"]?.jsonPrimitive?.doubleOrNull
                val usageObj = obj["usage"]?.jsonObject

                if (isCurrentConv && usageObj != null) {
                    _conversationUsage.value = parseUsage(usageObj)
                }

                if (isCurrentConv && messageId.isNotEmpty()) {
                    _messages.update { list ->
                        val idx = list.indexOfFirst { it.id == messageId }
                        if (idx >= 0) {
                            val existing = list[idx]
                            val resolvedText = finalText.ifEmpty { existing.text }
                            list.toMutableList().apply {
                                this[idx] = existing.copy(
                                    text = resolvedText,
                                    durationSeconds = durationSeconds ?: existing.durationSeconds,
                                    isStreaming = false,
                                )
                            }
                        } else if (finalText.isNotEmpty()) {
                            list + ChatMessage(
                                id = messageId,
                                role = "assistant",
                                text = finalText,
                                durationSeconds = durationSeconds,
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
                refreshUsage(forceRefresh = false)
            }

            "permission_mode" -> {
                val mode = obj["mode"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (mode.isNotEmpty()) {
                    _permissionMode.value = mode
                }
            }

            "auth_updated" -> {
                _authStatus.value = parseAuthStatus(obj)
                if (_authStatus.value.signedIn) {
                    refreshModels()
                    refreshUsage(forceRefresh = true)
                }
            }

            "status" -> {
                _isBusy.value = obj["busy"]?.jsonPrimitive?.booleanOrNull == true
                _activeToolName.value = obj["activeTool"]?.jsonPrimitive?.contentOrNull
                obj["permissionMode"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }?.let {
                    _permissionMode.value = it
                }
            }

            "error" -> {
                _isBusy.value = false
                _activeToolName.value = null
                _turnStartedAtMs.value = 0L
                val msg = obj["message"]?.jsonPrimitive?.contentOrNull ?: "Unknown bridge error"
                _errors.tryEmit(msg)
            }
        }
    }

    private fun parseAuthStatus(obj: JsonObject): AuthStatus = AuthStatus(
        signedIn = obj["signedIn"]?.jsonPrimitive?.booleanOrNull == true,
        account = obj["account"]?.jsonPrimitive?.contentOrNull,
        message = obj["message"]?.jsonPrimitive?.contentOrNull ?: "",
        pendingAuthUrl = obj["pendingAuthUrl"]?.jsonPrimitive?.contentOrNull,
        checked = true,
    )

    private fun parseUsage(obj: JsonObject): ConversationUsage = ConversationUsage(
        contextTokens = obj["contextTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        contextLimit = obj["contextLimit"]?.jsonPrimitive?.longOrNull ?: 1_000_000L,
        contextPercent = obj["contextPercent"]?.jsonPrimitive?.floatOrNull ?: 0f,
        inputTokens = obj["inputTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        outputTokens = obj["outputTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        thinkingTokens = obj["thinkingTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        cacheReadTokens = obj["cacheReadTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        totalTokens = obj["totalTokens"]?.jsonPrimitive?.longOrNull ?: 0L,
        turns = obj["turns"]?.jsonPrimitive?.intOrNull ?: 0,
        toolCalls = obj["toolCalls"]?.jsonPrimitive?.intOrNull ?: 0,
    )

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
