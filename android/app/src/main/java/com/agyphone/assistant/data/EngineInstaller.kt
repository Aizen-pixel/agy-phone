package com.agyphone.assistant.data

import android.content.Context
import android.system.Os
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

sealed interface EngineInstallState {
    data object Idle : EngineInstallState
    data class Downloading(
        val downloadedBytes: Long,
        val totalBytes: Long,
        val percent: Int,
    ) : EngineInstallState

    data class Extracting(
        val detail: String = "Extracting built-in AI engine…",
    ) : EngineInstallState

    data object Completed : EngineInstallState
    data class Failed(val message: String) : EngineInstallState
}

class EngineInstaller(
    private val context: Context,
    private val settings: SettingsRepository,
    private val embeddedBridge: EmbeddedBridgeManager,
    private val bridgeClient: BridgeClient,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val _state = MutableStateFlow<EngineInstallState>(EngineInstallState.Idle)
    val state: StateFlow<EngineInstallState> = _state.asStateFlow()

    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.MINUTES)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var installJob: Job? = null

    fun startInstall(urlOverride: String? = null) {
        if (installJob?.isActive == true) return
        val downloadUrl = (urlOverride ?: settings.engineDownloadUrl.value)
            .trim()
            .ifEmpty { SettingsRepository.DEFAULT_ENGINE_URL }

        installJob = scope.launch {
            val filesDir = context.filesDir
            val partFile = File(filesDir, "agy-engine-download.tar.gz.part")
            val archiveFile = File(filesDir, "agy-engine-download.tar.gz")
            val stagingDir = File(filesDir, "rootfs_staging")
            val targetDir = File(filesDir, "rootfs")
            val backupDir = File(filesDir, "rootfs_old")

            try {
                if (filesDir.usableSpace < MIN_FREE_SPACE_BYTES) {
                    val freeMb = filesDir.usableSpace / (1024L * 1024L)
                    _state.value = EngineInstallState.Failed(
                        "Need at least 2.0 GB free storage (currently ${freeMb} MB free)."
                    )
                    return@launch
                }

                partFile.delete()
                archiveFile.delete()
                _state.value = EngineInstallState.Downloading(0L, -1L, 0)

                val request = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "AgyMobile/1.0")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("Download failed (HTTP ${response.code}). Check internet or engine URL.")
                    }
                    val body = response.body ?: error("Empty download response")
                    val totalBytes = body.contentLength()
                    var downloaded = 0L
                    var lastEmitMs = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                if (!isActive) throw CancellationException("Download cancelled")
                                val read = input.read(buf)
                                if (read < 0) break
                                output.write(buf, 0, read)
                                downloaded += read
                                val now = System.currentTimeMillis()
                                if (now - lastEmitMs >= 150L) {
                                    lastEmitMs = now
                                    val pct = if (totalBytes > 0L) {
                                        ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                    } else {
                                        0
                                    }
                                    _state.value = EngineInstallState.Downloading(downloaded, totalBytes, pct)
                                }
                            }
                            output.flush()
                        }
                    }

                    if (downloaded < 1_000_000L) {
                        error("Downloaded engine archive looks incomplete (${downloaded / 1024L} KB).")
                    }
                    _state.value = EngineInstallState.Downloading(downloaded, totalBytes.coerceAtLeast(downloaded), 100)
                }

                if (!partFile.renameTo(archiveFile)) {
                    partFile.copyTo(archiveFile, overwrite = true)
                    partFile.delete()
                }

                _state.value = EngineInstallState.Extracting("Preparing built-in Debian + Agy + Whisper runtime…")
                if (stagingDir.exists()) stagingDir.deleteRecursively()
                stagingDir.mkdirs()

                val tarProc = ProcessBuilder(
                    "/system/bin/tar",
                    "-xzf",
                    archiveFile.absolutePath,
                    "-C",
                    stagingDir.absolutePath,
                )
                    .redirectErrorStream(true)
                    .start()

                val tarOutput = tarProc.inputStream.bufferedReader().readText()
                val exitCode = tarProc.waitFor()
                if (exitCode != 0) {
                    error("Extraction failed (tar exit $exitCode): ${tarOutput.takeLast(240)}")
                }

                val hasBash = File(stagingDir, "bin/bash").exists() || File(stagingDir, "usr/bin/bash").exists()
                val hasAgy = File(stagingDir, "root/.local/bin/agy").exists()
                if (!hasBash || !hasAgy) {
                    error("Extracted engine archive is missing required binaries (bash=$hasBash, agy=$hasAgy).")
                }

                _state.value = EngineInstallState.Extracting("Finalizing permissions and settings…")
                ensureMountDirsAndExecutables(stagingDir)
                seedDefaultSettingsIfMissing(stagingDir)

                embeddedBridge.stop()
                if (backupDir.exists()) backupDir.deleteRecursively()
                if (targetDir.exists()) {
                    if (!targetDir.renameTo(backupDir)) {
                        targetDir.deleteRecursively()
                    }
                }
                if (!stagingDir.renameTo(targetDir)) {
                    if (backupDir.exists()) backupDir.renameTo(targetDir)
                    error("Failed moving extracted engine into files/rootfs")
                }
                backupDir.deleteRecursively()
                archiveFile.delete()

                embeddedBridge.refreshRootfsState()
                embeddedBridge.start()
                bridgeClient.pollUntilConnected(attempts = 25, intervalMs = 1000L)
                _state.value = EngineInstallState.Completed
            } catch (ce: CancellationException) {
                partFile.delete()
                archiveFile.delete()
                if (stagingDir.exists()) stagingDir.deleteRecursively()
                _state.value = EngineInstallState.Idle
            } catch (e: Exception) {
                Log.e(TAG, "Engine installation failed", e)
                partFile.delete()
                archiveFile.delete()
                if (stagingDir.exists()) stagingDir.deleteRecursively()
                _state.value = EngineInstallState.Failed(e.message ?: "Engine installation failed")
            }
        }
    }

    fun cancelInstall() {
        installJob?.cancel()
        installJob = null
        _state.value = EngineInstallState.Idle
    }

    fun resetStatus() {
        if (installJob?.isActive != true) {
            _state.value = EngineInstallState.Idle
        }
    }

    private fun ensureMountDirsAndExecutables(root: File) {
        listOf("dev", "proc", "sys", "tmp", "run", "home", "opt", "mnt", "sdcard").forEach { dir ->
            File(root, dir).mkdirs()
        }
        val execPaths = listOf(
            "root/.local/bin/agy",
            "root/agy-phone/bridge/start-bridge.sh",
            "root/agy-phone/bridge/stop-bridge.sh",
            "root/agy-phone/bridge/server.mjs",
            "root/agy-phone/bridge/whisper.cpp/build/bin/whisper-server",
            "root/agy-phone/bridge/whisper.cpp/build/bin/whisper-cli",
        )
        for (rel in execPaths) {
            val f = File(root, rel)
            if (f.exists()) {
                try {
                    Os.chmod(f.absolutePath, 493) // 0755
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun seedDefaultSettingsIfMissing(root: File) {
        val settingsFile = File(root, "root/.gemini/antigravity-cli/settings.json")
        if (settingsFile.exists()) return
        settingsFile.parentFile?.mkdirs()
        settingsFile.writeText(
            """
            {
              "artifactReviewPolicy": "always-proceed",
              "queuedMessages": "send-immediately",
              "runningLightSpeed": "fast",
              "toolPermission": "always-proceed",
              "trustedWorkspaces": [
                "/root"
              ]
            }
            """.trimIndent() + "\n"
        )
    }

    companion object {
        private const val TAG = "EngineInstaller"
        private const val MIN_FREE_SPACE_BYTES = 2_000_000_000L
    }
}
