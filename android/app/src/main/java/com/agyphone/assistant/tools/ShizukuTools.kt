package com.agyphone.assistant.tools

import com.agyphone.assistant.shizuku.ShizukuManager
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class ShizukuTools(private val shizukuManager: ShizukuManager) {

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "shizuku_status",
            description = "Check whether Shizuku is running, permission is granted, Shizuku API version/UID, and UserShellService binding status.",
            inputSchema = objectSchema(),
            handler = { shizukuStatus() },
        ),
        ToolDefinition(
            name = "shizuku_shell",
            description = "Execute a privileged ADB/shell command via Shizuku UserShellService.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "command" to prop("string", "Shell command to run as ADB shell user"),
                    "timeoutMs" to prop("integer", "Timeout in milliseconds (default 10000, max 60000)"),
                ),
                required = listOf("command"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val command = args.str("command")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'command'")
                val timeoutMs = args.long("timeoutMs") ?: 10_000L
                shizukuShell(command, timeoutMs)
            },
        ),
        ToolDefinition(
            name = "shizuku_setting_get",
            description = "Read an Android system/secure/global setting via Shizuku (`settings get <namespace> <key>`).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "namespace" to prop("string", "Settings namespace", listOf("system", "secure", "global")),
                    "key" to prop("string", "Settings key name"),
                ),
                required = listOf("namespace", "key"),
            ),
            handler = { args ->
                val ns = args.str("namespace")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'namespace'")
                val key = args.str("key")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'key'")
                settingGet(ns, key)
            },
        ),
        ToolDefinition(
            name = "shizuku_setting_put",
            description = "Write an Android system/secure/global setting via Shizuku (`settings put <namespace> <key> <value>`).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "namespace" to prop("string", "Settings namespace", listOf("system", "secure", "global")),
                    "key" to prop("string", "Settings key name"),
                    "value" to prop("string", "Value to set"),
                ),
                required = listOf("namespace", "key", "value"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val ns = args.str("namespace")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'namespace'")
                val key = args.str("key")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'key'")
                val value = args.str("value")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'value'")
                settingPut(ns, key, value)
            },
        ),
    )

    private fun shizukuStatus(): ToolExecutionResult {
        val status = shizukuManager.getStatusInfo()
        val out = buildJsonObject {
            put("binderAlive", status.binderAlive)
            put("hasPermission", status.hasPermission)
            if (status.version != null) put("version", status.version)
            if (status.uid != null) put("uid", status.uid)
            put("userServiceBound", status.userServiceBound)
        }
        return ToolExecutionResult.text(out.toString())
    }

    private suspend fun shizukuShell(command: String, timeoutMs: Long): ToolExecutionResult {
        return shizukuManager.execShell(command, timeoutMs).fold(
            onSuccess = { res ->
                val out = buildJsonObject {
                    put("exitCode", res.exitCode)
                    put("stdout", res.stdout)
                    put("stderr", res.stderr)
                    put("timedOut", res.timedOut)
                }
                ToolExecutionResult.text(out.toString(), isError = res.exitCode != 0)
            },
            onFailure = { err ->
                ToolExecutionResult.error(err.message ?: "Shizuku shell failed")
            },
        )
    }

    private suspend fun settingGet(namespace: String, key: String): ToolExecutionResult {
        val ns = namespace.lowercase()
        if (ns !in VALID_NAMESPACES) {
            return ToolExecutionResult.error("Invalid namespace '$namespace'. Must be system, secure, or global.")
        }
        if (!KEY_REGEX.matches(key)) {
            return ToolExecutionResult.error("Invalid setting key '$key'")
        }
        return shizukuManager.execShell("settings get $ns $key", 5_000L).fold(
            onSuccess = { res ->
                if (res.exitCode != 0) {
                    ToolExecutionResult.error("settings get failed (code=${res.exitCode}): ${res.stderr.trim()}")
                } else {
                    ToolExecutionResult.text(
                        buildJsonObject {
                            put("namespace", ns)
                            put("key", key)
                            put("value", res.stdout.trim())
                        }.toString(),
                    )
                }
            },
            onFailure = { ToolExecutionResult.error(it.message ?: "Failed to read setting") },
        )
    }

    private suspend fun settingPut(namespace: String, key: String, value: String): ToolExecutionResult {
        val ns = namespace.lowercase()
        if (ns !in VALID_NAMESPACES) {
            return ToolExecutionResult.error("Invalid namespace '$namespace'. Must be system, secure, or global.")
        }
        if (!KEY_REGEX.matches(key)) {
            return ToolExecutionResult.error("Invalid setting key '$key'")
        }
        val escapedValue = value.replace("'", "'\"'\"'")
        return shizukuManager.execShell("settings put $ns $key '$escapedValue'", 5_000L).fold(
            onSuccess = { res ->
                if (res.exitCode != 0) {
                    ToolExecutionResult.error("settings put failed (code=${res.exitCode}): ${res.stderr.trim()}")
                } else {
                    ToolExecutionResult.text("Set $ns/$key = $value")
                }
            },
            onFailure = { ToolExecutionResult.error(it.message ?: "Failed to update setting") },
        )
    }

    companion object {
        private val VALID_NAMESPACES = setOf("system", "secure", "global")
        private val KEY_REGEX = Regex("^[a-zA-Z0-9._-]+$")
    }
}
