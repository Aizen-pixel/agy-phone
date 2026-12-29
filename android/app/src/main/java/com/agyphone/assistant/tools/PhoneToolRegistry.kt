package com.agyphone.assistant.tools

import android.content.Context
import com.agyphone.assistant.browser.InAppBrowserController
import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.shizuku.ShizukuManager
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class PhoneToolRegistry(
    context: Context,
    shizukuManager: ShizukuManager,
    inAppBrowser: InAppBrowserController,
    private val safetyGuardrails: SafetyGuardrailManager,
) {
    private val screenTools = ScreenTools(context)
    private val appSystemTools = AppSystemTools(context)
    private val notificationTools = NotificationTools()
    private val commCalendarTools = CommCalendarTools(context)
    private val hardwareTools = HardwareTools(context)
    private val shizukuTools = ShizukuTools(shizukuManager)
    private val builtInBrowserTools = BuiltInBrowserTools(inAppBrowser)
    private val antigravityUiTools = AntigravityUiTools()

    private val allDefinitions: List<ToolDefinition> = buildList {
        addAll(screenTools.definitions())
        addAll(appSystemTools.definitions())
        addAll(notificationTools.definitions())
        addAll(commCalendarTools.definitions())
        addAll(hardwareTools.definitions())
        addAll(shizukuTools.definitions())
        addAll(builtInBrowserTools.definitions())
        addAll(antigravityUiTools.definitions())
    }

    private val toolMap: Map<String, ToolDefinition> = allDefinitions.associateBy { it.name }

    val toolCount: Int
        get() = allDefinitions.size

    fun listToolsJson(): JsonArray = buildJsonArray {
        for (def in allDefinitions) {
            add(
                buildJsonObject {
                    put("name", def.name)
                    put("description", def.description)
                    put("inputSchema", def.inputSchema)
                },
            )
        }
    }

    suspend fun executeTool(name: String, arguments: JsonObject): ToolExecutionResult {
        val def = toolMap[name]
            ?: return ToolExecutionResult.error("Unknown phone tool: '$name'")

        val blockedReason = safetyGuardrails.checkAndConfirm(name, arguments)
        if (blockedReason != null) {
            return ToolExecutionResult.error(blockedReason)
        }

        return if (def.showsAutomationStatus) {
            AppBus.setActiveAutomationTool(name)
            try {
                def.handler(arguments)
            } catch (e: Exception) {
                ToolExecutionResult.error("Tool '$name' threw ${e.javaClass.simpleName}: ${e.message}")
            } finally {
                AppBus.setActiveAutomationTool(null)
            }
        } else {
            try {
                def.handler(arguments)
            } catch (e: Exception) {
                ToolExecutionResult.error("Tool '$name' threw ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }
}
