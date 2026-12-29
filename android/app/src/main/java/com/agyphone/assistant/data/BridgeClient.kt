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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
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

    private val _backends = MutableStateFlow<List<AgentBackendInfo>>(DEFAULT_BACKENDS)
    val backends: StateFlow<List<AgentBackendInfo>> = _backends.asStateFlow()

    private val _isLoadingUsage = MutableStateFlow(false)
    val isLoadingUsage: StateFlow<Boolean> = _isLoadingUsage.asStateFlow()

    private val _authStatus = MutableStateFlow(AuthStatus())
    val authStatus: StateFlow<AuthStatus> = _authStatus.asStateFlow()

    private val _customizations = MutableStateFlow(CustomizationsSnapshot())
    val customizations: StateFlow<CustomizationsSnapshot> = _customizations.asStateFlow()

    private val _projects = MutableStateFlow<List<ProjectInfo>>(emptyList())
    val projects: StateFlow<List<ProjectInfo>> = _projects.asStateFlow()

    private val _btwResult = MutableStateFlow<BtwResult?>(null)
    val btwResult: StateFlow<BtwResult?> = _btwResult.asStateFlow()

    private val _isBtwLoading = MutableStateFlow(false)
    val isBtwLoading: StateFlow<Boolean> = _isBtwLoading.asStateFlow()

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
                    refreshCustomizations()
                    refreshProjects()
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
                    val g5h = quotas.firstOrNull {
                        it.group.contains("Gemini", ignoreCase = true) &&
                            it.metric.contains("Five Hour", ignoreCase = true)
                    }?.percentRemaining
                    val gWeekly = quotas.firstOrNull {
                        it.group.contains("Gemini", ignoreCase = true) &&
                            it.metric.contains("Weekly", ignoreCase = true)
                    }?.percentRemaining
                    if (g5h != null || gWeekly != null) {
                        settings.setCachedQuotas(g5h, gWeekly)
                        runCatching {
                            com.agyphone.assistant.widget.AgyQuotaWidgetProvider.requestUpdate(AppContainer.appContext)
                        }
                    }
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
                    val diffSummary = m["diffSummary"]?.takeIf { it is JsonObject }?.jsonObject?.let(::parseDiffSummary)
                    ChatMessage(
                        id = id,
                        role = role,
                        text = text,
                        tools = tools,
                        attachments = attachments,
                        durationSeconds = durationSeconds,
                        diffSummary = diffSummary,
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
        partial: Boolean = false,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedLang = URLEncoder.encode(language.ifBlank { "auto" }, "UTF-8")
            val suffix = if (partial) "&partial=1" else ""
            val request = authedRequestBuilder("/transcribe?language=$encodedLang$suffix")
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
                val diffSummary = obj["diffSummary"]?.takeIf { it is JsonObject }?.jsonObject?.let(::parseDiffSummary)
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
                                    diffSummary = diffSummary ?: existing.diffSummary,
                                    isStreaming = false,
                                )
                            }
                        } else if (finalText.isNotEmpty()) {
                            list + ChatMessage(
                                id = messageId,
                                role = "assistant",
                                text = finalText,
                                durationSeconds = durationSeconds,
                                diffSummary = diffSummary,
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

    fun currentCwd(): String {
        val id = _currentConversationId.value
        return _conversations.value.firstOrNull { it.id == id }?.cwd?.takeIf { it.isNotBlank() } ?: "/root"
    }

    fun dismissBtw() {
        _btwResult.value = null
    }

    suspend fun askBtw(prompt: String): Result<BtwResult> = withContext(Dispatchers.IO) {
        _isBtwLoading.value = true
        try {
            runCatching {
                val payload = buildJsonObject {
                    put("prompt", prompt)
                    _currentConversationId.value?.let { put("conversationId", it) }
                    put("cwd", currentCwd())
                    put("model", settings.selectedModel.value)
                }.toString()
                val req = authedRequestBuilder("/btw")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    if (!res.isSuccessful) {
                        error(obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "btw failed (HTTP ${res.code})")
                    }
                    val result = BtwResult(
                        prompt = obj?.get("prompt")?.jsonPrimitive?.contentOrNull ?: prompt,
                        answer = obj?.get("answer")?.jsonPrimitive?.contentOrNull ?: "",
                        durationMs = obj?.get("durationMs")?.jsonPrimitive?.longOrNull ?: 0L,
                    )
                    _btwResult.value = result
                    result
                }
            }
        } finally {
            _isBtwLoading.value = false
        }
    }

    fun refreshProjects() {
        scope.launch {
            fetchProjects()
        }
    }

    suspend fun fetchProjects(): Result<List<ProjectInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authedRequestBuilder("/projects").get().build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                val list = obj["projects"]?.jsonArray?.mapNotNull { el ->
                    val p = el.jsonObject
                    val path = p["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    ProjectInfo(
                        name = p["name"]?.jsonPrimitive?.contentOrNull ?: path.substringAfterLast('/'),
                        path = path,
                        location = p["location"]?.jsonPrimitive?.contentOrNull ?: "linux",
                        isGit = p["isGit"]?.jsonPrimitive?.booleanOrNull == true,
                        branch = p["branch"]?.jsonPrimitive?.contentOrNull ?: "",
                        modifiedCount = p["modifiedCount"]?.jsonPrimitive?.intOrNull ?: 0,
                    )
                }.orEmpty()
                _projects.value = list
                list
            }
        }
    }

    suspend fun createProject(name: String, location: String = "linux", initGit: Boolean = true): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("name", name)
                    put("location", location)
                    put("initGit", initGit)
                }.toString()
                val req = authedRequestBuilder("/projects").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
                httpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                    if (!res.isSuccessful) error(obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "Failed")
                    val createdPath = obj?.get("path")?.jsonPrimitive?.contentOrNull ?: ""
                    fetchProjects()
                    createdPath
                }
            }
        }

    suspend fun listWorkspaceFiles(cwd: String, relPath: String = ""): Result<List<WorkspaceFileEntry>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val qCwd = URLEncoder.encode(cwd, "UTF-8")
                val qPath = URLEncoder.encode(relPath, "UTF-8")
                val req = authedRequestBuilder("/workspace/files?cwd=$qCwd&path=$qPath").get().build()
                httpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("HTTP ${res.code}")
                    val obj = json.parseToJsonElement(body).jsonObject
                    obj["entries"]?.jsonArray?.mapNotNull { el ->
                        val f = el.jsonObject
                        val path = f["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                        WorkspaceFileEntry(
                            name = f["name"]?.jsonPrimitive?.contentOrNull ?: "",
                            path = path,
                            relativePath = f["relativePath"]?.jsonPrimitive?.contentOrNull ?: "",
                            isDir = f["isDir"]?.jsonPrimitive?.booleanOrNull == true,
                            size = f["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                        )
                    }.orEmpty()
                }
            }
        }

    suspend fun readWorkspaceFile(cwd: String, relPath: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val qCwd = URLEncoder.encode(cwd, "UTF-8")
            val qPath = URLEncoder.encode(relPath, "UTF-8")
            val req = authedRequestBuilder("/workspace/file?cwd=$qCwd&path=$qPath").get().build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                obj["content"]?.jsonPrimitive?.contentOrNull ?: ""
            }
        }
    }

    suspend fun fetchMentions(query: String): List<MentionSuggestion> = withContext(Dispatchers.IO) {
        try {
            val qCwd = URLEncoder.encode(currentCwd(), "UTF-8")
            val q = URLEncoder.encode(query, "UTF-8")
            val req = authedRequestBuilder("/mentions?cwd=$qCwd&q=$q").get().build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful || body.isBlank()) return@use emptyList()
                val obj = json.parseToJsonElement(body).jsonObject
                obj["suggestions"]?.jsonArray?.mapNotNull { el ->
                    val s = el.jsonObject
                    MentionSuggestion(
                        kind = s["kind"]?.jsonPrimitive?.contentOrNull ?: "file",
                        label = s["label"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        insertText = s["insertText"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        subtitle = s["subtitle"]?.jsonPrimitive?.contentOrNull ?: "",
                    )
                }.orEmpty()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchDiff(cwd: String = currentCwd()): Result<DiffSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val qCwd = URLEncoder.encode(cwd, "UTF-8")
            val req = authedRequestBuilder("/diff?cwd=$qCwd").get().build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                val files = obj["files"]?.jsonArray?.mapNotNull { el ->
                    val f = el.jsonObject
                    FileDiffItem(
                        path = f["path"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        status = f["status"]?.jsonPrimitive?.contentOrNull ?: "M",
                        additions = f["additions"]?.jsonPrimitive?.intOrNull ?: 0,
                        deletions = f["deletions"]?.jsonPrimitive?.intOrNull ?: 0,
                        patch = f["patch"]?.jsonPrimitive?.contentOrNull ?: "",
                    )
                }.orEmpty()
                DiffSnapshot(
                    isGitRepo = obj["isGitRepo"]?.jsonPrimitive?.booleanOrNull == true,
                    cwd = obj["cwd"]?.jsonPrimitive?.contentOrNull ?: cwd,
                    branch = obj["branch"]?.jsonPrimitive?.contentOrNull ?: "",
                    files = files,
                )
            }
        }
    }

    suspend fun runGitAction(
        action: String,
        cwd: String = currentCwd(),
        message: String? = null,
        filePath: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("cwd", cwd)
                put("action", action)
                if (!message.isNullOrBlank()) put("message", message)
                if (!filePath.isNullOrBlank()) put("filePath", filePath)
            }.toString()
            val req = authedRequestBuilder("/git/action").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (!res.isSuccessful) error(obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "Git failed")
                obj?.get("output")?.jsonPrimitive?.contentOrNull ?: "Done."
            }
        }
    }

    fun refreshCustomizations() {
        scope.launch {
            fetchCustomizations()
        }
    }

    suspend fun fetchCustomizations(cwd: String = currentCwd()): Result<CustomizationsSnapshot> =
        withContext(Dispatchers.IO) {
            runCatching {
                val qCwd = URLEncoder.encode(cwd, "UTF-8")
                val req = authedRequestBuilder("/customizations?cwd=$qCwd").get().build()
                httpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("HTTP ${res.code}")
                    val obj = json.parseToJsonElement(body).jsonObject
                    val snap = CustomizationsSnapshot(
                        skills = obj["skills"]?.jsonArray?.mapNotNull { el ->
                            val s = el.jsonObject
                            InstalledSkillInfo(
                                name = s["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                                description = s["description"]?.jsonPrimitive?.contentOrNull ?: "",
                                path = s["path"]?.jsonPrimitive?.contentOrNull ?: "",
                                scope = s["scope"]?.jsonPrimitive?.contentOrNull ?: "global",
                                disableSlashCommand = s["disableSlashCommand"]?.jsonPrimitive?.booleanOrNull == true,
                            )
                        }.orEmpty(),
                        rules = obj["rules"]?.jsonArray?.mapNotNull { el ->
                            val r = el.jsonObject
                            RuleFileInfo(
                                name = r["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                                path = r["path"]?.jsonPrimitive?.contentOrNull ?: "",
                                scope = r["scope"]?.jsonPrimitive?.contentOrNull ?: "global",
                                content = r["content"]?.jsonPrimitive?.contentOrNull ?: "",
                            )
                        }.orEmpty(),
                        plugins = obj["plugins"]?.jsonArray?.mapNotNull { el ->
                            val p = el.jsonObject
                            PluginInfo(
                                name = p["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                                status = p["status"]?.jsonPrimitive?.contentOrNull ?: "installed",
                                description = p["description"]?.jsonPrimitive?.contentOrNull ?: "",
                            )
                        }.orEmpty(),
                        mcpServers = obj["mcpServers"]?.jsonArray?.mapNotNull { el ->
                            val m = el.jsonObject
                            McpServerInfo(
                                name = m["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                                transport = m["transport"]?.jsonPrimitive?.contentOrNull ?: "http",
                                target = m["target"]?.jsonPrimitive?.contentOrNull ?: "",
                                status = m["status"]?.jsonPrimitive?.contentOrNull ?: "configured",
                            )
                        }.orEmpty(),
                        agents = obj["agents"]?.jsonArray?.mapNotNull { el ->
                            val a = el.jsonObject
                            CustomAgentInfo(
                                name = a["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                                description = a["description"]?.jsonPrimitive?.contentOrNull ?: "",
                                path = a["path"]?.jsonPrimitive?.contentOrNull ?: "",
                            )
                        }.orEmpty(),
                        hooksCount = obj["hooksCount"]?.jsonPrimitive?.intOrNull ?: 0,
                    )
                    _customizations.value = snap
                    snap
                }
            }
        }

    suspend fun saveRuleFile(
        name: String,
        content: String,
        scope: String = "global",
        existingPath: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                if (!existingPath.isNullOrBlank()) put("path", existingPath)
                put("name", name)
                put("scope", scope)
                put("cwd", currentCwd())
                put("content", content)
            }.toString()
            val req = authedRequestBuilder("/rules/save").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Save failed: $body")
                refreshCustomizations()
                json.parseToJsonElement(body).jsonObject["path"]?.jsonPrimitive?.contentOrNull ?: name
            }
        }
    }

    suspend fun deleteRuleFile(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val q = URLEncoder.encode(path, "UTF-8")
            val req = authedRequestBuilder("/rules?path=$q").delete().build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Delete failed (HTTP ${res.code})")
                refreshCustomizations()
            }
        }
    }

    suspend fun fetchBackends(): Result<List<AgentBackendInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authedRequestBuilder("/backends").get().build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                obj["active"]?.jsonPrimitive?.contentOrNull?.let { active ->
                    settings.setActiveBackend(active)
                }
                val parsed = parseBackends(obj)
                if (parsed.isNotEmpty()) _backends.value = parsed
                parsed
            }
        }
    }

    suspend fun selectBackend(backendId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("backend", backendId) }.toString()
            val req = authedRequestBuilder("/backends/select").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (!res.isSuccessful) error(obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "Backend switch failed")
                val active = obj?.get("active")?.jsonPrimitive?.contentOrNull ?: backendId
                settings.setActiveBackend(active)
                obj?.let {
                    val parsed = parseBackends(it)
                    if (parsed.isNotEmpty()) _backends.value = parsed
                }
                runCatching {
                    com.agyphone.assistant.widget.AgyQuotaWidgetProvider.requestUpdate(AppContainer.appContext)
                }
                active
            }
        }
    }

    suspend fun installBackend(backendId: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("backend", backendId) }.toString()
            val installClient = httpClient.newBuilder()
                .readTimeout(180, TimeUnit.SECONDS)
                .build()
            val req = authedRequestBuilder("/backends/install").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            installClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (!res.isSuccessful) error(obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "Install failed")
                obj?.let {
                    val parsed = parseBackends(it)
                    if (parsed.isNotEmpty()) _backends.value = parsed
                }
                obj?.get("output")?.jsonPrimitive?.contentOrNull ?: "Installed $backendId"
            }
        }
    }

    private fun parseBackends(obj: JsonObject): List<AgentBackendInfo> {
        return obj["backends"]?.jsonArray?.mapNotNull { el ->
            val b = el.jsonObject
            val id = b["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            AgentBackendInfo(
                id = id,
                name = b["name"]?.jsonPrimitive?.contentOrNull ?: id,
                description = b["description"]?.jsonPrimitive?.contentOrNull ?: "",
                binary = b["binary"]?.jsonPrimitive?.contentOrNull ?: id,
                npmPackage = b["npmPackage"]?.jsonPrimitive?.contentOrNull ?: "",
                installed = b["installed"]?.jsonPrimitive?.booleanOrNull == true,
                version = b["version"]?.jsonPrimitive?.contentOrNull ?: "",
            )
        }.orEmpty()
    }

    suspend fun runPluginAction(action: String, target: String = ""): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("action", action)
                if (target.isNotBlank()) put("target", target)
            }.toString()
            val req = authedRequestBuilder("/plugins/action").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (!res.isSuccessful) error(obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "Plugin action failed")
                refreshCustomizations()
                obj?.get("output")?.jsonPrimitive?.contentOrNull ?: "Done."
            }
        }
    }

    suspend fun runMcpAction(
        action: String,
        name: String = "",
        url: String = "",
        command: String = "",
        args: List<String> = emptyList(),
        header: String = "",
        env: Map<String, String> = emptyMap(),
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("action", action)
                if (name.isNotBlank()) put("name", name)
                if (url.isNotBlank()) put("url", url)
                if (command.isNotBlank()) put("command", command)
                if (args.isNotEmpty()) {
                    put("args", buildJsonArray { args.forEach { add(JsonPrimitive(it)) } })
                }
                if (header.isNotBlank()) put("header", header)
                if (env.isNotEmpty()) {
                    put(
                        "env",
                        buildJsonObject {
                            env.forEach { (k, v) -> put(k, v) }
                        },
                    )
                }
            }.toString()
            val req = authedRequestBuilder("/mcp/action").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (!res.isSuccessful) error(obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "MCP action failed")
                refreshCustomizations()
                obj?.get("output")?.jsonPrimitive?.contentOrNull ?: "Done."
            }
        }
    }

    suspend fun fetchArtifacts(): Result<List<ArtifactEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val cid = _currentConversationId.value.orEmpty()
            val q = URLEncoder.encode(cid, "UTF-8")
            val req = authedRequestBuilder("/artifacts?conversationId=$q").get().build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                obj["artifacts"]?.jsonArray?.mapNotNull { el ->
                    val a = el.jsonObject
                    ArtifactEntry(
                        name = a["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        path = a["path"]?.jsonPrimitive?.contentOrNull ?: "",
                        kind = a["kind"]?.jsonPrimitive?.contentOrNull ?: "markdown",
                        size = a["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                        updatedAt = a["updatedAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                        preview = a["preview"]?.jsonPrimitive?.contentOrNull ?: "",
                    )
                }.orEmpty()
            }
        }
    }

    suspend fun fetchSwarmBoard(): Result<SwarmBoardSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val cid = _currentConversationId.value.orEmpty()
            val q = URLEncoder.encode(cid, "UTF-8")
            val req = authedRequestBuilder("/swarm/board?conversationId=$q").get().build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("HTTP ${res.code}")
                val obj = json.parseToJsonElement(body).jsonObject
                SwarmBoardSnapshot(
                    active = obj["active"]?.jsonPrimitive?.booleanOrNull == true,
                    title = obj["title"]?.jsonPrimitive?.contentOrNull ?: "",
                    roster = obj["roster"]?.jsonArray?.mapNotNull { el ->
                        val r = el.jsonObject
                        SwarmRosterEntry(
                            name = r["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                            model = r["model"]?.jsonPrimitive?.contentOrNull ?: "",
                            state = r["state"]?.jsonPrimitive?.contentOrNull ?: "",
                        )
                    }.orEmpty(),
                    messages = obj["messages"]?.jsonArray?.mapNotNull { el ->
                        val m = el.jsonObject
                        SwarmBoardMessage(
                            seq = m["seq"]?.jsonPrimitive?.intOrNull ?: 0,
                            author = m["author"]?.jsonPrimitive?.contentOrNull ?: "",
                            text = m["text"]?.jsonPrimitive?.contentOrNull ?: "",
                            timestamp = m["timestamp"]?.jsonPrimitive?.contentOrNull ?: "",
                        )
                    }.orEmpty(),
                    subagents = obj["subagents"]?.jsonArray?.mapIndexedNotNull { idx, el ->
                        val t = el.jsonObject
                        ToolActivity(
                            stepIndex = t["stepIndex"]?.jsonPrimitive?.intOrNull ?: idx,
                            name = t["name"]?.jsonPrimitive?.contentOrNull ?: return@mapIndexedNotNull null,
                            state = t["state"]?.jsonPrimitive?.contentOrNull ?: "DONE",
                            params = t["params"]?.jsonPrimitive?.contentOrNull ?: "",
                            output = t["output"]?.jsonPrimitive?.contentOrNull ?: "",
                            durationSeconds = t["durationSeconds"]?.jsonPrimitive?.doubleOrNull,
                        )
                    }.orEmpty(),
                )
            }
        }
    }

    suspend fun execTerminal(command: String, cwd: String = currentCwd()): Result<TerminalResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = buildJsonObject {
                    put("command", command)
                    put("cwd", cwd)
                }.toString()
                val req = authedRequestBuilder("/terminal/exec").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
                httpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    val obj = json.parseToJsonElement(body).jsonObject
                    TerminalResult(
                        ok = obj["ok"]?.jsonPrimitive?.booleanOrNull == true,
                        exitCode = obj["exitCode"]?.jsonPrimitive?.intOrNull ?: 0,
                        stdout = obj["stdout"]?.jsonPrimitive?.contentOrNull ?: "",
                        stderr = obj["stderr"]?.jsonPrimitive?.contentOrNull ?: "",
                        cwd = obj["cwd"]?.jsonPrimitive?.contentOrNull ?: cwd,
                        durationMs = obj["durationMs"]?.jsonPrimitive?.longOrNull ?: 0L,
                    )
                }
            }
        }

    suspend fun renameConversation(id: String, title: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val enc = URLEncoder.encode(id, "UTF-8")
            val payload = buildJsonObject { put("title", title) }.toString()
            val req = authedRequestBuilder("/conversations/$enc/rename").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Rename failed (HTTP ${res.code})")
            }
            refreshConversations()
        }
    }

    suspend fun pinConversation(id: String, pinned: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val enc = URLEncoder.encode(id, "UTF-8")
            val payload = buildJsonObject { put("pinned", pinned) }.toString()
            val req = authedRequestBuilder("/conversations/$enc/pin").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Pin failed (HTTP ${res.code})")
            }
            refreshConversations()
        }
    }

    suspend fun updateConversationWorkspace(
        cwd: String? = null,
        addDir: String? = null,
        removeDir: String? = null,
        agent: String? = null,
        clearAgent: Boolean = false,
    ): Result<ConversationSummary> = withContext(Dispatchers.IO) {
        runCatching {
            var convId = _currentConversationId.value
            if (convId == null) {
                val created = createConversationSync("Workspace") ?: error("Could not create conversation")
                _conversations.update { listOf(created) + it }
                _currentConversationId.value = created.id
                convId = created.id
            }
            val enc = URLEncoder.encode(convId, "UTF-8")
            val payload = buildJsonObject {
                if (!cwd.isNullOrBlank()) put("cwd", cwd)
                if (!addDir.isNullOrBlank()) put("addDir", addDir)
                if (!removeDir.isNullOrBlank()) put("removeDir", removeDir)
                if (clearAgent) put("agent", "") else if (agent != null) put("agent", agent)
            }.toString()
            val req = authedRequestBuilder("/conversations/$enc/workspace").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) error("Workspace update failed (HTTP ${res.code})")
                val obj = json.parseToJsonElement(body).jsonObject
                val updated = parseConversation(obj["conversation"]?.jsonObject ?: obj) ?: error("Parse error")
                refreshConversations()
                refreshCustomizations()
                updated
            }
        }
    }

    suspend fun forkConversation(id: String, title: String? = null): Result<ConversationSummary> =
        withContext(Dispatchers.IO) {
            runCatching {
                val enc = URLEncoder.encode(id, "UTF-8")
                val payload = buildJsonObject {
                    if (!title.isNullOrBlank()) put("title", title)
                }.toString()
                val req = authedRequestBuilder("/conversations/$enc/fork").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
                httpClient.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) error("Fork failed (HTTP ${res.code})")
                    val obj = json.parseToJsonElement(body).jsonObject
                    val forked = parseConversation(obj["conversation"]?.jsonObject ?: obj) ?: error("Parse error")
                    refreshConversations()
                    selectConversation(forked.id)
                    forked
                }
            }
        }

    suspend fun rewindConversation(id: String, count: Int = 2): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val enc = URLEncoder.encode(id, "UTF-8")
            val payload = buildJsonObject { put("count", count) }.toString()
            val req = authedRequestBuilder("/conversations/$enc/rewind").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Rewind failed (HTTP ${res.code})")
            }
            loadMessages(id)
            refreshConversations()
        }
    }

    suspend fun fetchChangelog(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authedRequestBuilder("/cli/changelog").get().build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                obj["text"]?.jsonPrimitive?.contentOrNull ?: ""
            }
        }
    }

    suspend fun runCliUpdate(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authedRequestBuilder("/cli/update").post("{}".toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                if (!res.isSuccessful) error(obj?.get("error")?.jsonPrimitive?.contentOrNull ?: "Update failed")
                refreshHealth()
                obj?.get("output")?.jsonPrimitive?.contentOrNull ?: "Up to date."
            }
        }
    }

    suspend fun runRemoteControl(action: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject { put("action", action) }.toString()
            val req = authedRequestBuilder("/remote-control").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                obj["output"]?.jsonPrimitive?.contentOrNull ?: "OK"
            }
        }
    }

    suspend fun fetchSshHosts(): Result<List<SshHostEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val req = authedRequestBuilder("/ssh/hosts").get().build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                obj["hosts"]?.jsonArray?.mapNotNull { el ->
                    val h = el.jsonObject
                    SshHostEntry(
                        id = h["id"]?.jsonPrimitive?.contentOrNull ?: "",
                        name = h["name"]?.jsonPrimitive?.contentOrNull ?: "",
                        host = h["host"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null,
                        user = h["user"]?.jsonPrimitive?.contentOrNull ?: "root",
                        port = h["port"]?.jsonPrimitive?.intOrNull ?: 22,
                        remotePath = h["remotePath"]?.jsonPrimitive?.contentOrNull ?: "~",
                    )
                }.orEmpty()
            }
        }
    }

    suspend fun saveSshHost(entry: SshHostEntry): Result<List<SshHostEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("action", "save")
                if (entry.id.isNotBlank()) put("id", entry.id)
                put("name", entry.name)
                put("host", entry.host)
                put("user", entry.user)
                put("port", entry.port)
                put("remotePath", entry.remotePath)
            }.toString()
            val req = authedRequestBuilder("/ssh/hosts").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Save failed")
            }
            fetchSshHosts().getOrDefault(emptyList())
        }
    }

    suspend fun deleteSshHost(id: String): Result<List<SshHostEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("action", "delete")
                put("id", id)
            }.toString()
            val req = authedRequestBuilder("/ssh/hosts").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("Delete failed")
            }
            fetchSshHosts().getOrDefault(emptyList())
        }
    }

    suspend fun testSshHost(entry: SshHostEntry): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("action", "test")
                put("host", entry.host)
                put("user", entry.user)
                put("port", entry.port)
            }.toString()
            val req = authedRequestBuilder("/ssh/hosts").post(payload.toRequestBody(JSON_MEDIA_TYPE)).build()
            httpClient.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = json.parseToJsonElement(body).jsonObject
                obj["output"]?.jsonPrimitive?.contentOrNull ?: "Done."
            }
        }
    }

    private fun parseDiffSummary(obj: JsonObject): DiffSummary = DiffSummary(
        filesChanged = obj["filesChanged"]?.jsonPrimitive?.intOrNull ?: 0,
        additions = obj["additions"]?.jsonPrimitive?.intOrNull ?: 0,
        deletions = obj["deletions"]?.jsonPrimitive?.intOrNull ?: 0,
        branch = obj["branch"]?.jsonPrimitive?.contentOrNull ?: "",
    )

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
            cwd = obj["cwd"]?.jsonPrimitive?.contentOrNull ?: "/root",
            extraDirs = obj["extraDirs"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty(),
            agent = obj["agent"]?.jsonPrimitive?.contentOrNull,
            pinned = obj["pinned"]?.jsonPrimitive?.booleanOrNull == true,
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

        private val DEFAULT_BACKENDS = listOf(
            AgentBackendInfo(
                id = "agy",
                name = "Google Antigravity",
                description = "Default native CLI — Gemini 4 / Claude models, 46 phone MCP tools & quotas",
                binary = "agy",
                installed = true,
            ),
            AgentBackendInfo(
                id = "claude",
                name = "Claude Code",
                description = "Anthropic Claude Code CLI on your own Anthropic plan",
                binary = "claude",
                npmPackage = "@anthropic-ai/claude-code",
                installed = false,
            ),
            AgentBackendInfo(
                id = "codex",
                name = "OpenAI Codex",
                description = "OpenAI Codex CLI on your own ChatGPT / OpenAI API plan",
                binary = "codex",
                npmPackage = "@openai/codex",
                installed = false,
            ),
            AgentBackendInfo(
                id = "opencode",
                name = "OpenCode",
                description = "Open-source multi-provider coding agent CLI",
                binary = "opencode",
                npmPackage = "opencode-ai",
                installed = false,
            ),
        )
    }
}
