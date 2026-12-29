package com.agyphone.assistant.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.agyphone.assistant.BuildConfig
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class OtaReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val publishedAt: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val sha256DownloadUrl: String?,
)

sealed interface OtaUpdateState {
    data object Idle : OtaUpdateState
    data object Checking : OtaUpdateState
    data class UpToDate(
        val currentVersion: String,
        val latestVersion: String,
        val checkedAtMs: Long,
    ) : OtaUpdateState

    data class UpdateAvailable(
        val release: OtaReleaseInfo,
    ) : OtaUpdateState

    data class Downloading(
        val release: OtaReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val percent: Int,
    ) : OtaUpdateState

    data class Verifying(
        val release: OtaReleaseInfo,
    ) : OtaUpdateState

    data class ReadyToInstall(
        val release: OtaReleaseInfo,
        val apkFile: File,
        val sha256Verified: Boolean,
    ) : OtaUpdateState

    data class Error(
        val message: String,
    ) : OtaUpdateState
}

enum class OtaInstallResult {
    LAUNCHED_INSTALLER,
    NEED_UNKNOWN_SOURCES_PERMISSION,
    MISSING_APK,
    FAILED,
}

class OtaUpdater(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val _state = MutableStateFlow<OtaUpdateState>(OtaUpdateState.Idle)
    val state: StateFlow<OtaUpdateState> = _state.asStateFlow()

    private val json = Json { ignoreUnknownKeys = true }

    private val httpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var activeJob: Job? = null

    fun currentVersion(): String = BuildConfig.VERSION_NAME

    fun checkForUpdates() {
        if (activeJob?.isActive == true) return
        activeJob = scope.launch {
            _state.value = OtaUpdateState.Checking
            try {
                val request = Request.Builder()
                    .url(GITHUB_LATEST_RELEASE_API)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "AgyMobile/${BuildConfig.VERSION_NAME}")
                    .get()
                    .build()

                val bodyText = httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("GitHub Releases returned HTTP ${response.code}")
                    }
                    response.body?.string().orEmpty()
                }

                val root = json.parseToJsonElement(bodyText).jsonObject
                val tagName = root["tag_name"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                if (tagName.isEmpty()) error("Release metadata missing tag_name")

                val normalizedLatest = tagName.removePrefix("v").removePrefix("V")
                val current = BuildConfig.VERSION_NAME.removePrefix("v").removePrefix("V")

                if (compareSemver(normalizedLatest, current) <= 0) {
                    _state.value = OtaUpdateState.UpToDate(
                        currentVersion = current,
                        latestVersion = normalizedLatest,
                        checkedAtMs = System.currentTimeMillis(),
                    )
                    return@launch
                }

                val assets = root["assets"]?.jsonArray.orEmpty().map { it.jsonObject }
                val apkAsset = assets.firstOrNull { asset ->
                    val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    name.endsWith(".apk", ignoreCase = true)
                } ?: error("Release $tagName does not contain an APK asset yet.")

                val apkName = apkAsset["name"]?.jsonPrimitive?.contentOrNull ?: "Agy-Mobile-$tagName.apk"
                val apkUrl = apkAsset["browser_download_url"]?.jsonPrimitive?.contentOrNull
                    ?: error("Missing APK download URL")
                val apkSize = apkAsset["size"]?.jsonPrimitive?.longOrNull ?: -1L

                val shaAsset = assets.firstOrNull { asset ->
                    val name = asset["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    name.equals("$apkName.sha256", ignoreCase = true) ||
                        (name.endsWith(".sha256", ignoreCase = true) && name.contains("apk", ignoreCase = true))
                }
                val shaUrl = shaAsset?.get("browser_download_url")?.jsonPrimitive?.contentOrNull

                val release = OtaReleaseInfo(
                    tagName = tagName,
                    versionName = normalizedLatest,
                    title = root["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { "Agy Mobile $tagName" }
                        ?: "Agy Mobile $tagName",
                    releaseNotes = root["body"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                    htmlUrl = root["html_url"]?.jsonPrimitive?.contentOrNull
                        ?: "https://github.com/Aizen-pixel/agy-phone/releases/latest",
                    publishedAt = root["published_at"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    apkName = apkName,
                    apkDownloadUrl = apkUrl,
                    apkSizeBytes = apkSize,
                    sha256DownloadUrl = shaUrl,
                )

                // If already downloaded & verified on disk, jump straight to ReadyToInstall
                val cachedApk = File(otaCacheDir(), sanitizeFileName(release.apkName))
                if (cachedApk.isFile && release.apkSizeBytes > 0L && cachedApk.length() == release.apkSizeBytes) {
                    val verified = verifySha256IfAvailable(cachedApk, release.sha256DownloadUrl, strictOnNetworkFail = false)
                    if (verified != false) {
                        _state.value = OtaUpdateState.ReadyToInstall(
                            release = release,
                            apkFile = cachedApk,
                            sha256Verified = verified == true,
                        )
                        return@launch
                    }
                }

                _state.value = OtaUpdateState.UpdateAvailable(release)
            } catch (ce: CancellationException) {
                _state.value = OtaUpdateState.Idle
            } catch (e: Exception) {
                Log.e(TAG, "OTA check failed", e)
                _state.value = OtaUpdateState.Error(e.message ?: "Could not check for updates")
            }
        }
    }

    fun downloadUpdate(release: OtaReleaseInfo) {
        if (activeJob?.isActive == true) return
        activeJob = scope.launch {
            val dir = otaCacheDir().apply { mkdirs() }
            val safeName = sanitizeFileName(release.apkName)
            val partFile = File(dir, "$safeName.part")
            val finalFile = File(dir, safeName)

            try {
                // Clean old cached APKs so cache never bloats
                dir.listFiles()?.forEach { f ->
                    if (f.name != safeName) f.delete()
                }
                partFile.delete()
                _state.value = OtaUpdateState.Downloading(release, 0L, release.apkSizeBytes, 0)

                val req = Request.Builder()
                    .url(release.apkDownloadUrl)
                    .header("User-Agent", "AgyMobile/${BuildConfig.VERSION_NAME}")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { response ->
                    if (!response.isSuccessful) {
                        error("APK download failed (HTTP ${response.code})")
                    }
                    val body = response.body ?: error("Empty APK response")
                    val total = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes
                    var downloaded = 0L
                    var lastEmit = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buf = ByteArray(64 * 1024)
                            while (true) {
                                if (!isActive) throw CancellationException("Cancelled")
                                val n = input.read(buf)
                                if (n < 0) break
                                output.write(buf, 0, n)
                                downloaded += n
                                val now = System.currentTimeMillis()
                                if (now - lastEmit >= 150L) {
                                    lastEmit = now
                                    val pct = if (total > 0L) {
                                        ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                    } else {
                                        0
                                    }
                                    _state.value = OtaUpdateState.Downloading(release, downloaded, total, pct)
                                }
                            }
                            output.flush()
                        }
                    }

                    if (downloaded < 2_000_000L) {
                        error("Downloaded APK looks incomplete (${downloaded / 1024L} KB).")
                    }
                }

                _state.value = OtaUpdateState.Verifying(release)
                val shaResult = verifySha256IfAvailable(partFile, release.sha256DownloadUrl, strictOnNetworkFail = false)
                if (shaResult == false) {
                    partFile.delete()
                    error("SHA-256 verification failed! Downloaded APK does not match official release checksum.")
                }

                if (finalFile.exists()) finalFile.delete()
                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                _state.value = OtaUpdateState.ReadyToInstall(
                    release = release,
                    apkFile = finalFile,
                    sha256Verified = shaResult == true,
                )
            } catch (ce: CancellationException) {
                partFile.delete()
                _state.value = OtaUpdateState.UpdateAvailable(release)
            } catch (e: Exception) {
                Log.e(TAG, "OTA download failed", e)
                partFile.delete()
                _state.value = OtaUpdateState.Error(e.message ?: "APK download failed")
            }
        }
    }

    fun cancelActiveTask() {
        activeJob?.cancel()
        activeJob = null
    }

    fun launchInstall(activityContext: Context, apkFile: File): OtaInstallResult {
        if (!apkFile.isFile || apkFile.length() < 1_000_000L) {
            return OtaInstallResult.MISSING_APK
        }
        return try {
            if (!activityContext.packageManager.canRequestPackageInstalls()) {
                val permIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${activityContext.packageName}"),
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activityContext.startActivity(permIntent)
                return OtaInstallResult.NEED_UNKNOWN_SOURCES_PERMISSION
            }

            val apkUri = FileProvider.getUriForFile(
                activityContext,
                "${activityContext.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activityContext.startActivity(installIntent)
            OtaInstallResult.LAUNCHED_INSTALLER
        } catch (e: Exception) {
            Log.e(TAG, "Failed launching APK installer", e)
            OtaInstallResult.FAILED
        }
    }

    private fun otaCacheDir(): File = File(context.cacheDir, "ota")

    /**
     * Returns:
     * - true: SHA-256 asset fetched and matched downloaded file
     * - false: SHA-256 asset fetched and MISMATCHED downloaded file
     * - null: no SHA-256 asset published or couldn't fetch checksum
     */
    private fun verifySha256IfAvailable(
        apkFile: File,
        shaUrl: String?,
        strictOnNetworkFail: Boolean,
    ): Boolean? {
        if (shaUrl.isNullOrBlank()) return null
        val expectedHex = try {
            val req = Request.Builder()
                .url(shaUrl)
                .header("User-Agent", "AgyMobile/${BuildConfig.VERSION_NAME}")
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return if (strictOnNetworkFail) false else null
                val raw = res.body?.string().orEmpty().trim()
                Regex("""\b([0-9a-fA-F]{64})\b""").find(raw)?.groupValues?.get(1)?.lowercase()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not fetch SHA-256 checksum: ${e.message}")
            return if (strictOnNetworkFail) false else null
        } ?: return null

        val actualHex = computeSha256Hex(apkFile)
        return actualHex.equals(expectedHex, ignoreCase = true)
    }

    private fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = fis.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sanitizeFileName(raw: String): String {
        val cleaned = raw.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
        return if (cleaned.endsWith(".apk", ignoreCase = true)) cleaned else "$cleaned.apk"
    }

    companion object {
        private const val TAG = "OtaUpdater"
        const val GITHUB_LATEST_RELEASE_API =
            "https://api.github.com/repos/Aizen-pixel/agy-phone/releases/latest"

        fun compareSemver(a: String, b: String): Int {
            val pa = a.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val pb = b.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val len = maxOf(pa.size, pb.size)
            for (i in 0 until len) {
                val va = pa.getOrElse(i) { 0 }
                val vb = pb.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }
    }
}
