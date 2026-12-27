package com.agyphone.assistant.tools

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

sealed class McpContentBlock {
    abstract fun toJson(): JsonObject

    data class Text(val text: String) : McpContentBlock() {
        override fun toJson(): JsonObject = buildJsonObject {
            put("type", "text")
            put("text", text)
        }
    }

    data class Image(val dataBase64: String, val mimeType: String) : McpContentBlock() {
        override fun toJson(): JsonObject = buildJsonObject {
            put("type", "image")
            put("data", dataBase64)
            put("mimeType", mimeType)
        }
    }
}

data class ToolExecutionResult(
    val content: List<McpContentBlock>,
    val isError: Boolean = false,
) {
    companion object {
        fun text(text: String, isError: Boolean = false): ToolExecutionResult =
            ToolExecutionResult(listOf(McpContentBlock.Text(text)), isError)

        fun error(message: String): ToolExecutionResult =
            ToolExecutionResult(listOf(McpContentBlock.Text("Error: $message")), isError = true)
    }
}

data class ToolDefinition(
    val name: String,
    val description: String,
    val inputSchema: JsonObject,
    val showsAutomationStatus: Boolean = false,
    val handler: suspend (JsonObject) -> ToolExecutionResult,
)

internal fun JsonObject.str(key: String): String? =
    this[key]?.jsonPrimitive?.contentOrNull

internal fun JsonObject.bool(key: String, default: Boolean = false): Boolean =
    this[key]?.jsonPrimitive?.booleanOrNull ?: default

internal fun JsonObject.int(key: String): Int? =
    this[key]?.jsonPrimitive?.intOrNull ?: this[key]?.jsonPrimitive?.doubleOrNull?.toInt()

internal fun JsonObject.long(key: String): Long? =
    this[key]?.jsonPrimitive?.longOrNull ?: this[key]?.jsonPrimitive?.doubleOrNull?.toLong()

internal fun JsonObject.float(key: String): Float? =
    this[key]?.jsonPrimitive?.floatOrNull ?: this[key]?.jsonPrimitive?.doubleOrNull?.toFloat()

internal fun objectSchema(
    properties: Map<String, JsonObject> = emptyMap(),
    required: List<String> = emptyList(),
): JsonObject = buildJsonObject {
    put("type", "object")
    put(
        "properties",
        buildJsonObject {
            properties.forEach { (k, v) -> put(k, v) }
        },
    )
    if (required.isNotEmpty()) {
        put(
            "required",
            buildJsonArray {
                required.forEach { add(JsonPrimitive(it)) }
            },
        )
    }
}

internal fun prop(
    type: String,
    description: String,
    enumValues: List<String>? = null,
): JsonObject = buildJsonObject {
    put("type", type)
    put("description", description)
    if (!enumValues.isNullOrEmpty()) {
        put(
            "enum",
            JsonArray(enumValues.map { JsonPrimitive(it) }),
        )
    }
}
