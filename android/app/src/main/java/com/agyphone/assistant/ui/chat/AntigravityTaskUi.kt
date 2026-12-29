package com.agyphone.assistant.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ToolActivity
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.StatusAmber
import com.agyphone.assistant.ui.theme.StatusGreen
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import com.agyphone.assistant.ui.theme.VividViolet
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos

internal data class ChecklistStepItem(
    val title: String,
    val status: String, // "done" | "in_progress" | "pending" | "failed" | "skipped"
)

internal data class CodeEditInspection(
    val filePath: String,
    val displayName: String,
    val verb: String, // "Edited" | "Created" | "Read" | "Ran"
    val addedLines: Int = 0,
    val removedLines: Int = 0,
    val diffLines: List<String> = emptyList(),
    val fullContent: String? = null,
    val rawParams: String = "",
    val rawOutput: String = "",
)

internal sealed class ParsedActivityRow {
    data class ImageRow(
        val verb: String, // "Analyzed" | "Captured" | "Generated"
        val displayName: String,
        val imageSpec: InlineImageSpec,
        val isActive: Boolean,
    ) : ParsedActivityRow()

    data class CodeFileRow(
        val inspection: CodeEditInspection,
        val isActive: Boolean,
    ) : ParsedActivityRow()

    data class GenericRow(
        val label: String,
        val tool: ToolActivity,
        val isActive: Boolean,
    ) : ParsedActivityRow()
}

private val IMG_EXT_RE = Regex("""\.(png|jpe?g|webp|gif|bmp)$""", RegexOption.IGNORE_CASE)

/**
 * Exact Desktop Antigravity 2x2 animated pulsing dot-matrix spinner
 * (matching the user's reference screenshot pixel-for-pixel).
 */
@Composable
internal fun AntigravityDotsSpinner(
    modifier: Modifier = Modifier,
    size: Dp = 14.dp,
    activeColor: Color = Color(0xFFF0EFF5),
    dimColor: Color = Color(0xFF4F4E59),
) {
    val infinite = rememberInfiniteTransition(label = "agyDots2x2")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 4f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "agyDotsPhase",
    )

    Canvas(modifier = modifier.size(size)) {
        val r = (this.size.minDimension * 0.165f)
        val c1 = this.size.minDimension * 0.28f
        val c2 = this.size.minDimension * 0.72f
        // Clockwise order: Top-Left, Top-Right, Bottom-Right, Bottom-Left
        val centers = listOf(
            Offset(c1, c1),
            Offset(c2, c1),
            Offset(c2, c2),
            Offset(c1, c2),
        )
        centers.forEachIndexed { idx, center ->
            val dist = ((phase - idx + 4f) % 4f)
            val wave = ((cos(dist * (PI / 2.0)).toFloat() + 1f) * 0.5f).coerceIn(0f, 1f)
            val blended = Color(
                red = dimColor.red + (activeColor.red - dimColor.red) * wave,
                green = dimColor.green + (activeColor.green - dimColor.green) * wave,
                blue = dimColor.blue + (activeColor.blue - dimColor.blue) * wave,
                alpha = 0.45f + 0.55f * wave,
            )
            drawCircle(color = blended, radius = r, center = center)
        }
    }
}

/**
 * Extract the latest `update_steps` checklist from a turn's tool list, if present.
 */
internal fun extractChecklistSteps(tools: List<ToolActivity>): List<ChecklistStepItem> {
    val lastStepsTool = tools.lastOrNull {
        it.name.equals("update_steps", ignoreCase = true) ||
            it.name.equals("todo_write", ignoreCase = true)
    } ?: return emptyList()

    val obj = parseJsonSafe(lastStepsTool.params) ?: return emptyList()
    val arr: JSONArray = obj.optJSONArray("steps") ?: obj.optJSONArray("todos") ?: return emptyList()
    val out = mutableListOf<ChecklistStepItem>()
    for (i in 0 until arr.length()) {
        val item = arr.optJSONObject(i) ?: continue
        val title = item.optString("title").ifBlank { item.optString("content") }.trim()
        val status = item.optString("status", "pending").trim().lowercase(Locale.ROOT)
        if (title.isNotBlank()) {
            out.add(ChecklistStepItem(title = title, status = status))
        }
    }
    return out
}

/**
 * Extract latest `update_focus` phrase from a turn's tool list, if present.
 */
internal fun extractLatestFocus(tools: List<ToolActivity>): String? {
    val t = tools.lastOrNull { it.name.equals("update_focus", ignoreCase = true) } ?: return null
    return parseJsonSafe(t.params)?.optString("focus")?.trim()?.takeIf { it.isNotBlank() }
}

/**
 * Convert tool activities into clickable Antigravity rows (Analyzed image, Edited file +N -M, etc.).
 */
internal fun extractClickableActivities(tools: List<ToolActivity>): List<ParsedActivityRow> {
    val rows = mutableListOf<ParsedActivityRow>()
    for (tool in tools) {
        val name = tool.name.trim()
        if (name.equals("update_steps", ignoreCase = true) ||
            name.equals("update_focus", ignoreCase = true)
        ) {
            continue
        }
        val stateUpper = tool.state.uppercase(Locale.ROOT)
        val isActive = stateUpper == "ACTIVE" || stateUpper == "RUNNING"
        val paramsObj = parseJsonSafe(tool.params)
        val outObj = parseJsonSafe(tool.output)

        // 1. Check for image capture / generation / analysis
        val pathParam = paramsObj?.optString("Path").orEmpty()
            .ifBlank { paramsObj?.optString("path").orEmpty() }
            .ifBlank { paramsObj?.optString("TargetFile").orEmpty() }
            .ifBlank { paramsObj?.optString("AbsolutePath").orEmpty() }

        val savedImgPath = outObj?.optString("savedPath").orEmpty().ifBlank {
            Regex("""((?:/sdcard|/storage|/root|/data)[^\s"'`)]+\.(?:png|jpe?g|webp))""", RegexOption.IGNORE_CASE)
                .find(tool.output)?.groupValues?.getOrNull(1).orEmpty()
        }

        val mcpToolName = if (name == "call_mcp_tool") {
            paramsObj?.optString("ToolName").orEmpty().ifBlank { paramsObj?.optString("tool_name").orEmpty() }
        } else {
            ""
        }

        if (mcpToolName == "capture_screenshot" || mcpToolName == "browser_screenshot") {
            val imgPath = savedImgPath.ifBlank { pathParam }
            if (imgPath.isNotBlank()) {
                val base = imgPath.substringAfterLast('/')
                rows.add(
                    ParsedActivityRow.ImageRow(
                        verb = "Captured",
                        displayName = base,
                        imageSpec = InlineImageSpec(path = imgPath, caption = base),
                        isActive = isActive,
                    )
                )
                continue
            }
        }

        if (name == "generate_image" ||
            (name == "invoke_subagent" && (paramsObj?.optString("TypeName")?.contains("image", ignoreCase = true) == true))
        ) {
            val imgPath = savedImgPath
            if (imgPath.isNotBlank()) {
                val base = imgPath.substringAfterLast('/')
                rows.add(
                    ParsedActivityRow.ImageRow(
                        verb = "Generated",
                        displayName = base,
                        imageSpec = InlineImageSpec(path = imgPath, caption = base),
                        isActive = isActive,
                    )
                )
                continue
            }
        }

        if ((name == "read_file" || name == "view_file") &&
            pathParam.isNotBlank() &&
            IMG_EXT_RE.containsMatchIn(pathParam)
        ) {
            val base = pathParam.substringAfterLast('/')
            rows.add(
                ParsedActivityRow.ImageRow(
                    verb = "Analyzed",
                    displayName = base,
                    imageSpec = InlineImageSpec(path = pathParam, caption = base),
                    isActive = isActive,
                )
            )
            continue
        }

        // 2. Check for code / file edits, writes, reads
        if (name in setOf("edit_file", "replace_file_content", "multi_replace_file_content", "write_file", "write_to_file")) {
            val fPath = pathParam.ifBlank { "file" }
            val base = fPath.substringAfterLast('/')
            val isCreate = name == "write_file" || name == "write_to_file"
            val (add, del, diffLines) = computeDiffFromToolParams(paramsObj, tool.output, isCreate)
            val content = paramsObj?.optString("Content")?.takeIf { it.isNotBlank() }
                ?: paramsObj?.optString("content")?.takeIf { it.isNotBlank() }
                ?: paramsObj?.optString("CodeContent")?.takeIf { it.isNotBlank() }
                ?: paramsObj?.optString("code_content")?.takeIf { it.isNotBlank() }
            rows.add(
                ParsedActivityRow.CodeFileRow(
                    inspection = CodeEditInspection(
                        filePath = fPath,
                        displayName = base,
                        verb = if (isCreate) "Created" else "Edited",
                        addedLines = add,
                        removedLines = del,
                        diffLines = diffLines,
                        fullContent = content,
                        rawParams = tool.params,
                        rawOutput = tool.output,
                    ),
                    isActive = isActive,
                )
            )
            continue
        }

        if ((name == "read_file" || name == "view_file") && pathParam.isNotBlank() && !pathParam.contains("/mcp/")) {
            val base = pathParam.substringAfterLast('/')
            rows.add(
                ParsedActivityRow.CodeFileRow(
                    inspection = CodeEditInspection(
                        filePath = pathParam,
                        displayName = base,
                        verb = "Read",
                        rawParams = tool.params,
                        rawOutput = tool.output,
                    ),
                    isActive = isActive,
                )
            )
            continue
        }

        // 3. Generic step row
        rows.add(
            ParsedActivityRow.GenericRow(
                label = humanizeToolStep(tool),
                tool = tool,
                isActive = isActive,
            )
        )
    }
    return rows
}

private fun firstNonBlankKey(obj: JSONObject, vararg keys: String): String {
    for (k in keys) {
        val v = obj.optString(k)
        if (v.isNotEmpty()) return v
    }
    return ""
}

private fun computeDiffFromToolParams(
    paramsObj: JSONObject?,
    output: String,
    isCreate: Boolean,
): Triple<Int, Int, List<String>> {
    val lines = mutableListOf<String>()
    var add = 0
    var del = 0

    if (paramsObj != null) {
        if (isCreate) {
            val content = firstNonBlankKey(paramsObj, "Content", "content", "CodeContent", "code_content", "text")
            if (content.isNotBlank()) {
                val contentLines = content.lines()
                add = contentLines.size
                contentLines.take(200).forEach { lines.add("+$it") }
            }
        } else {
            val edits = paramsObj.optJSONArray("Edits")
                ?: paramsObj.optJSONArray("edits")
                ?: paramsObj.optJSONArray("ReplacementChunks")
                ?: paramsObj.optJSONArray("replacement_chunks")
            if (edits != null) {
                for (i in 0 until edits.length()) {
                    val e = edits.optJSONObject(i) ?: continue
                    val target = firstNonBlankKey(e, "Target", "target", "TargetContent", "target_content", "old_str", "old_string", "old_text")
                    val repl = firstNonBlankKey(e, "Replacement", "replacement", "ReplacementContent", "replacement_content", "new_str", "new_string", "new_text")
                    appendEditPair(target, repl, lines) { a, d -> add += a; del += d }
                }
            } else {
                val target = firstNonBlankKey(paramsObj, "Target", "target", "TargetContent", "target_content", "old_str", "old_string", "old_text")
                val repl = firstNonBlankKey(paramsObj, "Replacement", "replacement", "ReplacementContent", "replacement_content", "new_str", "new_string", "new_text")
                appendEditPair(target, repl, lines) { a, d -> add += a; del += d }
            }
        }
    }

    // Fallback parse `(+21/-0 lines)` from tool output if params were truncated
    if (add == 0 && del == 0) {
        val m = Regex("""\(\+(\d+)/-(\d+)""").find(output)
        if (m != null) {
            add = m.groupValues[1].toIntOrNull() ?: 0
            del = m.groupValues[2].toIntOrNull() ?: 0
        }
    }

    return Triple(add, del, lines)
}

private fun appendEditPair(
    target: String,
    replacement: String,
    outLines: MutableList<String>,
    onCounts: (Int, Int) -> Unit,
) {
    if (target.isEmpty() && replacement.isEmpty()) return
    val oldL = if (target.isEmpty()) emptyList() else target.lines()
    val newL = if (replacement.isEmpty()) emptyList() else replacement.lines()

    // Trim common prefix & suffix so we show crisp minimal diff hunks
    var prefix = 0
    while (prefix < oldL.size && prefix < newL.size && oldL[prefix] == newL[prefix]) prefix++
    var suffix = 0
    while (suffix < oldL.size - prefix && suffix < newL.size - prefix &&
        oldL[oldL.size - 1 - suffix] == newL[newL.size - 1 - suffix]
    ) suffix++

    val removed = oldL.subList(prefix, oldL.size - suffix)
    val added = newL.subList(prefix, newL.size - suffix)
    onCounts(added.size, removed.size)

    if (outLines.isNotEmpty()) outLines.add("@@ … @@")
    if (prefix > 0) outLines.add(" ${oldL[prefix - 1]}")
    removed.take(80).forEach { outLines.add("-$it") }
    added.take(80).forEach { outLines.add("+$it") }
    if (suffix > 0) outLines.add(" ${oldL[oldL.size - suffix]}")
}

private fun parseJsonSafe(raw: String): JSONObject? {
    val t = raw.trim()
    if (!t.startsWith("{")) return null
    return runCatching { JSONObject(t) }.getOrNull()
}

/**
 * Exact Desktop Antigravity Task Checklist Card (matching media_1798474248009_01a72422.png).
 */
@Composable
internal fun AntigravityStepsCard(
    steps: List<ChecklistStepItem>,
    compact: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (steps.isEmpty()) return
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0A0A0D),
        border = BorderStroke(0.8.dp, Color(0xFF23222B)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp),
            modifier = Modifier.padding(
                horizontal = if (compact) 11.dp else 14.dp,
                vertical = if (compact) 9.dp else 12.dp,
            ),
        ) {
            steps.forEach { step ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (compact) 9.dp else 11.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    when (step.status) {
                        "done" -> Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = "Done",
                            tint = Color(0xFF7D7C88),
                            modifier = Modifier.size(if (compact) 14.dp else 16.dp),
                        )
                        "in_progress" -> AntigravityDotsSpinner(
                            size = if (compact) 14.dp else 15.dp,
                        )
                        "failed" -> Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Failed",
                            tint = EmergencyRed,
                            modifier = Modifier.size(if (compact) 14.dp else 16.dp),
                        )
                        else -> {
                            // Pending hollow ring (exact match to screenshot)
                            Canvas(modifier = Modifier.size(if (compact) 14.dp else 15.dp)) {
                                drawCircle(
                                    color = Color(0xFF6E6D79),
                                    radius = size.minDimension * 0.43f,
                                    style = Stroke(width = 1.25.dp.toPx()),
                                )
                            }
                        }
                    }

                    Text(
                        text = step.title,
                        color = when (step.status) {
                            "done", "skipped" -> Color(0xFF83828E)
                            "in_progress" -> Color(0xFFF4F3F9)
                            "failed" -> EmergencyRed
                            else -> Color(0xFFDAD9E3)
                        },
                        fontSize = if (compact) 12.sp else 13.5.sp,
                        fontWeight = when (step.status) {
                            "in_progress" -> FontWeight.SemiBold
                            else -> FontWeight.Normal
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/**
 * Exact Desktop Antigravity Clickable Activity Stream (matching media_1798474181118_ac813f99.jpg):
 * - Collapsible focus header ("Sharing ChatScreen UI components... 54s v")
 * - Clickable `Analyzed [img] file.png` -> opens ImageLightboxDialog
 * - Clickable `Edited [K] ChatScreen.kt +15 -15` -> opens ActivityFileInspectorSheet
 */
@Composable
internal fun AntigravityActivityStream(
    focusTitle: String,
    activities: List<ParsedActivityRow>,
    isStreaming: Boolean,
    elapsedSecs: Long,
    expanded: Boolean,
    compact: Boolean = false,
    onToggleExpanded: () -> Unit,
    onImageClick: (InlineImageSpec) -> Unit,
    onFileInspect: (CodeEditInspection) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (activities.isEmpty() && !isStreaming) return

    Column(
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        // Collapsible focus/activity header row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .clip(RoundedCornerShape(7.dp))
                .clickable(onClick = onToggleExpanded)
                .padding(vertical = 2.dp),
        ) {
            if (isStreaming) {
                AntigravityDotsSpinner(size = 12.dp)
                Spacer(Modifier.width(2.dp))
            }
            Text(
                text = focusTitle,
                color = if (isStreaming) Color(0xFFB5B4C2) else TextMuted,
                fontSize = if (compact) 11.5.sp else 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (isStreaming && elapsedSecs > 0L) {
                Text(
                    text = "${elapsedSecs}s",
                    color = TextMuted,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Toggle activity",
                tint = TextMuted,
                modifier = Modifier.size(15.dp),
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                verticalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 2.dp),
            ) {
                activities.forEach { row ->
                    when (row) {
                        is ParsedActivityRow.ImageRow -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable { onImageClick(row.imageSpec) }
                                    .padding(horizontal = 4.dp, vertical = 3.dp),
                            ) {
                                Text(row.verb, color = TextMuted, fontSize = if (compact) 11.5.sp else 12.5.sp)
                                Icon(
                                    imageVector = Icons.Rounded.Image,
                                    contentDescription = null,
                                    tint = VividViolet,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = row.displayName,
                                    color = Color(0xFFDCDCE5),
                                    fontSize = if (compact) 11.5.sp else 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }

                        is ParsedActivityRow.CodeFileRow -> {
                            val insp = row.inspection
                            val ext = insp.displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                            val (badgeText, badgeColor) = fileBadgeForExt(ext)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable { onFileInspect(insp) }
                                    .padding(horizontal = 4.dp, vertical = 3.dp),
                            ) {
                                Text(insp.verb, color = TextMuted, fontSize = if (compact) 11.5.sp else 12.5.sp)
                                Surface(
                                    color = badgeColor.copy(alpha = 0.16f),
                                    shape = RoundedCornerShape(4.dp),
                                ) {
                                    Text(
                                        text = badgeText,
                                        color = badgeColor,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                    )
                                }
                                Text(
                                    text = insp.displayName,
                                    color = Color(0xFFDCDCE5),
                                    fontSize = if (compact) 11.5.sp else 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                if (insp.addedLines > 0 || insp.removedLines > 0) {
                                    Text(
                                        text = "+${insp.addedLines}",
                                        color = StatusGreen,
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "-${insp.removedLines}",
                                        color = EmergencyRed,
                                        fontSize = 11.5.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }

                        is ParsedActivityRow.GenericRow -> {
                            ToolActivityRow(tool = row.tool, liveElapsedSecs = if (row.isActive) elapsedSecs else 0L)
                        }
                    }
                }
            }
        }
    }
}

private fun fileBadgeForExt(ext: String): Pair<String, Color> = when (ext) {
    "kt", "kts" -> "K" to VividViolet
    "js", "mjs", "cjs" -> "JS" to StatusAmber
    "ts", "tsx" -> "TS" to ElectricCyan
    "py" -> "PY" to ElectricCyan
    "md" -> "MD" to Color(0xFF93C5FD)
    "json" -> "{}" to StatusGreen
    "xml", "html" -> "<>" to Color(0xFFF59E0B)
    "sh", "bash" -> "$" to StatusGreen
    else -> "F" to TextSecondary
}

/**
 * Clickable Code/Diff Inspector Sheet opened when tapping any `Edited` / `Created` / `Read` file row!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActivityFileInspectorSheet(
    inspection: CodeEditInspection,
    onDismiss: () -> Unit,
) {
    val bridge = AppContainer.bridgeClient
    var tab by remember(inspection.filePath) {
        mutableIntStateOf(if (inspection.diffLines.isNotEmpty()) 0 else 1)
    }
    var liveContent by remember(inspection.filePath) { mutableStateOf(inspection.fullContent) }
    var loadingFile by remember(inspection.filePath) { mutableStateOf(false) }

    LaunchedEffect(tab, inspection.filePath) {
        if (tab == 1 && liveContent.isNullOrBlank()) {
            loadingFile = true
            // Try direct local file first, then bridge /workspace/file
            val local = runCatching {
                val f = File(inspection.filePath)
                if (f.isFile && f.canRead()) f.readText().take(128_000) else null
            }.getOrNull()
            if (!local.isNullOrBlank()) {
                liveContent = local
            } else {
                bridge.readWorkspaceFile("/root", inspection.filePath).onSuccess {
                    liveContent = it
                }.onFailure {
                    liveContent = inspection.rawOutput.ifBlank { "Could not read ${inspection.filePath}" }
                }
            }
            loadingFile = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = SurfaceDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(inspection.displayName, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        if (inspection.addedLines > 0 || inspection.removedLines > 0) {
                            Text("+${inspection.addedLines}", color = StatusGreen, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                            Text("-${inspection.removedLines}", color = EmergencyRed, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                    Text(
                        inspection.filePath,
                        color = TextMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = TextSecondary,
                    modifier = Modifier.size(22.dp).clip(CircleShape).clickable(onClick = onDismiss),
                )
            }

            if (inspection.diffLines.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 10.dp)) {
                    listOf("Changes" to 0, "Full File" to 1).forEach { (label, idx) ->
                        val sel = tab == idx
                        Surface(
                            color = if (sel) ElectricCyanContainer else SurfaceElevated,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, if (sel) ElectricCyan.copy(alpha = 0.5f) else SurfaceBorder),
                            modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { tab = idx },
                        ) {
                            Text(
                                text = label,
                                color = if (sel) ElectricCyan else TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = SurfaceBorder)
            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AmoledBlack)
                    .padding(10.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                if (tab == 0 && inspection.diffLines.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        inspection.diffLines.forEach { line ->
                            val bg = when {
                                line.startsWith("+") -> Color(0x2234A853)
                                line.startsWith("-") -> Color(0x22EA4335)
                                else -> Color.Transparent
                            }
                            val fg = when {
                                line.startsWith("+") -> StatusGreen
                                line.startsWith("-") -> EmergencyRed
                                line.startsWith("@@") -> ElectricCyan
                                else -> TextSecondary
                            }
                            Text(
                                text = line,
                                color = fg,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                lineHeight = 16.sp,
                                modifier = Modifier.fillMaxWidth().background(bg).padding(horizontal = 4.dp),
                            )
                        }
                    }
                } else if (loadingFile) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ElectricCyan, modifier = Modifier.size(22.dp))
                    }
                } else {
                    Text(
                        text = liveContent.orEmpty().ifBlank { "(Empty file)" },
                        color = TextSecondary,
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}
