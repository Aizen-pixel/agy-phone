package com.agyphone.assistant.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.agyphone.assistant.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupSummary(
    val settingsCount: Int,
    val rulesCount: Int,
    val skillsCount: Int,
    val agentsCount: Int,
    val sshHostsIncluded: Boolean,
    val cliSettingsIncluded: Boolean,
    val totalBytes: Long,
) {
    fun formatShort(): String = buildString {
        append("$settingsCount settings")
        if (rulesCount > 0) append(" · $rulesCount rules")
        if (skillsCount > 0) append(" · $skillsCount skills")
        if (agentsCount > 0) append(" · $agentsCount agents")
        if (sshHostsIncluded) append(" · SSH hosts")
    }
}

class BackupRestoreManager(
    private val context: Context,
    private val settings: SettingsRepository,
) {
    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }
    private val rootfsDir: File
        get() = File(context.filesDir, "rootfs")

    fun suggestedBackupFileName(): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
        return "agy-mobile-backup-$stamp.zip"
    }

    suspend fun exportBackup(destUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val out = context.contentResolver.openOutputStream(destUri)
                ?: error("Could not open backup destination for writing")

            var rulesCount = 0
            var skillsCount = 0
            var agentsCount = 0
            var sshHostsIncluded = false
            var cliSettingsIncluded = false
            var totalBytes = 0L

            val settingsJson = buildJsonObject {
                put("selectedModel", settings.selectedModel.value)
                put("bridgeHost", settings.bridgeHost.value)
                put("bridgePort", settings.bridgePort.value)
                put("mcpPort", settings.mcpPort.value)
                put("ttsEnabled", settings.ttsEnabled.value)
                put("handsFreeDefault", settings.handsFreeDefault.value)
                put("voiceLanguage", settings.voiceLanguage.value)
                put("voiceEngine", settings.voiceEngine.value)
                put("silenceTimeoutMs", settings.silenceTimeoutMs.value)
                put("prootDistroName", settings.prootDistroName.value)
                put("snowEnabled", settings.snowEnabled.value)
                put("engineDownloadUrl", settings.engineDownloadUrl.value)
                put("themePreset", settings.themePreset.value)
                put("showThinking", settings.showThinking.value)
                put("miniWidthDp", settings.miniWidthDp.value)
                put("miniHeightDp", settings.miniHeightDp.value)
                put("safetyGuardrailsEnabled", settings.safetyGuardrailsEnabled.value)
                put("activeBackend", settings.activeBackend.value)
            }
            val settingsCount = settingsJson.size

            out.use { rawOut ->
                ZipOutputStream(rawOut).use { zip ->
                    fun writeEntry(name: String, bytes: ByteArray) {
                        zip.putNextEntry(ZipEntry(name))
                        zip.write(bytes)
                        zip.closeEntry()
                        totalBytes += bytes.size
                    }

                    // 1. Safe Android app settings (NEVER includes Bearer token)
                    writeEntry(
                        ENTRY_APP_SETTINGS,
                        (prettyJson.encodeToString(JsonObject.serializer(), settingsJson) + "\n").toByteArray(Charsets.UTF_8),
                    )

                    // 2. Sanitized CLI settings.json (strips any secret/auth/token fields)
                    val cliSettingsFile = File(rootfsDir, "root/.gemini/antigravity-cli/settings.json")
                    if (cliSettingsFile.isFile && cliSettingsFile.length() <= MAX_ENTRY_BYTES) {
                        runCatching {
                            val parsed = prettyJson.parseToJsonElement(cliSettingsFile.readText()).jsonObject
                            val sanitized = stripSecretKeys(parsed)
                            writeEntry(
                                ENTRY_CLI_SETTINGS,
                                (prettyJson.encodeToString(JsonObject.serializer(), sanitized) + "\n").toByteArray(Charsets.UTF_8),
                            )
                            cliSettingsIncluded = true
                        }.onFailure {
                            Log.w(TAG, "Skipped CLI settings during backup: ${it.message}")
                        }
                    }

                    // 3. Rules (.md)
                    rulesCount += addFilteredTree(
                        baseDir = File(rootfsDir, "root/.gemini/antigravity-cli/rules"),
                        zipPrefix = "rules/cli/",
                        allowedExts = setOf("md", "txt"),
                        writeEntry = ::writeEntry,
                    )
                    rulesCount += addFilteredTree(
                        baseDir = File(rootfsDir, "root/.gemini/config/rules"),
                        zipPrefix = "rules/config/",
                        allowedExts = setOf("md", "txt"),
                        writeEntry = ::writeEntry,
                    )

                    // 4. Skills (SKILL.md + safe text/config files)
                    skillsCount += addFilteredTree(
                        baseDir = File(rootfsDir, "root/.gemini/antigravity-cli/skills"),
                        zipPrefix = "skills/cli/",
                        allowedExts = setOf("md", "txt", "json", "yaml", "yml"),
                        writeEntry = ::writeEntry,
                    )
                    skillsCount += addFilteredTree(
                        baseDir = File(rootfsDir, "root/.gemini/config/skills"),
                        zipPrefix = "skills/config/",
                        allowedExts = setOf("md", "txt", "json", "yaml", "yml"),
                        writeEntry = ::writeEntry,
                    )

                    // 5. Custom Agents (.md)
                    agentsCount += addFilteredTree(
                        baseDir = File(rootfsDir, "root/.gemini/antigravity-cli/agents"),
                        zipPrefix = "agents/cli/",
                        allowedExts = setOf("md", "txt"),
                        writeEntry = ::writeEntry,
                    )
                    agentsCount += addFilteredTree(
                        baseDir = File(rootfsDir, "root/.gemini/config/agents"),
                        zipPrefix = "agents/config/",
                        allowedExts = setOf("md", "txt"),
                        writeEntry = ::writeEntry,
                    )

                    // 6. SSH Hosts (metadata only — no private keys)
                    val sshHostsFile = File(rootfsDir, "root/agy-phone/bridge/data/ssh_hosts.json")
                    if (sshHostsFile.isFile && sshHostsFile.length() <= MAX_ENTRY_BYTES) {
                        writeEntry(ENTRY_SSH_HOSTS, sshHostsFile.readBytes())
                        sshHostsIncluded = true
                    }

                    // 7. Manifest
                    val manifest = buildJsonObject {
                        put("schemaVersion", BACKUP_SCHEMA_VERSION)
                        put("app", "Agy Mobile")
                        put("appVersion", BuildConfig.VERSION_NAME)
                        put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()))
                        put("secretsExcluded", true)
                        put("note", "OAuth logins, Bearer tokens, API keys, and private SSH keys are excluded by design.")
                        put("settingsCount", settingsCount)
                        put("rulesCount", rulesCount)
                        put("skillsCount", skillsCount)
                        put("agentsCount", agentsCount)
                        put("sshHostsIncluded", sshHostsIncluded)
                        put("cliSettingsIncluded", cliSettingsIncluded)
                    }
                    writeEntry(
                        ENTRY_MANIFEST,
                        (prettyJson.encodeToString(JsonObject.serializer(), manifest) + "\n").toByteArray(Charsets.UTF_8),
                    )
                }
            }

            BackupSummary(
                settingsCount = settingsCount,
                rulesCount = rulesCount,
                skillsCount = skillsCount,
                agentsCount = agentsCount,
                sshHostsIncluded = sshHostsIncluded,
                cliSettingsIncluded = cliSettingsIncluded,
                totalBytes = totalBytes,
            )
        }
    }

    suspend fun importBackup(sourceUri: Uri): Result<BackupSummary> = withContext(Dispatchers.IO) {
        runCatching {
            val input = context.contentResolver.openInputStream(sourceUri)
                ?: error("Could not open selected backup archive")

            val entries = linkedMapOf<String, ByteArray>()
            var totalRead = 0L

            input.use { rawIn ->
                ZipInputStream(rawIn).use { zip ->
                    var count = 0
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        count++
                        if (count > MAX_ENTRIES) error("Backup archive has too many entries (>$MAX_ENTRIES)")
                        if (entry.isDirectory) {
                            zip.closeEntry()
                            continue
                        }
                        val name = entry.name.replace('\\', '/').trimStart('/')
                        if (!isSafeRelativePath(name)) {
                            error("Unsafe path in backup archive: $name")
                        }
                        if (isSecretFileName(name)) {
                            zip.closeEntry()
                            continue
                        }
                        val baos = ByteArrayOutputStream()
                        val buf = ByteArray(16 * 1024)
                        var entryRead = 0L
                        while (true) {
                            val n = zip.read(buf)
                            if (n < 0) break
                            entryRead += n
                            totalRead += n
                            if (entryRead > MAX_ENTRY_BYTES) error("Entry too large in backup: $name")
                            if (totalRead > MAX_TOTAL_BYTES) error("Backup archive exceeds 20 MB safety limit")
                            baos.write(buf, 0, n)
                        }
                        entries[name] = baos.toByteArray()
                        zip.closeEntry()
                    }
                }
            }

            if (ENTRY_APP_SETTINGS !in entries && ENTRY_MANIFEST !in entries) {
                error("Not a valid Agy Mobile backup archive (missing manifest/app_settings.json)")
            }

            var settingsCount = 0
            var rulesCount = 0
            var skillsCount = 0
            var agentsCount = 0
            var sshHostsIncluded = false
            var cliSettingsIncluded = false

            // 1. Restore safe Android settings (NEVER touches Bearer token)
            entries[ENTRY_APP_SETTINGS]?.let { bytes ->
                val obj = prettyJson.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
                obj["selectedModel"]?.jsonPrimitive?.contentOrNull?.let { settings.setSelectedModel(it); settingsCount++ }
                obj["bridgeHost"]?.jsonPrimitive?.contentOrNull?.let { settings.setBridgeHost(it); settingsCount++ }
                obj["bridgePort"]?.jsonPrimitive?.intOrNull?.let { settings.setBridgePort(it); settingsCount++ }
                obj["mcpPort"]?.jsonPrimitive?.intOrNull?.let { settings.setMcpPort(it); settingsCount++ }
                obj["ttsEnabled"]?.jsonPrimitive?.booleanOrNull?.let { settings.setTtsEnabled(it); settingsCount++ }
                obj["handsFreeDefault"]?.jsonPrimitive?.booleanOrNull?.let { settings.setHandsFreeDefault(it); settingsCount++ }
                obj["voiceLanguage"]?.jsonPrimitive?.contentOrNull?.let { settings.setVoiceLanguage(it); settingsCount++ }
                obj["voiceEngine"]?.jsonPrimitive?.contentOrNull?.let { settings.setVoiceEngine(it); settingsCount++ }
                obj["silenceTimeoutMs"]?.jsonPrimitive?.longOrNull?.let { settings.setSilenceTimeoutMs(it); settingsCount++ }
                obj["prootDistroName"]?.jsonPrimitive?.contentOrNull?.let { settings.setProotDistroName(it); settingsCount++ }
                obj["snowEnabled"]?.jsonPrimitive?.booleanOrNull?.let { settings.setSnowEnabled(it); settingsCount++ }
                obj["engineDownloadUrl"]?.jsonPrimitive?.contentOrNull?.let { settings.setEngineDownloadUrl(it); settingsCount++ }
                obj["themePreset"]?.jsonPrimitive?.contentOrNull?.let { settings.setThemePreset(it); settingsCount++ }
                obj["showThinking"]?.jsonPrimitive?.booleanOrNull?.let { settings.setShowThinking(it); settingsCount++ }
                val mw = obj["miniWidthDp"]?.jsonPrimitive?.intOrNull
                val mh = obj["miniHeightDp"]?.jsonPrimitive?.intOrNull
                if (mw != null && mh != null) {
                    settings.setMiniSizeDp(mw, mh)
                    settingsCount += 2
                }
                obj["safetyGuardrailsEnabled"]?.jsonPrimitive?.booleanOrNull?.let {
                    settings.setSafetyGuardrailsEnabled(it)
                    settingsCount++
                }
                obj["activeBackend"]?.jsonPrimitive?.contentOrNull?.let {
                    settings.setActiveBackend(it)
                    settingsCount++
                }
            }

            // 2. Restore sanitized CLI settings (preserving any existing local secret keys)
            entries[ENTRY_CLI_SETTINGS]?.let { bytes ->
                val incoming = stripSecretKeys(
                    prettyJson.parseToJsonElement(bytes.toString(Charsets.UTF_8)).jsonObject
                )
                val dest = File(rootfsDir, "root/.gemini/antigravity-cli/settings.json")
                dest.parentFile?.mkdirs()
                val existing = if (dest.isFile) {
                    runCatching { prettyJson.parseToJsonElement(dest.readText()).jsonObject }.getOrNull()
                } else {
                    null
                }
                val merged = buildJsonObject {
                    existing?.forEach { (k, v) -> put(k, v) }
                    incoming.forEach { (k, v) -> put(k, v) }
                }
                dest.writeText(prettyJson.encodeToString(JsonObject.serializer(), merged) + "\n")
                cliSettingsIncluded = true
            }

            // 3. Restore rules, skills, agents & SSH hosts safely into rootfs
            for ((name, bytes) in entries) {
                when {
                    name.startsWith("rules/cli/") -> {
                        val rel = name.removePrefix("rules/cli/")
                        if (writeSafeUnder(File(rootfsDir, "root/.gemini/antigravity-cli/rules"), rel, bytes)) rulesCount++
                    }
                    name.startsWith("rules/config/") -> {
                        val rel = name.removePrefix("rules/config/")
                        if (writeSafeUnder(File(rootfsDir, "root/.gemini/config/rules"), rel, bytes)) rulesCount++
                    }
                    name.startsWith("skills/cli/") -> {
                        val rel = name.removePrefix("skills/cli/")
                        if (writeSafeUnder(File(rootfsDir, "root/.gemini/antigravity-cli/skills"), rel, bytes)) skillsCount++
                    }
                    name.startsWith("skills/config/") -> {
                        val rel = name.removePrefix("skills/config/")
                        if (writeSafeUnder(File(rootfsDir, "root/.gemini/config/skills"), rel, bytes)) skillsCount++
                    }
                    name.startsWith("agents/cli/") -> {
                        val rel = name.removePrefix("agents/cli/")
                        if (writeSafeUnder(File(rootfsDir, "root/.gemini/antigravity-cli/agents"), rel, bytes)) agentsCount++
                    }
                    name.startsWith("agents/config/") -> {
                        val rel = name.removePrefix("agents/config/")
                        if (writeSafeUnder(File(rootfsDir, "root/.gemini/config/agents"), rel, bytes)) agentsCount++
                    }
                    name == ENTRY_SSH_HOSTS -> {
                        val dest = File(rootfsDir, "root/agy-phone/bridge/data/ssh_hosts.json")
                        dest.parentFile?.mkdirs()
                        dest.writeBytes(bytes)
                        sshHostsIncluded = true
                    }
                }
            }

            BackupSummary(
                settingsCount = settingsCount,
                rulesCount = rulesCount,
                skillsCount = skillsCount,
                agentsCount = agentsCount,
                sshHostsIncluded = sshHostsIncluded,
                cliSettingsIncluded = cliSettingsIncluded,
                totalBytes = totalRead,
            )
        }
    }

    private fun addFilteredTree(
        baseDir: File,
        zipPrefix: String,
        allowedExts: Set<String>,
        writeEntry: (String, ByteArray) -> Unit,
    ): Int {
        if (!baseDir.isDirectory) return 0
        var count = 0
        baseDir.walkTopDown().maxDepth(4).forEach { file ->
            if (!file.isFile) return@forEach
            if (file.length() > MAX_TREE_FILE_BYTES) return@forEach
            val ext = file.extension.lowercase(Locale.US)
            if (ext !in allowedExts) return@forEach
            val rel = file.relativeTo(baseDir).path.replace('\\', '/')
            if (!isSafeRelativePath(rel) || isSecretFileName(rel)) return@forEach
            runCatching {
                writeEntry(zipPrefix + rel, file.readBytes())
                count++
            }
        }
        return count
    }

    private fun writeSafeUnder(root: File, rel: String, bytes: ByteArray): Boolean {
        if (!isSafeRelativePath(rel) || isSecretFileName(rel)) return false
        root.mkdirs()
        val dest = File(root, rel)
        val rootCanonical = root.canonicalPath
        val destCanonical = dest.canonicalPath
        if (!destCanonical.startsWith(rootCanonical + File.separator)) {
            Log.w(TAG, "Blocked Zip Slip restore path: $rel")
            return false
        }
        dest.parentFile?.mkdirs()
        dest.writeBytes(bytes)
        return true
    }

    private fun stripSecretKeys(obj: JsonObject): JsonObject = buildJsonObject {
        for ((k, v) in obj) {
            if (SECRET_KEY_REGEX.containsMatchIn(k)) continue
            val sanitizedVal: JsonElement = if (v is JsonObject) stripSecretKeys(v) else v
            put(k, sanitizedVal)
        }
    }

    private fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.startsWith("\\")) return false
        val segments = path.split('/')
        return segments.none { it == ".." || it == "." || it.isBlank() || it.contains(':') }
    }

    private fun isSecretFileName(path: String): Boolean {
        val lower = path.lowercase(Locale.US)
        val base = lower.substringAfterLast('/')
        return SECRET_FILE_REGEX.containsMatchIn(base) || base.startsWith(".env") || base.endsWith(".pem") || base.endsWith(".key")
    }

    companion object {
        private const val TAG = "BackupRestoreManager"
        private const val BACKUP_SCHEMA_VERSION = 1
        private const val ENTRY_MANIFEST = "manifest.json"
        private const val ENTRY_APP_SETTINGS = "app_settings.json"
        private const val ENTRY_CLI_SETTINGS = "cli_settings.json"
        private const val ENTRY_SSH_HOSTS = "ssh_hosts.json"
        private const val MAX_ENTRY_BYTES = 2L * 1024L * 1024L
        private const val MAX_TREE_FILE_BYTES = 256L * 1024L
        private const val MAX_TOTAL_BYTES = 20L * 1024L * 1024L
        private const val MAX_ENTRIES = 500
        private val SECRET_KEY_REGEX = Regex("""(token|secret|password|passwd|apikey|api_key|oauth|cookie|credential|private_key)""", RegexOption.IGNORE_CASE)
        private val SECRET_FILE_REGEX = Regex("""(oauth|token|secret|credential|auth|google_accounts|id_rsa|id_ed25519|keystore)""", RegexOption.IGNORE_CASE)
    }
}
