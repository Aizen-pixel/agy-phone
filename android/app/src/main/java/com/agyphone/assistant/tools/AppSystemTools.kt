package com.agyphone.assistant.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AppSystemTools(private val context: Context) {

    fun definitions(): List<ToolDefinition> = listOf(
        ToolDefinition(
            name = "list_apps",
            description = "List installed launchable apps on the phone, optionally filtered by query.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "query" to prop("string", "Optional case-insensitive filter matching app name or package"),
                    "includeSystem" to prop("boolean", "Include system apps (default false)"),
                ),
            ),
            handler = { args -> listApps(args.str("query"), args.bool("includeSystem", false)) },
        ),
        ToolDefinition(
            name = "launch_app",
            description = "Launch an app by package name (e.g. com.android.settings) or app label (e.g. Spotify).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "packageOrName" to prop("string", "Package name or human-readable app name"),
                ),
                required = listOf("packageOrName"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val target = args.str("packageOrName")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'packageOrName'")
                launchApp(target)
            },
        ),
        ToolDefinition(
            name = "open_url",
            description = "Open an HTTP/HTTPS URL or deep link URI on the phone.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "url" to prop("string", "URL or URI to open"),
                ),
                required = listOf("url"),
            ),
            showsAutomationStatus = true,
            handler = { args ->
                val url = args.str("url")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'url'")
                openUrl(url)
            },
        ),
        ToolDefinition(
            name = "clipboard_get",
            description = "Read the current plain-text content from the Android clipboard.",
            inputSchema = objectSchema(),
            handler = { clipboardGet() },
        ),
        ToolDefinition(
            name = "clipboard_set",
            description = "Copy plain text to the Android clipboard.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "text" to prop("string", "Text to put into clipboard"),
                ),
                required = listOf("text"),
            ),
            handler = { args ->
                val text = args.str("text")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'text'")
                clipboardSet(text)
            },
        ),
        ToolDefinition(
            name = "set_alarm",
            description = "Set an alarm using the system clock app (24-hour format).",
            inputSchema = objectSchema(
                properties = mapOf(
                    "hour" to prop("integer", "Hour of day (0-23)"),
                    "minute" to prop("integer", "Minute of hour (0-59)"),
                    "message" to prop("string", "Optional alarm label"),
                ),
                required = listOf("hour", "minute"),
            ),
            handler = { args ->
                val hour = args.int("hour") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'hour'")
                val minute = args.int("minute") ?: return@ToolDefinition ToolExecutionResult.error("Missing 'minute'")
                setAlarm(hour, minute, args.str("message"))
            },
        ),
        ToolDefinition(
            name = "set_timer",
            description = "Start a countdown timer in the system clock app.",
            inputSchema = objectSchema(
                properties = mapOf(
                    "seconds" to prop("integer", "Timer duration in seconds"),
                    "message" to prop("string", "Optional timer label"),
                ),
                required = listOf("seconds"),
            ),
            handler = { args ->
                val seconds = args.int("seconds")
                    ?: return@ToolDefinition ToolExecutionResult.error("Missing 'seconds'")
                setTimer(seconds, args.str("message"))
            },
        ),
    )

    private fun listApps(query: String?, includeSystem: Boolean): ToolExecutionResult {
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val needle = query?.trim()?.lowercase().orEmpty()
        val seen = HashSet<String>()
        val items = resolved.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            if (!seen.add(pkg)) return@mapNotNull null
            val appInfo = info.activityInfo.applicationInfo
            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (!includeSystem && isSystem) return@mapNotNull null
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            if (needle.isNotEmpty() &&
                !label.lowercase().contains(needle) &&
                !pkg.lowercase().contains(needle)
            ) {
                return@mapNotNull null
            }
            Triple(label, pkg, isSystem)
        }.sortedBy { it.first.lowercase() }

        val out = buildJsonObject {
            put("count", items.size)
            put(
                "apps",
                buildJsonArray {
                    for ((label, pkg, isSys) in items.take(200)) {
                        add(
                            buildJsonObject {
                                put("name", label)
                                put("package", pkg)
                                put("system", isSys)
                            },
                        )
                    }
                },
            )
        }
        return ToolExecutionResult.text(out.toString())
    }

    private fun launchApp(packageOrName: String): ToolExecutionResult {
        val pm = context.packageManager
        val query = packageOrName.trim()

        // 1. Direct package launch
        pm.getLaunchIntentForPackage(query)?.let { intent ->
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            return ToolExecutionResult.text("Launched package: $query")
        }

        // 2. Match by app label (exact first, then contains)
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }

        val lower = query.lowercase()
        val exact = resolved.firstOrNull {
            it.loadLabel(pm)?.toString()?.trim()?.equals(query, ignoreCase = true) == true
        }
        val partial = exact ?: resolved.firstOrNull {
            val label = it.loadLabel(pm)?.toString()?.lowercase().orEmpty()
            val pkg = it.activityInfo?.packageName?.lowercase().orEmpty()
            label.contains(lower) || pkg.contains(lower)
        }

        if (partial == null) {
            return ToolExecutionResult.error("App not found: '$query'")
        }
        val pkg = partial.activityInfo.packageName
        val launchIntent = pm.getLaunchIntentForPackage(pkg)
            ?: return ToolExecutionResult.error("No launch intent for package '$pkg'")
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(launchIntent)
        val label = partial.loadLabel(pm)?.toString().orEmpty()
        return ToolExecutionResult.text("Launched $label ($pkg)")
    }

    private fun openUrl(url: String): ToolExecutionResult {
        val normalized = if (url.contains("://")) url else "https://$url"
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult.text("Opened URL: $normalized")
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to open URL '$normalized': ${e.message}")
        }
    }

    private suspend fun clipboardGet(): ToolExecutionResult = withContext(Dispatchers.Main) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip
            val text = if (clip != null && clip.itemCount > 0) {
                clip.getItemAt(0).coerceToText(context)?.toString().orEmpty()
            } else {
                ""
            }
            ToolExecutionResult.text(
                buildJsonObject {
                    put("text", text)
                    put("isEmpty", text.isEmpty())
                }.toString(),
            )
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to read clipboard: ${e.message}")
        }
    }

    private suspend fun clipboardSet(text: String): ToolExecutionResult = withContext(Dispatchers.Main) {
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Agy Mobile", text))
            ToolExecutionResult.text("Copied ${text.length} characters to clipboard")
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to set clipboard: ${e.message}")
        }
    }

    private fun setAlarm(hour: Int, minute: Int, message: String?): ToolExecutionResult {
        if (hour !in 0..23 || minute !in 0..59) {
            return ToolExecutionResult.error("Invalid alarm time $hour:$minute (expected hour 0..23, minute 0..59)")
        }
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                if (!message.isNullOrBlank()) {
                    putExtra(AlarmClock.EXTRA_MESSAGE, message)
                }
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult.text("Set alarm for %02d:%02d%s".format(hour, minute, if (message.isNullOrBlank()) "" else " ($message)"))
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to set alarm: ${e.message}")
        }
    }

    private fun setTimer(seconds: Int, message: String?): ToolExecutionResult {
        if (seconds <= 0) {
            return ToolExecutionResult.error("Timer seconds must be > 0")
        }
        return try {
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                if (!message.isNullOrBlank()) {
                    putExtra(AlarmClock.EXTRA_MESSAGE, message)
                }
                putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ToolExecutionResult.text("Started timer for ${seconds}s${if (message.isNullOrBlank()) "" else " ($message)"}")
        } catch (e: Exception) {
            ToolExecutionResult.error("Failed to set timer: ${e.message}")
        }
    }
}
