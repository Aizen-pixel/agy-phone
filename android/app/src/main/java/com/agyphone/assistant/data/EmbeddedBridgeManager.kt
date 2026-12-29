package com.agyphone.assistant.data

import android.content.Context
import android.system.Os
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

enum class EmbeddedRuntimeState {
    STOPPED,
    STARTING,
    RUNNING,
    MISSING_ROOTFS,
    ERROR,
}

class EmbeddedBridgeManager(
    private val context: Context,
    private val settings: SettingsRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val _state = MutableStateFlow(
        if (hasRootfs()) EmbeddedRuntimeState.STOPPED else EmbeddedRuntimeState.MISSING_ROOTFS,
    )
    val state: StateFlow<EmbeddedRuntimeState> = _state.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _whisperTurboInstalled = MutableStateFlow(false)
    val whisperTurboInstalled: StateFlow<Boolean> = _whisperTurboInstalled.asStateFlow()

    private val _whisperDownloadProgress = MutableStateFlow<Float?>(null)
    val whisperDownloadProgress: StateFlow<Float?> = _whisperDownloadProgress.asStateFlow()

    private val _whisperDownloadStatus = MutableStateFlow<String?>(null)
    val whisperDownloadStatus: StateFlow<String?> = _whisperDownloadStatus.asStateFlow()

    init {
        refreshWhisperModelState()
    }

    fun whisperModelsDir(): File = File(rootfsDir, "root/agy-phone/bridge/models")

    fun refreshWhisperModelState(): Boolean {
        val turbo = File(whisperModelsDir(), WHISPER_TURBO_FILENAME)
        val present = turbo.isFile && turbo.length() > 400_000_000L
        _whisperTurboInstalled.value = present
        return present
    }

    fun downloadWhisperTurboModel(urlStr: String = DEFAULT_WHISPER_TURBO_URL) {
        if (_whisperDownloadProgress.value != null) return
        scope.launch {
            _whisperDownloadProgress.value = 0f
            _whisperDownloadStatus.value = "Connecting…"
            val modelsDir = whisperModelsDir()
            modelsDir.mkdirs()
            val dest = File(modelsDir, WHISPER_TURBO_FILENAME)
            val part = File(modelsDir, "$WHISPER_TURBO_FILENAME.part")
            try {
                var currentUrl = urlStr
                var conn: HttpURLConnection
                var redirects = 0
                while (true) {
                    conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 20_000
                        readTimeout = 30_000
                        setRequestProperty("User-Agent", "AgyMobile/1.1")
                    }
                    val code = conn.responseCode
                    if (code in 301..308 && redirects < 8) {
                        val loc = conn.getHeaderField("Location") ?: break
                        conn.disconnect()
                        currentUrl = URL(URL(currentUrl), loc).toString()
                        redirects++
                    } else {
                        break
                    }
                }
                if (conn.responseCode !in 200..299) {
                    throw IllegalStateException("HTTP ${conn.responseCode}")
                }
                val total = conn.contentLengthLong
                var downloaded = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(part).use { out ->
                        val buf = ByteArray(256 * 1024)
                        var lastEmit = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            downloaded += n
                            val now = System.currentTimeMillis()
                            if (now - lastEmit >= 250L) {
                                lastEmit = now
                                val mb = downloaded / (1024.0 * 1024.0)
                                if (total > 0L) {
                                    val totMb = total / (1024.0 * 1024.0)
                                    _whisperDownloadProgress.value = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                    _whisperDownloadStatus.value = String.format("%.0f / %.0f MB", mb, totMb)
                                } else {
                                    _whisperDownloadStatus.value = String.format("%.0f MB", mb)
                                }
                            }
                        }
                    }
                }
                conn.disconnect()
                if (part.length() < 400_000_000L) {
                    part.delete()
                    throw IllegalStateException("Incomplete download (${part.length()} bytes)")
                }
                if (dest.exists()) dest.delete()
                if (!part.renameTo(dest)) {
                    part.copyTo(dest, overwrite = true)
                    part.delete()
                }
                _whisperTurboInstalled.value = true
                _whisperDownloadStatus.value = "Restarting Whisper engine…"
                restart()
                _whisperDownloadStatus.value = null
            } catch (e: Exception) {
                Log.e(TAG, "Whisper Turbo download failed", e)
                _whisperDownloadStatus.value = "Download failed: ${e.message ?: "network error"}"
            } finally {
                _whisperDownloadProgress.value = null
            }
        }
    }

    private val rootfsDir: File
        get() = File(context.filesDir, "rootfs")

    private val sysdataDir: File
        get() = File(context.filesDir, "sysdata")

    private val prootTmpDir: File
        get() = File(context.filesDir, "proot-tmp")

    val logFile: File
        get() = File(context.filesDir, "embedded_bridge.log")

    private val nativeWhisperLogFile: File
        get() = File(context.filesDir, "native_whisper.log")

    private val desiredRunning = AtomicBoolean(false)

    @Volatile
    private var activeProcess: Process? = null
    @Volatile
    private var nativeWhisperProcess: Process? = null
    @Volatile
    private var nativeWhisperFastProcess: Process? = null
    private var supervisorJob: Job? = null

    fun hasRootfs(): Boolean {
        val root = rootfsDir
        return File(root, "bin/bash").exists() ||
            File(root, "usr/bin/bash").exists()
    }

    fun refreshRootfsState(): Boolean {
        val present = hasRootfs()
        if (present && _state.value == EmbeddedRuntimeState.MISSING_ROOTFS) {
            _state.value = EmbeddedRuntimeState.STOPPED
            _lastError.value = null
        } else if (!present && activeProcess?.isAlive != true) {
            _state.value = EmbeddedRuntimeState.MISSING_ROOTFS
        }
        return present
    }

    fun start() {
        if (!hasRootfs()) {
            _state.value = EmbeddedRuntimeState.MISSING_ROOTFS
            _lastError.value = "Built-in Debian rootfs not found in files/rootfs"
            return
        }
        desiredRunning.set(true)
        if (supervisorJob?.isActive == true && activeProcess?.isAlive == true) {
            return
        }
        supervisorJob?.cancel()
        supervisorJob = scope.launch {
            runSupervisorLoop()
        }
    }

    fun restart() {
        stop()
        scope.launch {
            delay(400L)
            start()
        }
    }

    fun stop() {
        desiredRunning.set(false)
        supervisorJob?.cancel()
        supervisorJob = null
        stopNativeWhisperServers()
        val proc = activeProcess
        activeProcess = null
        if (proc != null) {
            try {
                proc.destroy()
                if (!proc.waitFor(1500L, TimeUnit.MILLISECONDS)) {
                    proc.destroyForcibly()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Error stopping embedded proot: ${e.message}")
            }
        }
        if (hasRootfs()) {
            _state.value = EmbeddedRuntimeState.STOPPED
        } else {
            _state.value = EmbeddedRuntimeState.MISSING_ROOTFS
        }
    }

    private fun stopNativeWhisperServers() {
        val procs = listOf(nativeWhisperProcess, nativeWhisperFastProcess)
        nativeWhisperProcess = null
        nativeWhisperFastProcess = null
        for (p in procs) {
            if (p != null) {
                try {
                    p.destroy()
                    if (!p.waitFor(1000L, TimeUnit.MILLISECONDS)) {
                        p.destroyForcibly()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Error stopping native whisper-server: ${e.message}")
                }
            }
        }
    }

    /**
     * Launches native Android arm64 KleidiAI I8MM whisper-server directly outside proot
     * (3.5x-11x faster than proot CPU). Returns Pair(primaryStarted, fastPreviewStarted).
     */
    private fun startNativeWhisperServers(nativeLibDir: String): Pair<Boolean, Boolean> {
        val whisperBin = File(nativeLibDir, "libwhisper_server.so")
        if (!whisperBin.exists()) return Pair(false, false)

        val modelsDir = File(rootfsDir, "root/agy-phone/bridge/models")
        val primaryCandidates = listOf(
            "ggml-large-v3-turbo-q4_0.bin",
            "ggml-large-v3-turbo-q5_0.bin",
            "ggml-large-v3-turbo.bin",
            "ggml-small-q4_0.bin",
            "ggml-small-q5_1.bin",
            "ggml-small.bin",
            "ggml-base-q4_0.bin",
            "ggml-base.bin",
        )
        val primaryModel = primaryCandidates.map { File(modelsDir, it) }.firstOrNull { it.isFile && it.length() > 1_000_000L }
            ?: return Pair(false, false)

        val fastCandidates = listOf(
            "ggml-base-q4_0.bin",
            "ggml-tiny-q4_0.bin",
        )
        val fastModel = fastCandidates
            .map { File(modelsDir, it) }
            .firstOrNull { it.isFile && it.length() > 1_000_000L && it.name != primaryModel.name }

        val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(2)
        val primaryThreads = if (cores >= 8) 8 else cores.coerceAtMost(6)
        val fastThreads = if (cores >= 8) 6 else cores.coerceAtMost(4)

        var primaryUp = nativeWhisperProcess?.isAlive == true
        if (!primaryUp) {
            try {
                if (nativeWhisperLogFile.exists() && nativeWhisperLogFile.length() > 1024L * 1024L) {
                    nativeWhisperLogFile.writeText("")
                }
                val pb = ProcessBuilder(
                    whisperBin.absolutePath,
                    "-m", primaryModel.absolutePath,
                    "--host", "127.0.0.1",
                    "--port", "8767",
                    "-t", primaryThreads.toString(),
                    "-l", "auto",
                    "-bo", "1",
                    "-nt",
                    "-nf",
                    "-sns",
                    "-fa",
                )
                    .directory(context.filesDir)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(nativeWhisperLogFile))
                nativeWhisperProcess = pb.start()
                primaryUp = true
                Log.i(TAG, "Started native KleidiAI whisper-server (${primaryModel.name}) on :8767 (${primaryThreads}T)")
            } catch (e: Exception) {
                Log.w(TAG, "Failed starting native whisper-server primary: ${e.message}")
            }
        }

        var fastUp = nativeWhisperFastProcess?.isAlive == true
        if (!fastUp && fastModel != null) {
            try {
                val pbFast = ProcessBuilder(
                    whisperBin.absolutePath,
                    "-m", fastModel.absolutePath,
                    "--host", "127.0.0.1",
                    "--port", "8768",
                    "-t", fastThreads.toString(),
                    "-l", "auto",
                    "-bo", "1",
                    "-nt",
                    "-nf",
                    "-sns",
                    "-fa",
                )
                    .directory(context.filesDir)
                    .redirectErrorStream(true)
                    .redirectOutput(ProcessBuilder.Redirect.appendTo(nativeWhisperLogFile))
                nativeWhisperFastProcess = pbFast.start()
                fastUp = true
                Log.i(TAG, "Started native KleidiAI fast-preview whisper-server (${fastModel.name}) on :8768 (${fastThreads}T)")
            } catch (e: Exception) {
                Log.w(TAG, "Failed starting native fast-preview whisper-server: ${e.message}")
            }
        }

        return Pair(primaryUp, fastUp)
    }

    private suspend fun runSupervisorLoop() {
        var rapidFailures = 0
        while (scope.isActive && desiredRunning.get()) {
            _state.value = EmbeddedRuntimeState.STARTING
            _lastError.value = null

            val startedAt = System.currentTimeMillis()
            val exitCode = try {
                launchOnce()
            } catch (e: Exception) {
                Log.e(TAG, "Embedded proot launch failed", e)
                _lastError.value = e.message ?: e.javaClass.simpleName
                _state.value = EmbeddedRuntimeState.ERROR
                -1
            }

            if (!desiredRunning.get()) {
                break
            }

            val livedMs = System.currentTimeMillis() - startedAt
            if (livedMs > 20_000L) {
                rapidFailures = 0
            } else {
                rapidFailures++
            }

            val logTail = readLogTail(500)
            Log.w(TAG, "Embedded proot exited code=$exitCode lived=${livedMs}ms rapidFailures=$rapidFailures\n$logTail")

            if (rapidFailures >= 5) {
                _state.value = EmbeddedRuntimeState.ERROR
                _lastError.value = "Engine exited repeatedly (code $exitCode). ${logTail.takeLast(220)}"
                break
            }

            _state.value = EmbeddedRuntimeState.STARTING
            delay(2500L)
        }
    }

    private fun launchOnce(): Int {
        ensureSysdataAndDirs()
        syncTokenAndClearPids()

        val nativeLibDir = context.applicationInfo.nativeLibraryDir
        val prootBin = File(nativeLibDir, "libproot.so")
        val prootLoader = File(nativeLibDir, "libproot-loader.so")
        if (!prootBin.exists()) {
            error("Missing libproot.so in $nativeLibDir")
        }
        if (!prootLoader.exists()) {
            error("Missing libproot-loader.so in $nativeLibDir")
        }
        // Play Store Termux's proot uses a hardcoded loader path (patched in libproot.so to
        // /data/data/com.agyphone.assistant/files/l) that must symlink to apk_data_file.
        val loaderLink = File("/data/data/${context.packageName}/files/l")
        try {
            loaderLink.delete()
            Os.symlink(prootLoader.absolutePath, loaderLink.absolutePath)
        } catch (e: Exception) {
            Log.w(TAG, "Failed creating loader symlink ${loaderLink.absolutePath}: ${e.message}")
        }

        val rootfsTmp = File(rootfsDir, "tmp")
        if (!rootfsTmp.exists()) rootfsTmp.mkdirs()

        val sysEmpty = File(sysdataDir, "sys_empty")
        val args = mutableListOf(
            prootBin.absolutePath,
            "--kill-on-exit",
            "--link2symlink",
            "--sysvipc",
            "--kernel-release=\\Linux\\localhost\\6.17.0-AgyMobile\\#1 SMP PREEMPT_DYNAMIC\\aarch64\\localdomain\\-1\\",
            "-L",
            "--change-id=0:0",
            "--rootfs=${rootfsDir.absolutePath}",
            "--cwd=/root",
        )

        val binds = listOf(
            "/dev" to "/dev",
            "/proc" to "/proc",
            "/sys" to "/sys",
            "/dev/urandom" to "/dev/random",
            "/proc/self/fd" to "/dev/fd",
            "/proc/self/fd/0" to "/dev/stdin",
            "/proc/self/fd/1" to "/dev/stdout",
            "/proc/self/fd/2" to "/dev/stderr",
            sysEmpty.absolutePath to "/sys/fs/selinux",
            File(sysdataDir, "loadavg").absolutePath to "/proc/loadavg",
            File(sysdataDir, "stat").absolutePath to "/proc/stat",
            File(sysdataDir, "uptime").absolutePath to "/proc/uptime",
            File(sysdataDir, "version").absolutePath to "/proc/version",
            File(sysdataDir, "vmstat").absolutePath to "/proc/vmstat",
            File(sysdataDir, "sysctl_entry_cap_last_cap").absolutePath to "/proc/sys/kernel/cap_last_cap",
            File(sysdataDir, "sysctl_inotify_max_user_watches").absolutePath to "/proc/sys/fs/inotify/max_user_watches",
            File(sysdataDir, "sysctl_kernel_overflowuid").absolutePath to "/proc/sys/kernel/overflowuid",
            File(sysdataDir, "sysctl_kernel_overflowgid").absolutePath to "/proc/sys/kernel/overflowgid",
            rootfsTmp.absolutePath to "/dev/shm",
            "/storage/self/primary" to "/sdcard",
            "/storage/emulated/0" to "/storage/emulated/0",
            "/storage" to "/storage",
            "/apex" to "/apex",
            "/odm" to "/odm",
            "/product" to "/product",
            "/system" to "/system",
            "/system_ext" to "/system_ext",
            "/vendor" to "/vendor",
            "/linkerconfig/ld.config.txt" to "/linkerconfig/ld.config.txt",
            "/linkerconfig/com.android.art/ld.config.txt" to "/linkerconfig/com.android.art/ld.config.txt",
        )

        for ((src, dst) in binds) {
            if (File(src).exists()) {
                args.add("--bind=$src:$dst")
            }
        }

        val bridgePort = settings.bridgePort.value
        val mcpPort = settings.mcpPort.value
        args.addAll(
            listOf(
                "/bin/bash",
                "-lc",
                "/root/agy-phone/bridge/start-bridge.sh --foreground --port $bridgePort --mcp-port $mcpPort",
            ),
        )

        // Truncate log if >2 MB so storage never bloats
        if (logFile.exists() && logFile.length() > 2L * 1024L * 1024L) {
            logFile.writeText("")
        } else if (!logFile.exists()) {
            logFile.createNewFile()
        }

        val (nativeWhisperPrimary, nativeWhisperFast) = startNativeWhisperServers(nativeLibDir)

        val pb = ProcessBuilder(args)
            .directory(context.filesDir)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.to(logFile))

        val env = pb.environment()
        env.clear()
        env["PROOT_LOADER"] = prootLoader.absolutePath
        env["PROOT_TMP_DIR"] = prootTmpDir.absolutePath
        env["LD_LIBRARY_PATH"] = nativeLibDir
        env["HOME"] = "/root"
        env["USER"] = "root"
        env["TERM"] = "xterm-256color"
        env["LANG"] = "C.UTF-8"
        env["PATH"] = "/root/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
        env["AGY_PHONE_TOKEN"] = settings.token.value
        env["PORT"] = bridgePort.toString()
        env["MCP_PORT"] = mcpPort.toString()
        if (nativeWhisperPrimary) {
            env["AGY_NATIVE_WHISPER"] = "1"
        }
        if (nativeWhisperFast) {
            env["WHISPER_FAST_URL"] = "http://127.0.0.1:8768"
        }

        Log.i(TAG, "Starting embedded proot engine (bridge=$bridgePort mcp=$mcpPort)")
        val proc = pb.start()
        activeProcess = proc
        _state.value = EmbeddedRuntimeState.RUNNING
        return proc.waitFor()
    }

    private fun ensureSysdataAndDirs() {
        sysdataDir.mkdirs()
        prootTmpDir.mkdirs()
        File(sysdataDir, "sys_empty").mkdirs()

        val fakeFiles = mapOf(
            "loadavg" to "0.12 0.07 0.02 2/165 765\n",
            "stat" to (
                "cpu  1957 0 2877 93280 262 342 254 87 0 0\n" +
                    "cpu0 31 0 226 12027 82 10 4 9 0 0\n" +
                    "cpu1 45 0 664 11144 21 263 233 12 0 0\n" +
                    "cpu2 494 0 537 11283 27 10 3 8 0 0\n" +
                    "cpu3 359 0 234 11723 24 26 5 7 0 0\n" +
                    "cpu4 295 0 268 11772 10 12 2 12 0 0\n" +
                    "cpu5 270 0 251 11833 15 3 1 10 0 0\n" +
                    "cpu6 430 0 520 11386 30 8 1 12 0 0\n" +
                    "cpu7 30 0 177 12112 10 4 1 7 0 0\n"
                ),
            "uptime" to "124.08 932.80\n",
            "version" to "Linux version 6.17.0-AgyMobile (proot@agymobile) #1 SMP PREEMPT_DYNAMIC aarch64\n",
            "vmstat" to "nr_free_pages 1743136\nnr_zone_inactive_anon 179281\nnr_zone_active_anon 7183\nnr_zone_inactive_file 22858\nnr_zone_active_file 51328\nnr_zone_unevictable 642\nnr_zone_write_pending 0\n",
            "sysctl_entry_cap_last_cap" to "40\n",
            "sysctl_inotify_max_user_watches" to "4096\n",
            "sysctl_kernel_overflowgid" to "65534\n",
            "sysctl_kernel_overflowuid" to "65534\n",
        )
        for ((name, content) in fakeFiles) {
            val f = File(sysdataDir, name)
            if (!f.exists()) {
                f.writeText(content)
            }
        }
    }

    private fun syncTokenAndClearPids() {
        val stateDir = File(rootfsDir, "root/.agy-phone")
        stateDir.mkdirs()
        try {
            Os.chmod(stateDir.absolutePath, 448) // 0700
        } catch (_: Exception) {
        }
        val tokenFile = File(stateDir, "token")
        tokenFile.writeText("${settings.token.value}\n")
        try {
            Os.chmod(tokenFile.absolutePath, 384) // 0600
        } catch (_: Exception) {
        }
        File(stateDir, "whisper.pid").delete()
        File(stateDir, "bridge.pid").delete()
    }

    fun readLogTail(maxChars: Int = 800): String {
        return try {
            if (!logFile.exists()) return ""
            val txt = logFile.readText()
            if (txt.length <= maxChars) txt else txt.takeLast(maxChars)
        } catch (_: Exception) {
            ""
        }
    }

    companion object {
        private const val TAG = "EmbeddedBridgeManager"
        const val WHISPER_TURBO_FILENAME = "ggml-large-v3-turbo-q4_0.bin"
        const val DEFAULT_WHISPER_TURBO_URL =
            "https://github.com/Aizen-pixel/agy-phone/releases/latest/download/ggml-large-v3-turbo-q4_0.bin"
    }
}
