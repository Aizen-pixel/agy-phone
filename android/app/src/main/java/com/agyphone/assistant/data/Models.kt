package com.agyphone.assistant.data

import kotlinx.serialization.Serializable

@Serializable
data class ModelOption(
    val id: String,
    val label: String,
)

@Serializable
data class ConversationSummary(
    val id: String,
    val agyConversationId: String? = null,
    val title: String,
    val model: String,
    val updatedAt: Long,
    val messageCount: Int,
)

@Serializable
data class ToolActivity(
    val stepIndex: Int,
    val name: String,
    val state: String,
    val params: String = "",
    val output: String = "",
    val durationSeconds: Double? = null,
)

@Serializable
data class ChatAttachment(
    val id: String = "",
    val path: String,
    val name: String,
    val mime: String,
    val size: Long = 0L,
    val isImage: Boolean = false,
    val localUri: String? = null,
)

@Serializable
data class ChatMessage(
    val id: String,
    val role: String,
    val text: String,
    val tools: List<ToolActivity> = emptyList(),
    val attachments: List<ChatAttachment> = emptyList(),
    val durationSeconds: Double? = null,
    val thinkingSummary: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
)

@Serializable
data class ConversationUsage(
    val contextTokens: Long = 0L,
    val contextLimit: Long = 1_000_000L,
    val contextPercent: Float = 0f,
    val inputTokens: Long = 0L,
    val outputTokens: Long = 0L,
    val thinkingTokens: Long = 0L,
    val cacheReadTokens: Long = 0L,
    val totalTokens: Long = 0L,
    val turns: Int = 0,
    val toolCalls: Int = 0,
)

@Serializable
data class QuotaBucket(
    val group: String,
    val metric: String,
    val percentRemaining: Int,
    val resetAt: String = "",
)

@Serializable
data class UsageSnapshot(
    val quotas: List<QuotaBucket> = emptyList(),
    val permissionMode: String = "turbo",
    val conversationUsage: ConversationUsage = ConversationUsage(),
    val totalConversations: Int = 0,
    val totalMessages: Int = 0,
    val totalTokens: Long = 0L,
    val totalToolCalls: Int = 0,
)

@Serializable
data class BridgeHealth(
    val ok: Boolean,
    val agyVersion: String?,
    val whisperUp: Boolean,
    val phoneMcpUp: Boolean,
)

@Serializable
data class AuthStatus(
    val signedIn: Boolean = true,
    val account: String? = null,
    val message: String = "",
    val pendingAuthUrl: String? = null,
    val checked: Boolean = false,
)

enum class ConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
}

enum class VoiceLoopState {
    IDLE,
    LISTENING,
    TRANSCRIBING,
    THINKING,
    SPEAKING,
}

data class TapEvent(
    val x: Float,
    val y: Float,
    val timestamp: Long = System.currentTimeMillis(),
)
