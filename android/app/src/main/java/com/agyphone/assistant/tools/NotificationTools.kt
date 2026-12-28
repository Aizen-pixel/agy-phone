package com.agyphone.assistant.tools

import com.agyphone.assistant.services.AgyNotificationService
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class NotificationTools {

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "list_notifications",
            description = "List all active status bar notifications with key, packageName, title, text, timestamp, and whether inline reply is supported.",
            inputSchema = objectSchema(),
            handler = { listNotifications() },
        ),
        ToolDefinition(
            name = "dismiss_notification",
            description = "Dismiss a notification by its key (from list_notifications).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "key" to prop("string", "Notification key from list_notifications"),
                ),
                required = listOf("key"),
            ),
            handler = { args ->
                val key = args.str("key") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'key'")
                dismissNotification(key)
            },
        ),
        ToolDefinition(
            name = "reply_notification",
            description = "Send an inline direct reply to a notification that supports RemoteInput (e.g. messaging apps).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "key" to prop("string", "Notification key from list_notifications"),
                    "text" to prop("string", "Reply message text"),
                ),
                required = listOf("key", "text"),
            ),
            handler = { args ->
                val key = args.str("key") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'key'")
                val text = args.str("text") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'text'")
                replyNotification(key, text)
            },
        ),
    )

    private fun listNotifications(): ToolExecutionResult {
        val service = AgyNotificationService.instance
            ?: return ToolExecutionResult.error("Notification Listener is not enabled. Enable Agy Mobile Notifications in Setup.")
        val items = service.listActiveNotifications()
        val payload = buildJsonObject {
            put("count", items.size)
            put(
                "notifications",
                buildJsonArray {
                    for (n in items) {
                        add(
                            buildJsonObject {
                                put("key", n.key)
                                put("packageName", n.packageName)
                                put("title", n.title)
                                put("text", n.text)
                                if (n.subText.isNotEmpty()) put("subText", n.subText)
                                put("postTime", n.postTime)
                                put("isOngoing", n.isOngoing)
                                put("canReply", n.canReply)
                            },
                        )
                    }
                },
            )
        }
        return ToolExecutionResult.text(payload.toString())
    }

    private fun dismissNotification(key: String): ToolExecutionResult {
        val service = AgyNotificationService.instance
            ?: return ToolExecutionResult.error("Notification Listener is not enabled.")
        return if (service.dismissByKey(key)) {
            ToolExecutionResult.text("Dismissed notification: $key")
        } else {
            ToolExecutionResult.error("Failed to dismiss notification: $key")
        }
    }

    private fun replyNotification(key: String, text: String): ToolExecutionResult {
        val service = AgyNotificationService.instance
            ?: return ToolExecutionResult.error("Notification Listener is not enabled.")
        return service.replyToNotification(key, text).fold(
            onSuccess = { ToolExecutionResult.text("Replied to notification $key") },
            onFailure = { ToolExecutionResult.error(it.message ?: "Reply failed") },
        )
    }
}
