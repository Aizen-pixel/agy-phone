package com.agyphone.assistant.tools

import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.InlineArtifactCardData
import com.agyphone.assistant.data.PendingQuestionItem
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.UUID

class AntigravityUiTools {

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "ask_user_question",
            description = "Present interactive clickable multiple-choice question card(s) directly inside Agy Mobile's Chat UI (use for /grill-me and any user clarifications) and wait for the user's answer.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "questions" to buildJsonObject {
                        put("type", "array")
                        put("description", "List of questions with clickable options")
                        put(
                            "items",
                            objectSchema(
                                properties = mapOf(
                                    "question" to prop("string", "Question prompt"),
                                    "options" to buildJsonObject {
                                        put("type", "array")
                                        put("items", buildJsonObject { put("type", "string") })
                                    },
                                    "is_multi_select" to prop("boolean", "Allow selecting multiple options"),
                                ),
                                required = listOf("question", "options"),
                            ),
                        )
                    },
                ),
                required = listOf("questions"),
            ),
        ) { args ->
            val rawQs = runCatching { args["questions"]?.jsonArray }.getOrNull()
                ?: return@ToolDefinition ToolExecutionResult.error("questions array is required")
            val parsed = rawQs.mapNotNull { el ->
                val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val q = obj.str("question")?.trim().orEmpty()
                val opts = runCatching {
                    obj["options"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull?.trim() }
                        ?.filter { it.isNotEmpty() }
                }.getOrNull().orEmpty()
                if (q.isEmpty() || opts.isEmpty()) return@mapNotNull null
                PendingQuestionItem(
                    question = q,
                    options = opts,
                    isMultiSelect = obj.bool("is_multi_select", default = false),
                )
            }
            if (parsed.isEmpty()) {
                return@ToolDefinition ToolExecutionResult.error("At least one valid question with options is required")
            }
            val answer = AppBus.awaitUserQuestion(parsed)
            ToolExecutionResult.text(answer)
        },
        ToolDefinition(
            name = "present_artifact",
            description = "Render a rich Markdown Implementation Plan, Walkthrough, or Report artifact card inline in Agy Mobile chat with an optional Proceed button.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "title" to prop("string", "Artifact title"),
                    "markdown" to prop("string", "Full Markdown content"),
                    "kind" to prop("string", "Artifact category", listOf("plan", "walkthrough", "report")),
                    "request_proceed" to prop("boolean", "Show a Proceed approval button (default true for plans)"),
                ),
                required = listOf("title", "markdown"),
            ),
        ) { args ->
            val title = args.str("title")?.trim().orEmpty().ifEmpty { "Artifact" }
            val md = args.str("markdown")?.trim().orEmpty()
            val kind = args.str("kind")?.trim().orEmpty().ifEmpty { "plan" }
            val reqProceed = args.bool("request_proceed", default = kind == "plan")
            val card = InlineArtifactCardData(
                id = UUID.randomUUID().toString().take(8),
                title = title,
                kind = kind,
                markdown = md,
                html = null,
                requestProceed = reqProceed,
            )
            AppBus.publishInlineArtifact(card)
            ToolExecutionResult.text("Presented $kind artifact '$title' inline in Agy Mobile chat.")
        },
        ToolDefinition(
            name = "render_generative_ui",
            description = "Render an interactive dark-themed HTML/CSS/JS widget (chart, diagram, calculator, visual explainer) inline inside Agy Mobile chat.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "title" to prop("string", "Widget title"),
                    "html" to prop("string", "Complete self-contained HTML/CSS/JS document"),
                ),
                required = listOf("title", "html"),
            ),
        ) { args ->
            val title = args.str("title")?.trim().orEmpty().ifEmpty { "Interactive Widget" }
            val html = args.str("html")?.trim().orEmpty()
            if (html.isEmpty()) return@ToolDefinition ToolExecutionResult.error("html content is required")
            val card = InlineArtifactCardData(
                id = UUID.randomUUID().toString().take(8),
                title = title,
                kind = "widget",
                markdown = "",
                html = html,
                requestProceed = false,
            )
            AppBus.publishInlineArtifact(card)
            ToolExecutionResult.text("Rendered interactive HTML widget '$title' inline in Agy Mobile chat.")
        },
        ToolDefinition(
            name = "manage_schedule",
            description = "Create, list, toggle, or delete persistent background /schedule timers and recurring /automation prompts on Android.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "action" to prop("string", "Action to perform", listOf("create", "list", "delete", "toggle")),
                    "id" to prop("string", "Job ID (for delete/toggle)"),
                    "title" to prop("string", "Short title for the scheduled task"),
                    "prompt" to prop("string", "Prompt to execute when triggered"),
                    "delay_minutes" to prop("integer", "Minutes until first run (default 5)"),
                    "repeat_minutes" to prop("integer", "Repeat interval in minutes (0 = one-shot timer)"),
                    "enabled" to prop("boolean", "Enabled state for toggle"),
                ),
                required = listOf("action"),
            ),
        ) { args ->
            val scheduler = AppContainer.automationScheduler
            when (args.str("action")?.lowercase()) {
                "create" -> {
                    val prompt = args.str("prompt")?.trim().orEmpty()
                    if (prompt.isEmpty()) return@ToolDefinition ToolExecutionResult.error("prompt is required")
                    val title = args.str("title")?.trim().orEmpty().ifEmpty { prompt.take(36) }
                    val delayMin = args.int("delay_minutes") ?: 5
                    val repeatMin = args.int("repeat_minutes") ?: 0
                    val created = scheduler.addJob(title, prompt, delayMin, repeatMin)
                    ToolExecutionResult.text(
                        "Scheduled '${created.title}' (id=${created.id}) in ${delayMin}m" +
                            if (repeatMin > 0) ", repeating every ${repeatMin}m." else " (one-shot)."
                    )
                }
                "list" -> {
                    val arr = buildJsonArray {
                        scheduler.jobs.value.forEach { j ->
                            add(
                                buildJsonObject {
                                    put("id", j.id)
                                    put("title", j.title)
                                    put("prompt", j.prompt)
                                    put("enabled", j.enabled)
                                    put("repeatMinutes", j.repeatMinutes)
                                    put("nextRunAtMs", j.nextRunAtMs)
                                    put("lastResult", j.lastResult)
                                }
                            )
                        }
                    }
                    ToolExecutionResult.text(arr.toString())
                }
                "delete" -> {
                    val id = args.str("id")?.trim().orEmpty()
                    if (id.isEmpty()) return@ToolDefinition ToolExecutionResult.error("id is required")
                    scheduler.deleteJob(id)
                    ToolExecutionResult.text("Deleted scheduled job $id")
                }
                "toggle" -> {
                    val id = args.str("id")?.trim().orEmpty()
                    if (id.isEmpty()) return@ToolDefinition ToolExecutionResult.error("id is required")
                    val enabled = args.bool("enabled", default = true)
                    scheduler.toggleJob(id, enabled)
                    ToolExecutionResult.text("Updated job $id enabled=$enabled")
                }
                else -> ToolExecutionResult.error("Unsupported action")
            }
        },
    )
}
