package com.agyphone.assistant.tools

import com.agyphone.assistant.browser.InAppBrowserController
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class BuiltInBrowserTools(
    private val browser: InAppBrowserController,
) {
    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "browser_open",
            description = "Open a URL (including http://localhost:<port>) in Agy Mobile's live built-in Chromium browser and return the page title, visible text, and interactive element IDs.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "url" to prop("string", "Target URL (e.g. https://example.com or http://localhost:3000)"),
                    "show_ui" to prop("boolean", "Whether to pop open the live browser sheet immediately (default true)"),
                ),
                required = listOf("url"),
            ),
            showsAutomationStatus = true,
        ) { args ->
            val url = args.str("url")?.trim().orEmpty()
            if (url.isEmpty()) return@ToolDefinition ToolExecutionResult.error("url is required")
            val showUi = args.bool("show_ui", default = true)
            val snap = browser.openUrl(url, showSheet = showUi)
            val out = buildJsonObject {
                put("url", snap.url)
                put("title", snap.title)
                put("elements", snap.elementsJson)
                put("textExcerpt", snap.textExcerpt)
            }.toString()
            ToolExecutionResult.text(out)
        },
        ToolDefinition(
            name = "browser_get_state",
            description = "Read the current URL, title, interactive DOM elements (data-agy-id), and visible text of Agy Mobile's built-in browser.",
            inputSchema = objectSchema(),
        ) {
            val snap = browser.getPageState()
            val out = buildJsonObject {
                put("url", snap.url)
                put("title", snap.title)
                put("elements", snap.elementsJson)
                put("textExcerpt", snap.textExcerpt)
            }.toString()
            ToolExecutionResult.text(out)
        },
        ToolDefinition(
            name = "browser_click",
            description = "Click an element in Agy Mobile's built-in browser by its data-agy-id (e.g. 'e3') or CSS selector.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "selector" to prop("string", "data-agy-id (e.g. 'e3') or CSS selector"),
                ),
                required = listOf("selector"),
            ),
            showsAutomationStatus = true,
        ) { args ->
            val sel = args.str("selector")?.trim().orEmpty()
            if (sel.isEmpty()) return@ToolDefinition ToolExecutionResult.error("selector is required")
            ToolExecutionResult.text(browser.clickElement(sel))
        },
        ToolDefinition(
            name = "browser_type",
            description = "Type text into an input or textarea in Agy Mobile's built-in browser by data-agy-id or CSS selector.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "selector" to prop("string", "data-agy-id (e.g. 'e5') or CSS selector"),
                    "text" to prop("string", "Text to enter"),
                    "submit" to prop("boolean", "Submit form or press Enter after typing (default false)"),
                ),
                required = listOf("selector", "text"),
            ),
            showsAutomationStatus = true,
        ) { args ->
            val sel = args.str("selector")?.trim().orEmpty()
            val txt = args.str("text") ?: ""
            if (sel.isEmpty()) return@ToolDefinition ToolExecutionResult.error("selector is required")
            val submit = args.bool("submit", default = false)
            ToolExecutionResult.text(browser.typeInto(sel, txt, submit))
        },
        ToolDefinition(
            name = "browser_eval_js",
            description = "Execute JavaScript inside Agy Mobile's built-in browser and return the JSON-serialized result.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "script" to prop("string", "JavaScript snippet to evaluate"),
                ),
                required = listOf("script"),
            ),
        ) { args ->
            val script = args.str("script")?.trim().orEmpty()
            if (script.isEmpty()) return@ToolDefinition ToolExecutionResult.error("script is required")
            ToolExecutionResult.text(browser.evalJs(script))
        },
        ToolDefinition(
            name = "browser_screenshot",
            description = "Capture a visual PNG screenshot of Agy Mobile's built-in browser viewport.",
            inputSchema = objectSchema(),
        ) {
            val (b64, file) = browser.captureScreenshot()
            ToolExecutionResult(
                content = listOf(
                    McpContentBlock.Text(
                        buildJsonObject {
                            put("url", browser.currentUrl.value)
                            put("title", browser.pageTitle.value)
                            put("savedPath", file.absolutePath)
                        }.toString()
                    ),
                    McpContentBlock.Image(b64, "image/png"),
                )
            )
        },
        ToolDefinition(
            name = "browser_console_logs",
            description = "Read recent JavaScript console logs and errors captured from Agy Mobile's built-in browser.",
            inputSchema = objectSchema(),
        ) {
            val arr = buildJsonArray {
                browser.consoleLogs.value.takeLast(50).forEach { entry ->
                    add(
                        buildJsonObject {
                            put("level", entry.level)
                            put("message", entry.message)
                            put("source", entry.source)
                            put("timestamp", entry.timestamp)
                        }
                    )
                }
            }
            ToolExecutionResult.text(arr.toString())
        },
    )
}
