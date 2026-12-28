package com.agyphone.assistant.data

data class ModelVariant(
    val id: String,
    val effort: String,
)

data class ModelFamily(
    val baseName: String,
    val variants: List<ModelVariant>,
)

private val PAREN_LABEL_REGEX = Regex("""^(.+?)\s*\(([^()]+)\)\s*$""")

private val EFFORT_ORDER = listOf(
    "low",
    "medium",
    "high",
    "xhigh",
    "neon",
    "carbon",
    "helium",
    "hydrogen",
)

fun groupModelsByFamily(models: List<ModelOption>): List<ModelFamily> {
    val grouped = LinkedHashMap<String, MutableList<ModelVariant>>()
    val seenIds = HashSet<String>()

    for (option in models) {
        if (!seenIds.add(option.id)) continue
        val rawLabel = option.label.ifBlank { option.id }.trim()
        val match = PAREN_LABEL_REGEX.matchEntire(rawLabel)
        val baseName = match?.groupValues?.get(1)?.trim().orEmpty().ifEmpty { rawLabel }
        val effort = match?.groupValues?.get(2)?.trim().orEmpty()
        grouped.getOrPut(baseName) { mutableListOf() }.add(
            ModelVariant(id = option.id, effort = effort),
        )
    }

    return grouped.entries.map { (baseName, variants) ->
        val sorted = variants.sortedWith(
            compareBy<ModelVariant> { variant ->
                val idx = EFFORT_ORDER.indexOf(variant.effort.lowercase())
                if (idx >= 0) idx else EFFORT_ORDER.size
            }.thenBy { it.effort.lowercase() },
        )
        ModelFamily(baseName = baseName, variants = sorted)
    }
}

fun resolveSelection(
    families: List<ModelFamily>,
    selectedModelId: String,
): Pair<ModelFamily, ModelVariant>? {
    if (families.isEmpty()) return null
    for (family in families) {
        val hit = family.variants.firstOrNull { it.id == selectedModelId }
        if (hit != null) return family to hit
    }
    val fallbackFamily = families.first()
    val fallbackVariant = pickPreferredVariant(fallbackFamily, "")
    return fallbackFamily to fallbackVariant
}

fun pickPreferredVariant(
    family: ModelFamily,
    preferredEffort: String,
): ModelVariant {
    if (preferredEffort.isNotBlank()) {
        family.variants.firstOrNull {
            it.effort.equals(preferredEffort, ignoreCase = true)
        }?.let { return it }
    }
    for (pref in listOf("high", "medium", "neon")) {
        family.variants.firstOrNull {
            it.effort.equals(pref, ignoreCase = true)
        }?.let { return it }
    }
    return family.variants.first()
}

fun effortRowTitle(family: ModelFamily): String {
    val effortWords = setOf("low", "medium", "high", "xhigh")
    val hasStdEffort = family.variants.any { it.effort.lowercase() in effortWords }
    return if (hasStdEffort) "Effort" else "Mode"
}

val FALLBACK_MODEL_OPTIONS: List<ModelOption> = listOf(
    ModelOption("gemini-4-neon-high", "Gemini Neon (High)"),
    ModelOption("gemini-4-neon-xhigh", "Gemini Neon (XHigh)"),
    ModelOption("gemini-4-neon-medium", "Gemini Neon (Medium)"),
    ModelOption("gemini-4-neon-low", "Gemini Neon (Low)"),
    ModelOption("gemini-4-carbon-high", "Gemini Carbon (High)"),
    ModelOption("gemini-4-carbon-medium", "Gemini Carbon (Medium)"),
    ModelOption("gemini-4-carbon-low", "Gemini Carbon (Low)"),
    ModelOption("gemini-helium-high", "Gemini Helium (High)"),
    ModelOption("gemini-helium-medium", "Gemini Helium (Medium)"),
    ModelOption("gemini-pro-orchestrator-neon", "Orchestrator (Neon)"),
    ModelOption("gemini-pro-orchestrator", "Orchestrator (Carbon)"),
    ModelOption("claude-opus-5-5-high", "Claude Opus 5.5 (High)"),
    ModelOption("claude-sonnet-5-5-high", "Claude Sonnet 5.5 (High)"),
)
