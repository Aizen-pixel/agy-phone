package com.agyphone.assistant.ui.chat

import com.agyphone.assistant.data.InstalledSkillInfo

data class SlashCommandSpec(
    val command: String,
    val category: String,
    val description: String,
    val aliases: List<String> = emptyList(),
    val takesArgs: Boolean = false,
    val isLocalUiAction: Boolean = false,
    val isSkill: Boolean = false,
)

object SlashCommandCatalog {
    val BUILTIN_COMMANDS: List<SlashCommandSpec> = listOf(
        // Plan & Reason
        SlashCommandSpec("/plan", "Plan & Reason", "Explore codebase and draft a reviewable Implementation Plan", takesArgs = true),
        SlashCommandSpec("/grill-me", "Plan & Reason", "Interview you 1-by-1 with clickable option cards before building", takesArgs = true),
        SlashCommandSpec("/goal", "Plan & Reason", "Work autonomously until the goal is verified complete", takesArgs = true),
        SlashCommandSpec("/swarm", "Plan & Reason", "Spawn named swarm workers coordinating on a shared board", takesArgs = true),
        SlashCommandSpec("/swarm board", "Plan & Reason", "Open the live Swarm Board & Subagents panel", isLocalUiAction = true),
        SlashCommandSpec("/teamwork", "Plan & Reason", "Launch collaborative multi-agent team for large projects", takesArgs = true),
        SlashCommandSpec("/boost", "Plan & Reason", "Run multi-agent deep reasoning loop for hard bugs", takesArgs = true),
        SlashCommandSpec("/run-workflow", "Plan & Reason", "Write & run a parallel/staged Python orchestration workflow", takesArgs = true),

        // Delegate, Browser & Widgets
        SlashCommandSpec("/browser", "Tools & Automate", "Drive live in-app Chromium browser or open a URL / localhost", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/generative_ui", "Tools & Automate", "Render an interactive HTML/JS chart, diagram, or widget inline", takesArgs = true),
        SlashCommandSpec("/schedule", "Tools & Automate", "Schedule a one-shot timer or recurring prompt in this app", takesArgs = true),
        SlashCommandSpec("/automation", "Tools & Automate", "Open persistent Background Automations & Schedules manager", isLocalUiAction = true),
        SlashCommandSpec("/btw", "Tools & Automate", "Ask a quick background side question without interrupting chat", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/terminal", "Tools & Automate", "Open integrated Proot Linux Terminal panel", isLocalUiAction = true),

        // Workspace & Review
        SlashCommandSpec("/diff", "Workspace & Review", "Inspect uncommitted changes, git diffs, and commit/discard", isLocalUiAction = true),
        SlashCommandSpec("/artifact", "Workspace & Review", "Open Artifacts, Plans & HTML widgets review panel", isLocalUiAction = true),
        SlashCommandSpec("/projects", "Workspace & Review", "Switch or create projects in /root/projects & /sdcard/AgyProjects", isLocalUiAction = true),
        SlashCommandSpec("/add-dir", "Workspace & Review", "Add an extra directory to the active workspace", takesArgs = true, isLocalUiAction = true),

        // Conversations
        SlashCommandSpec("/new", "Conversations", "Start a fresh conversation", aliases = listOf("/clear"), isLocalUiAction = true),
        SlashCommandSpec("/compact", "Conversations", "Compact conversation context to free up tokens", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/fork", "Conversations", "Branch the active conversation into a parallel thread", aliases = listOf("/branch"), takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/rewind", "Conversations", "Roll back conversation history to an earlier turn", aliases = listOf("/undo"), isLocalUiAction = true),
        SlashCommandSpec("/resume", "Conversations", "Switch to another conversation in the side panel", aliases = listOf("/switch", "/conversation"), isLocalUiAction = true),
        SlashCommandSpec("/rename", "Conversations", "Rename the active conversation title", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/copy", "Conversations", "Copy last reply (or /copy btw for side answer)", takesArgs = true, isLocalUiAction = true),

        // Customize, Plugins & MCP
        SlashCommandSpec("/plugin", "Customize & MCP", "Manage Plugins, Skills, Rules & Marketplace", aliases = listOf("/plugins", "/marketplace"), isLocalUiAction = true),
        SlashCommandSpec("/mcp", "Customize & MCP", "Manage MCP servers (phone + custom servers)", isLocalUiAction = true),
        SlashCommandSpec("/agents", "Customize & MCP", "Switch custom agents and monitor active subagents", isLocalUiAction = true),
        SlashCommandSpec("/learn", "Customize & MCP", "Turn session corrections into reusable rules or skills", takesArgs = true),
        SlashCommandSpec("/agy-customizations", "Customize & MCP", "Create or explain rules, skills, plugins, hooks & MCP", takesArgs = true),
        SlashCommandSpec("/mcp-app-development", "Customize & MCP", "Build, theme, or package interactive MCP App plugins", takesArgs = true),
        SlashCommandSpec("/migrate-agent-settings", "Customize & MCP", "Import skills/MCP/rules from Claude Code, Cursor, or Codex"),
        SlashCommandSpec("/antigravity-guide", "Customize & MCP", "Ask official Antigravity docs about features, plans & models", takesArgs = true),

        // Configure & Account
        SlashCommandSpec("/model", "Configure & Account", "Open Model selector (or /model <name>)", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/effort", "Configure & Account", "Set reasoning effort (low, medium, high, xhigh)", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/permissions", "Configure & Account", "Switch tool permissions (turbo, auto, accept-edits, plan)", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/thinking", "Configure & Account", "Toggle full thinking stream (/thinking on|off)", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/context", "Configure & Account", "Open Context Window token breakdown", isLocalUiAction = true),
        SlashCommandSpec("/usage", "Configure & Account", "View live 5-hour & weekly model quotas", aliases = listOf("/quota"), isLocalUiAction = true),
        SlashCommandSpec("/credits", "Configure & Account", "View AI credits & quota info", isLocalUiAction = true),
        SlashCommandSpec("/voice", "Configure & Account", "Toggle voice dictation or live hands-free (/voice live|dictate)", aliases = listOf("/record"), takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/theme", "Configure & Account", "Switch Antigravity color theme (Carbon, AMOLED, Midnight, Tokyo)", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/remote-control", "Configure & Account", "Manage agy remote-control daemon & SSH hosts", takesArgs = true, isLocalUiAction = true),
        SlashCommandSpec("/changelog", "Configure & Account", "View Antigravity CLI release notes", isLocalUiAction = true),
        SlashCommandSpec("/update", "Configure & Account", "Check & run agy CLI update", isLocalUiAction = true),
        SlashCommandSpec("/config", "Configure & Account", "Open Agy Mobile Settings", aliases = listOf("/settings"), isLocalUiAction = true),
        SlashCommandSpec("/logout", "Configure & Account", "Sign out of Google Antigravity account", isLocalUiAction = true),
        SlashCommandSpec("/help", "Configure & Account", "Browse all slash commands & Antigravity features", isLocalUiAction = true),
    )

    fun mergedCatalog(skills: List<InstalledSkillInfo>): List<SlashCommandSpec> {
        val existingNames = BUILTIN_COMMANDS.flatMap { listOf(it.command) + it.aliases }.toSet()
        val skillCmds = skills
            .filter { !it.disableSlashCommand && it.name.isNotBlank() }
            .mapNotNull { skill ->
                val cmd = "/${skill.name.trim()}"
                if (cmd in existingNames) return@mapNotNull null
                SlashCommandSpec(
                    command = cmd,
                    category = "Installed Skills",
                    description = skill.description.ifBlank { "Activate ${skill.name} skill" },
                    takesArgs = true,
                    isSkill = true,
                )
            }
        return BUILTIN_COMMANDS + skillCmds
    }

    /**
     * Extract the active leading slash token (supports chaining like "/plan /gr").
     * Returns null if user is not currently typing a leading slash command.
     */
    fun extractActiveSlashQuery(input: String): String? {
        if (!input.startsWith("/")) return null
        val trimmedStart = input.trimStart()
        val tokens = trimmedStart.split(Regex("\\s+"))
        if (tokens.isEmpty()) return null
        // Every preceding token must be a /command to allow chained autocomplete
        val last = tokens.last()
        val preceding = tokens.dropLast(1)
        if (preceding.any { !it.startsWith("/") }) return null
        if (input.endsWith(" ")) return null
        return if (last.startsWith("/")) last else null
    }

    /**
     * Extract active @mention query at the end of input (e.g. "@file" or "check @rul").
     */
    fun extractActiveMentionQuery(input: String): String? {
        if (input.isEmpty() || input.endsWith(" ") || input.endsWith("\n")) return null
        val idx = input.lastIndexOf('@')
        if (idx < 0) return null
        if (idx > 0 && !input[idx - 1].isWhitespace()) return null
        val q = input.substring(idx + 1)
        return if (q.contains(" ") || q.contains("\n")) null else q
    }

    fun filterCommands(query: String, skills: List<InstalledSkillInfo>): List<SlashCommandSpec> {
        val q = query.trim().lowercase()
        val all = mergedCatalog(skills)
        if (q == "/" || q.isEmpty()) return all
        return all.filter { spec ->
            spec.command.lowercase().contains(q) ||
                spec.aliases.any { it.lowercase().contains(q) } ||
                spec.description.lowercase().contains(q.removePrefix("/"))
        }
    }
}
