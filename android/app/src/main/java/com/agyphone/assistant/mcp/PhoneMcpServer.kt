package com.agyphone.assistant.mcp

import android.util.Log
import com.agyphone.assistant.data.SettingsRepository
import com.agyphone.assistant.tools.PhoneToolRegistry
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveText
import io.ktor.server.response.respondText
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.security.MessageDigest

class PhoneMcpServer(
    private val settings: SettingsRepository,
    private val toolRegistry: PhoneToolRegistry,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Volatile
    private var engine: ApplicationEngine? = null

    @Volatile
    private var boundPort: Int = -1

    @Synchronized
    fun start() {
        val port = settings.mcpPort.value
        if (engine != null && boundPort == port) return
        stop()

        val server = embeddedServer(CIO, host = HOST, port = port) {
            routing {
                get("/health") {
                    val body = buildJsonObject {
                        put("ok", true)
                        put("server", "agy-phone")
                        put("version", SERVER_VERSION)
                        put("tools", toolRegistry.toolCount)
                    }.toString()
                    call.respondText(body, ContentType.Application.Json, HttpStatusCode.OK)
                }

                get("/mcp") {
                    if (!isAuthorized(call.request.headers[HttpHeaders.Authorization])) {
                        call.respondText(
                            """{"error":"Unauthorized"}""",
                            ContentType.Application.Json,
                            HttpStatusCode.Unauthorized,
                        )
                        return@get
                    }
                    call.respondText(
                        """{"error":"SSE stream not enabled; use HTTP POST /mcp"}""",
                        ContentType.Application.Json,
                        HttpStatusCode.MethodNotAllowed,
                    )
                }

                delete("/mcp") {
                    if (!isAuthorized(call.request.headers[HttpHeaders.Authorization])) {
                        call.respondText(
                            """{"error":"Unauthorized"}""",
                            ContentType.Application.Json,
                            HttpStatusCode.Unauthorized,
                        )
                        return@delete
                    }
                    call.respondText("{}", ContentType.Application.Json, HttpStatusCode.OK)
                }

                post("/mcp") {
                    if (!isAuthorized(call.request.headers[HttpHeaders.Authorization])) {
                        call.respondText(
                            """{"error":"Unauthorized"}""",
                            ContentType.Application.Json,
                            HttpStatusCode.Unauthorized,
                        )
                        return@post
                    }

                    val rawBody = try {
                        call.receiveText()
                    } catch (e: Exception) {
                        val err = jsonRpcError(JsonNull, -32700, "Failed to read request body: ${e.message}")
                        call.respondText(err.toString(), ContentType.Application.Json, HttpStatusCode.BadRequest)
                        return@post
                    }

                    val reqObj = try {
                        json.parseToJsonElement(rawBody).jsonObject
                    } catch (e: Exception) {
                        val err = jsonRpcError(JsonNull, -32700, "Parse error: ${e.message}")
                        call.respondText(err.toString(), ContentType.Application.Json, HttpStatusCode.BadRequest)
                        return@post
                    }

                    val id: JsonElement? = reqObj["id"]
                    val method = reqObj["method"]?.jsonPrimitive?.contentOrNull
                    val params = runCatching { reqObj["params"]?.jsonObject }.getOrNull() ?: JsonObject(emptyMap())

                    if (method == null) {
                        val err = jsonRpcError(id ?: JsonNull, -32600, "Invalid Request: missing 'method'")
                        call.respondText(err.toString(), ContentType.Application.Json, HttpStatusCode.BadRequest)
                        return@post
                    }

                    // Notifications (no id or explicit notifications/*) return 202 Accepted
                    if (method == "notifications/initialized" || method.startsWith("notifications/") || id == null) {
                        call.respondText("{}", ContentType.Application.Json, HttpStatusCode.Accepted)
                        return@post
                    }

                    val responseObj = when (method) {
                        "initialize" -> {
                            val result = buildJsonObject {
                                put("protocolVersion", PROTOCOL_VERSION)
                                put(
                                    "capabilities",
                                    buildJsonObject {
                                        put(
                                            "tools",
                                            buildJsonObject {
                                                put("listChanged", false)
                                            },
                                        )
                                    },
                                )
                                put(
                                    "serverInfo",
                                    buildJsonObject {
                                        put("name", SERVER_NAME)
                                        put("version", SERVER_VERSION)
                                    },
                                )
                            }
                            jsonRpcSuccess(id, result)
                        }

                        "ping" -> {
                            jsonRpcSuccess(id, JsonObject(emptyMap()))
                        }

                        "tools/list" -> {
                            val result = buildJsonObject {
                                put("tools", toolRegistry.listToolsJson())
                            }
                            jsonRpcSuccess(id, result)
                        }

                        "tools/call" -> {
                            val toolName = params["name"]?.jsonPrimitive?.contentOrNull
                            if (toolName.isNullOrBlank()) {
                                jsonRpcError(id, -32602, "Invalid params: missing tool 'name'")
                            } else {
                                val toolArgs = runCatching { params["arguments"]?.jsonObject }.getOrNull()
                                    ?: JsonObject(emptyMap())
                                val execResult = toolRegistry.executeTool(toolName, toolArgs)
                                val result = buildJsonObject {
                                    put(
                                        "content",
                                        buildJsonArray {
                                            for (block in execResult.content) {
                                                add(block.toJson())
                                            }
                                        },
                                    )
                                    if (execResult.isError) {
                                        put("isError", true)
                                    }
                                }
                                jsonRpcSuccess(id, result)
                            }
                        }

                        else -> {
                            jsonRpcError(id, -32601, "Method not found: $method")
                        }
                    }

                    call.respondText(
                        responseObj.toString(),
                        ContentType.Application.Json,
                        HttpStatusCode.OK,
                    )
                }
            }
        }

        server.start(wait = false)
        engine = server
        boundPort = port
        Log.i(TAG, "PhoneMcpServer listening on http://$HOST:$port/mcp (${toolRegistry.toolCount} tools)")
    }

    @Synchronized
    fun stop() {
        try {
            engine?.stop(gracePeriodMillis = 500L, timeoutMillis = 1500L)
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping PhoneMcpServer: ${e.message}")
        } finally {
            engine = null
            boundPort = -1
        }
    }

    private fun isAuthorized(authHeader: String?): Boolean {
        val expectedToken = settings.token.value
        if (expectedToken.isBlank()) return false
        val header = authHeader?.trim() ?: return false
        if (!header.startsWith("Bearer ", ignoreCase = true)) return false
        val provided = header.substring(7).trim()
        return MessageDigest.isEqual(
            expectedToken.toByteArray(Charsets.UTF_8),
            provided.toByteArray(Charsets.UTF_8),
        )
    }

    private fun jsonRpcSuccess(id: JsonElement, result: JsonElement): JsonObject = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put("result", result)
    }

    private fun jsonRpcError(id: JsonElement, code: Int, message: String): JsonObject = buildJsonObject {
        put("jsonrpc", "2.0")
        put("id", id)
        put(
            "error",
            buildJsonObject {
                put("code", code)
                put("message", message)
            },
        )
    }

    companion object {
        private const val TAG = "PhoneMcpServer"
        private const val HOST = "127.0.0.1"
        private const val PROTOCOL_VERSION = "2024-11-05"
        private const val SERVER_NAME = "agy-phone"
        private const val SERVER_VERSION = "1.0.0"
    }
}
