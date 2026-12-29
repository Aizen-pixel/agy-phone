package com.agyphone.assistant.data

import kotlinx.serialization.Serializable

@Serializable
data class ModelOption(
    val id: String,
    val label: String,
)

@Serializable
data class DiffSummary(
    val filesChanged: Int = 0,
    val additions: Int = 0,
    val deletions: Int = 0,
    val branch: String = "",
)

@Serializable
data class ConversationSummary(
    val id: String,
    val agyConversationId: String? = null,
    val title: String,
    val model: String,
    val cwd: String = "/root",
    val extraDirs: List<String> = emptyList(),
    val agent: String? = null,
    val pinned: Boolean = false,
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
    val diffSummary: DiffSummary? = null,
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

@Serializable
data class ProjectInfo(
    val name: String,
    val path: String,
    val location: String = "linux", // "linux" | "android" | "home"
    val isGit: Boolean = false,
    val branch: String = "",
    val modifiedCount: Int = 0,
)

@Serializable
data class WorkspaceFileEntry(
    val name: String,
    val path: String,
    val relativePath: String,
    val isDir: Boolean,
    val size: Long = 0L,
)

@Serializable
data class FileDiffItem(
    val path: String,
    val status: String,
    val additions: Int = 0,
    val deletions: Int = 0,
    val patch: String = "",
)

@Serializable
data class DiffSnapshot(
    val isGitRepo: Boolean = false,
    val cwd: String = "/root",
    val branch: String = "",
    val files: List<FileDiffItem> = emptyList(),
)

@Serializable
data class InstalledSkillInfo(
    val name: String,
    val description: String = "",
    val path: String = "",
    val scope: String = "global",
    val disableSlashCommand: Boolean = false,
)

@Serializable
data class RuleFileInfo(
    val name: String,
    val path: String,
    val scope: String = "global",
    val content: String = "",
)

@Serializable
data class PluginInfo(
    val name: String,
    val status: String = "installed",
    val description: String = "",
)

@Serializable
data class McpServerInfo(
    val name: String,
    val transport: String = "http",
    val target: String = "",
    val status: String = "configured",
)

@Serializable
data class CustomAgentInfo(
    val name: String,
    val description: String = "",
    val path: String = "",
)

@Serializable
data class CustomizationsSnapshot(
    val skills: List<InstalledSkillInfo> = emptyList(),
    val rules: List<RuleFileInfo> = emptyList(),
    val plugins: List<PluginInfo> = emptyList(),
    val mcpServers: List<McpServerInfo> = emptyList(),
    val agents: List<CustomAgentInfo> = emptyList(),
    val hooksCount: Int = 0,
)

@Serializable
data class ArtifactEntry(
    val name: String,
    val path: String,
    val kind: String = "markdown",
    val size: Long = 0L,
    val updatedAt: Long = 0L,
    val preview: String = "",
)

@Serializable
data class SwarmBoardMessage(
    val seq: Int = 0,
    val author: String = "",
    val text: String = "",
    val timestamp: String = "",
)

@Serializable
data class SwarmRosterEntry(
    val name: String,
    val model: String = "",
    val state: String = "",
)

@Serializable
data class SwarmBoardSnapshot(
    val active: Boolean = false,
    val title: String = "",
    val roster: List<SwarmRosterEntry> = emptyList(),
    val messages: List<SwarmBoardMessage> = emptyList(),
    val subagents: List<ToolActivity> = emptyList(),
)

@Serializable
data class TerminalResult(
    val ok: Boolean = true,
    val exitCode: Int = 0,
    val stdout: String = "",
    val stderr: String = "",
    val cwd: String = "/root",
    val durationMs: Long = 0L,
)

@Serializable
data class BtwResult(
    val prompt: String = "",
    val answer: String = "",
    val durationMs: Long = 0L,
)

@Serializable
data class MentionSuggestion(
    val kind: String, // "file" | "rule" | "skill" | "mcp"
    val label: String,
    val insertText: String,
    val subtitle: String = "",
)

@Serializable
data class SshHostEntry(
    val id: String = "",
    val name: String = "",
    val host: String = "",
    val user: String = "root",
    val port: Int = 22,
    val remotePath: String = "~",
)

@Serializable
data class AgentBackendInfo(
    val id: String,
    val name: String,
    val description: String = "",
    val binary: String = "",
    val npmPackage: String = "",
    val installed: Boolean = false,
    val version: String = "",
)

data class PendingQuestionItem(
    val question: String,
    val options: List<String>,
    val isMultiSelect: Boolean = false,
)

data class PendingUserQuestion(
    val id: String,
    val questions: List<PendingQuestionItem>,
)

data class InlineArtifactCardData(
    val id: String,
    val title: String,
    val kind: String = "plan", // "plan" | "walkthrough" | "report" | "widget"
    val markdown: String = "",
    val html: String? = null,
    val requestProceed: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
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
