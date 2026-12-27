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
)

@Serializable
data class ChatMessage(
    val id: String,
    val role: String,
    val text: String,
    val tools: List<ToolActivity> = emptyList(),
    val timestamp: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false,
)

@Serializable
data class BridgeHealth(
    val ok: Boolean,
    val agyVersion: String?,
    val whisperUp: Boolean,
    val phoneMcpUp: Boolean,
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
