package com.agyphone.assistant.tools

import android.content.Context
import android.graphics.Bitmap
import android.os.Environment
import android.util.Base64
import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.services.AgyAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class ScreenTools(private val context: Context) {

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "get_screen_tree",
            description = "Inspect the current on-screen UI hierarchy via Android Accessibility Service. Returns an indexed compact list of nodes with id, text, desc, resId, className, bounds, clickable, editable, and scrollable.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "includeInvisible" to prop("boolean", "Include nodes not currently visible to user (default false)"),
                ),
            ),
            showsAutomationStatus = true,
            handler = { args -> getScreenTree(args.bool("includeInvisible", false)) },
        ),
        ToolDefinition(
            name = "capture_screenshot",
            description = "Capture a screenshot of the current screen (hiding the floating overlay briefly), save PNG to /sdcard/AgyPhone/screenshots/, and return both the file path and an inline PNG image.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "savePath" to prop("string", "Optional custom output file path for the PNG"),
                ),
            ),
            showsAutomationStatus = true,
            handler = { args -> captureScreenshot(args.str("savePath")) },
        ),
        ToolDefinition(
            name = "tap",
            description = "Tap the screen at pixel coordinates (x, y).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "x" to prop("number", "X coordinate in pixels"),
                    "y" to prop("number", "Y coordinate in pixels"),
                ),
                required = listOf("x", "y"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val x = args.float("x") ?: return@ToolDefinition ToolExecutionResult.error("Missing required 'x'")
                val y = args.float("y") ?: return@ToolDefinition ToolExecutionResult.error("Missing required 'y'")
                tap(x, y)
            },
        ),
        ToolDefinition(
            name = "tap_node",
            description = "Tap the center of a UI node by its integer nodeId returned from the most recent get_screen_tree call.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "nodeId" to prop("integer", "Node id from get_screen_tree"),
                ),
                required = listOf("nodeId"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val nodeId = args.int("nodeId")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing required 'nodeId'")
                tapNode(nodeId)
            },
        ),
        ToolDefinition(
            name = "long_press",
            description = "Long-press at pixel coordinates (x, y) for durationMs (default 700ms).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "x" to prop("number", "X coordinate in pixels"),
                    "y" to prop("number", "Y coordinate in pixels"),
                    "durationMs" to prop("integer", "Press duration in milliseconds (default 700)"),
                ),
                required = listOf("x", "y"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val x = args.float("x") ?: return@ToolDefinition ToolExecutionResult.error("Missing required 'x'")
                val y = args.float("y") ?: return@ToolDefinition ToolExecutionResult.error("Missing required 'y'")
                val duration = args.long("durationMs") ?: 700L
                longPress(x, y, duration)
            },
        ),
        ToolDefinition(
            name = "swipe",
            description = "Swipe from (startX, startY) to (endX, endY) over durationMs (default 300ms).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "startX" to prop("number", "Start X coordinate in pixels"),
                    "startY" to prop("number", "Start Y coordinate in pixels"),
                    "endX" to prop("number", "End X coordinate in pixels"),
                    "endY" to prop("number", "End Y coordinate in pixels"),
                    "durationMs" to prop("integer", "Swipe duration in milliseconds (default 300)"),
                ),
                required = listOf("startX", "startY", "endX", "endY"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val sx = args.float("startX") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'startX'")
                val sy = args.float("startY") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'startY'")
                val ex = args.float("endX") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'endX'")
                val ey = args.float("endY") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'endY'")
                val duration = args.long("durationMs") ?: 300L
                swipe(sx, sy, ex, ey, duration)
            },
        ),
        ToolDefinition(
            name = "scroll",
            description = "Scroll the screen in the specified content direction: up, down, left, or right.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "direction" to prop(
                        "string",
                        "Content scroll direction",
                        listOf("up", "down", "left", "right"),
                    ),
                ),
                required = listOf("direction"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val dir = args.str("direction")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'direction'")
                scroll(dir)
            },
        ),
        ToolDefinition(
            name = "type_text",
            description = "Type text into a specific nodeId (from get_screen_tree) or the currently focused editable field.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "text" to prop("string", "Text to enter"),
                    "nodeId" to prop("integer", "Optional nodeId from get_screen_tree"),
                    "clearFirst" to prop("boolean", "Clear existing text before typing (default false)"),
                ),
                required = listOf("text"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val text = args.str("text") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'text'")
                val nodeId = args.int("nodeId")
                val clearFirst = args.bool("clearFirst", false)
                typeText(text, nodeId, clearFirst)
            },
        ),
        ToolDefinition(
            name = "global_action",
            description = "Trigger an Android global system navigation action.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "action" to prop(
                        "string",
                        "Global system action name",
                        listOf("home", "back", "recents", "notifications", "quick_settings", "power_dialog", "lock_screen"),
                    ),
                ),
                required = listOf("action"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val action = args.str("action")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'action'")
                globalAction(action)
            },
        ),
    )

    private fun requireAccessibility(): AgyAccessibilityService? = AgyAccessibilityService.instance

    private fun getScreenTree(includeInvisible: Boolean): ToolExecutionResult {
        val service = requireAccessibility()
            ?: return ToolExecutionResult.error("Accessibility Service is not enabled. Enable Agy Mobile UI Automation in Setup.")

        val (width, height) = service.getScreenSize()
        val nodes = service.getScreenTree(includeInvisible)
        val payload = buildJsonObject {
            put("screenWidth", width)
            put("screenHeight", height)
            put("nodeCount", nodes.size)
            put(
                "nodes",
                buildJsonArray {
                    for (n in nodes) {
                        add(
                            buildJsonObject {
                                put("id", n.id)
                                if (n.text.isNotEmpty()) put("text", n.text)
                                if (n.desc.isNotEmpty()) put("desc", n.desc)
                                if (n.resId.isNotEmpty()) put("resId", n.resId)
                                put("className", n.className)
                                put(
                                    "bounds",
                                    buildJsonObject {
                                        put("left", n.bounds.left)
                                        put("top", n.bounds.top)
                                        put("right", n.bounds.right)
                                        put("bottom", n.bounds.bottom)
                                        put("centerX", n.bounds.centerX())
                                        put("centerY", n.bounds.centerY())
                                    },
                                )
                                if (n.clickable) put("clickable", true)
                                if (n.editable) put("editable", true)
                                if (n.scrollable) put("scrollable", true)
                                if (n.packageName.isNotEmpty()) put("packageName", n.packageName)
                            },
                        )
                    }
                },
            )
        }
        return ToolExecutionResult.text(payload.toString())
    }

    private suspend fun captureScreenshot(savePath: String?): ToolExecutionResult {
        val service = requireAccessibility()
            ?: return ToolExecutionResult.error("Accessibility Service is not enabled. Enable Agy Mobile UI Automation in Setup.")

        val bitmapResult = AppBus.withOverlayHidden(delayMs = 150L) {
            service.captureScreenshotBitmap()
        }
        val bitmap = bitmapResult.getOrElse { err ->
            return ToolExecutionResult.error("Screenshot failed: ${err.message}")
        }

        return withContext(Dispatchers.IO) {
            try {
                val outputFile = resolveOutputFile(
                    requestedPath = savePath,
                    subDirName = "screenshots",
                    defaultName = "screen_${System.currentTimeMillis()}.png",
                )
                FileOutputStream(outputFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                }

                // Scale down for efficient base64 transfer to LLM while preserving clarity
                val maxWidth = 720
                val scaled = if (bitmap.width > maxWidth) {
                    val ratio = maxWidth.toFloat() / bitmap.width.toFloat()
                    val newHeight = (bitmap.height * ratio).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(bitmap, maxWidth, newHeight, true)
                } else {
                    bitmap
                }

                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.PNG, 90, baos)
                val base64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                if (scaled !== bitmap) scaled.recycle()

                val summary = buildJsonObject {
                    put("savedPath", outputFile.absolutePath)
                    put("width", bitmap.width)
                    put("height", bitmap.height)
                }.toString()

                ToolExecutionResult(
                    content = listOf(
                        McpContentBlock.Text(summary),
                        McpContentBlock.Image(dataBase64 = base64, mimeType = "image/png"),
                    ),
                )
            } catch (e: Exception) {
                ToolExecutionResult.error("Failed to save/encode screenshot: ${e.message}")
            } finally {
                bitmap.recycle()
            }
        }
    }

    private suspend fun tap(x: Float, y: Float): ToolExecutionResult {
        val service = requireAccessibility()
            ?: return ToolExecutionResult.error("Accessibility Service is not enabled.")
        AppBus.emitTap(x, y)
        val ok = AppBus.withOverlayHidden(delayMs = 80L) {
            service.performTap(x, y)
        }
        return if (ok) {
            ToolExecutionResult.text("Tapped (${x.toInt()}, ${y.toInt()})")
        } else {
            ToolExecutionResult.error("Tap gesture was cancelled or rejected at (${x.toInt()}, ${y.toInt()})")
        }
    }

    private suspend fun tapNode(nodeId: Int): ToolExecutionResult {
        val service = requireAccessibility()
            ?: return ToolExecutionResult.error("Accessibility Service is not enabled.")
        val cached = service.getCachedNode(nodeId)
            ?: return ToolExecutionResult.error("Unknown nodeId $nodeId. Run get_screen_tree first.")
        val cx = cached.bounds.centerX().toFloat()
        val cy = cached.bounds.centerY().toFloat()
        AppBus.emitTap(cx, cy)
        val ok = AppBus.withOverlayHidden(delayMs = 80L) {
            service.performTap(cx, cy)
        }
        return if (ok) {
            ToolExecutionResult.text(
                "Tapped node #$nodeId (${cached.text.ifEmpty { cached.desc.ifEmpty { cached.className } }}) at (${cx.toInt()}, ${cy.toInt()})",
            )
        } else {
            ToolExecutionResult.error("Failed to tap node #$nodeId")
        }
    }

    private suspend fun longPress(x: Float, y: Float, durationMs: Long): ToolExecutionResult {
        val service = requireAccessibility()
            ?: return ToolExecutionResult.error("Accessibility Service is not enabled.")
        AppBus.emitTap(x, y)
        val ok = AppBus.withOverlayHidden(delayMs = 80L) {
            service.performLongPress(x, y, durationMs)
        }
        return if (ok) {
            ToolExecutionResult.text("Long-pressed (${x.toInt()}, ${y.toInt()}) for ${durationMs}ms")
        } else {
            ToolExecutionResult.error("Long-press gesture failed at (${x.toInt()}, ${y.toInt()})")
        }
    }

    private suspend fun swipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
    ): ToolExecutionResult {
        val service = requireAccessibility()
            ?: return ToolExecutionResult.error("Accessibility Service is not enabled.")
        val ok = AppBus.withOverlayHidden(delayMs = 60L) {
            service.performSwipe(startX, startY, endX, endY, durationMs)
        }
        return if (ok) {
            ToolExecutionResult.text(
                "Swiped (${startX.toInt()},${startY.toInt()}) -> (${endX.toInt()},${endY.toInt()}) in ${durationMs}ms",
            )
        } else {
            ToolExecutionResult.error("Swipe gesture failed")
        }
    }

    private suspend fun scroll(direction: String): ToolExecutionResult {
        val service = requireAccessibility()
            ?: return ToolExecutionResult.error("Accessibility Service is not enabled.")
        val (w, h) = service.getScreenSize()
        val cx = w * 0.5f
        val cy = h * 0.5f
        val (sx, sy, ex, ey) = when (direction.lowercase()) {
            "down" -> arrayOf(cx, h * 0.75f, cx, h * 0.25f)
            "up" -> arrayOf(cx, h * 0.25f, cx, h * 0.75f)
            "right" -> arrayOf(w * 0.75f, cy, w * 0.25f, cy)
            "left" -> arrayOf(w * 0.25f, cy, w * 0.75f, cy)
            else -> return ToolExecutionResult.error("Invalid scroll direction '$direction'. Use up, down, left, or right.")
        }
        val ok = AppBus.withOverlayHidden(delayMs = 60L) {
            service.performSwipe(sx, sy, ex, ey, 320L)
        }
        return if (ok) {
            ToolExecutionResult.text("Scrolled $direction")
        } else {
            ToolExecutionResult.error("Scroll $direction failed")
        }
    }

    private fun typeText(text: String, nodeId: Int?, clearFirst: Boolean): ToolExecutionResult {
        val service = requireAccessibility()
            ?: return ToolExecutionResult.error("Accessibility Service is not enabled.")
        return service.performTypeText(text, nodeId, clearFirst).fold(
            onSuccess = { ToolExecutionResult.text(it) },
            onFailure = { ToolExecutionResult.error(it.message ?: "Failed to type text") },
        )
    }

    private fun globalAction(action: String): ToolExecutionResult {
        val service = requireAccessibility()
            ?: return ToolExecutionResult.error("Accessibility Service is not enabled.")
        val ok = service.performNamedGlobalAction(action)
        return if (ok) {
            ToolExecutionResult.text("Performed global action: $action")
        } else {
            ToolExecutionResult.error("Global action '$action' failed or is unsupported")
        }
    }

    private fun resolveOutputFile(
        requestedPath: String?,
        subDirName: String,
        defaultName: String,
    ): File {
        if (!requestedPath.isNullOrBlank()) {
            val target = File(requestedPath)
            target.parentFile?.mkdirs()
            if (target.parentFile?.canWrite() == true) {
                return target
            }
        }
        val sdcardDir = File(Environment.getExternalStorageDirectory(), "AgyPhone/$subDirName")
        if (sdcardDir.exists() || sdcardDir.mkdirs()) {
            if (sdcardDir.canWrite()) {
                return File(sdcardDir, defaultName)
            }
        }
        val fallbackDir = File(context.getExternalFilesDir(null) ?: context.filesDir, "AgyPhone/$subDirName")
        fallbackDir.mkdirs()
        return File(fallbackDir, defaultName)
    }
}
