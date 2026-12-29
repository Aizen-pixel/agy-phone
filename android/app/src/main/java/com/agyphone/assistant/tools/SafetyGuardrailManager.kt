package com.agyphone.assistant.tools

import android.content.Context
import android.content.Intent
import com.agyphone.assistant.assistant.SafetyConfirmActivity
import com.agyphone.assistant.data.SettingsRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class SafetyPromptRequest(
    val id: String,
    val toolName: String,
    val title: String,
    val detail: String,
    val riskCategory: String,
)

class SafetyGuardrailManager(
    private val context: Context,
    private val settings: SettingsRepository,
) {
    private val pendingDecisions = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    private val pendingRequests = ConcurrentHashMap<String, SafetyPromptRequest>()

    fun getPendingRequest(id: String): SafetyPromptRequest? = pendingRequests[id]

    fun resolveDecision(id: String, allowed: Boolean) {
        pendingRequests.remove(id)
        pendingDecisions.remove(id)?.complete(allowed)
    }

    /**
     * Checks if [toolName] + [arguments] performs a sensitive user-facing action
     * (sending SMS/replies, placing calls, modifying system settings, destructive shell,
     * or tapping Buy/Pay/Send/Delete UI buttons). If guardrails are enabled, prompts
     * the user with a confirmation modal and suspends until Allow / Deny (60s timeout).
     *
     * Returns null if allowed, or an error message string if blocked.
     */
    suspend fun checkAndConfirm(toolName: String, arguments: JsonObject): String? {
        if (!settings.safetyGuardrailsEnabled.value) return null
        val prompt = inspectSensitiveAction(toolName, arguments) ?: return null

        val deferred = CompletableDeferred<Boolean>()
        pendingRequests[prompt.id] = prompt
        pendingDecisions[prompt.id] = deferred

        val intent = Intent(context, SafetyConfirmActivity::class.java).apply {
            putExtra(SafetyConfirmActivity.EXTRA_REQUEST_ID, prompt.id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        try {
            context.startActivity(intent)
        } catch (e: Exception) {
            pendingRequests.remove(prompt.id)
            pendingDecisions.remove(prompt.id)
            return "Safety Guardrail blocked '${prompt.title}' (could not display confirmation prompt: ${e.message})."
        }

        val allowed = withTimeoutOrNull(CONFIRM_TIMEOUT_MS) { deferred.await() }
        pendingRequests.remove(prompt.id)
        pendingDecisions.remove(prompt.id)

        return when (allowed) {
            true -> null
            false -> "Action blocked by Safety Guardrail: user denied '${prompt.title}'."
            null -> "Action blocked by Safety Guardrail: confirmation timed out after 60s for '${prompt.title}'."
        }
    }

    private fun inspectSensitiveAction(toolName: String, args: JsonObject): SafetyPromptRequest? {
        fun str(vararg keys: String): String {
            for (k in keys) {
                val v = args[k]?.jsonPrimitive?.contentOrNull?.trim()
                if (!v.isNullOrEmpty()) return v
            }
            return ""
        }

        val id = UUID.randomUUID().toString()
        return when (toolName) {
            "send_sms" -> {
                val to = str("phone_number", "number", "to", "recipient")
                val body = str("message", "body", "text")
                SafetyPromptRequest(
                    id = id,
                    toolName = toolName,
                    title = "Send SMS Message",
                    detail = "To: ${to.ifEmpty { "(unknown)" }}\nMessage: ${body.take(240).ifEmpty { "(empty)" }}",
                    riskCategory = "Messaging",
                )
            }

            "make_call" -> {
                val num = str("phone_number", "number", "to")
                SafetyPromptRequest(
                    id = id,
                    toolName = toolName,
                    title = "Place Phone Call",
                    detail = "Dialing: ${num.ifEmpty { "(unknown number)" }}",
                    riskCategory = "Phone Call",
                )
            }

            "reply_notification" -> {
                val key = str("key", "notification_key", "package", "app")
                val reply = str("reply_text", "text", "message")
                SafetyPromptRequest(
                    id = id,
                    toolName = toolName,
                    title = "Send Notification Reply",
                    detail = "Target: ${key.ifEmpty { "notification" }}\nReply: ${reply.take(240)}",
                    riskCategory = "Messaging",
                )
            }

            "shizuku_setting_put" -> {
                val ns = str("namespace")
                val k = str("key")
                val v = str("value")
                SafetyPromptRequest(
                    id = id,
                    toolName = toolName,
                    title = "Modify Android System Setting",
                    detail = "$ns/$k = $v",
                    riskCategory = "System Setting",
                )
            }

            "shizuku_shell" -> {
                val cmd = str("command", "cmd")
                if (DESTRUCTIVE_SHELL_REGEX.containsMatchIn(cmd)) {
                    SafetyPromptRequest(
                        id = id,
                        toolName = toolName,
                        title = "Run Privileged Destructive Command",
                        detail = cmd.take(260),
                        riskCategory = "Privileged Shell",
                    )
                } else {
                    null
                }
            }

            "tap_node", "browser_click" -> {
                val target = listOf(
                    str("text"),
                    str("content_desc"),
                    str("label"),
                    str("selector"),
                    str("query"),
                ).filter { it.isNotEmpty() }.joinToString(" · ")
                if (target.isNotEmpty() && SENSITIVE_UI_REGEX.containsMatchIn(target)) {
                    SafetyPromptRequest(
                        id = id,
                        toolName = toolName,
                        title = "Tap Sensitive UI Button",
                        detail = "Target element: \"$target\"",
                        riskCategory = "Purchase / Send / Delete",
                    )
                } else {
                    null
                }
            }

            else -> null
        }
    }

    companion object {
        private const val CONFIRM_TIMEOUT_MS = 60_000L

        private val SENSITIVE_UI_REGEX = Regex(
            """\b(buy|pay|purchase|checkout|place\s+order|confirm\s+order|order\s+now|send|post|publish|delete|remove|uninstall|transfer|withdraw|confirm\s+payment|submit\s+payment|erase|wipe|factory\s+reset|deactivate|купить|оплатить|отправить|удалить|перевести|sotib\s+olish|to'lash|yuborish|o'chirish)\b""",
            RegexOption.IGNORE_CASE,
        )

        private val DESTRUCTIVE_SHELL_REGEX = Regex(
            """\b(rm\s+-|pm\s+uninstall|pm\s+clear|reboot|shutdown|dd\s+if=|format|wipe|settings\s+delete|svc\s+data\s+disable|am\s+force-stop)\b""",
            RegexOption.IGNORE_CASE,
        )
    }
}
