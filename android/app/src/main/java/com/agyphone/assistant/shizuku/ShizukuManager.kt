package com.agyphone.assistant.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import com.agyphone.assistant.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import rikka.shizuku.Shizuku

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val timedOut: Boolean,
)

data class ShizukuStatusInfo(
    val binderAlive: Boolean,
    val hasPermission: Boolean,
    val version: Int?,
    val uid: Int?,
    val userServiceBound: Boolean,
)

class ShizukuManager(private val context: Context) {
    private val _isBinderAlive = MutableStateFlow(false)
    val isBinderAlive: StateFlow<Boolean> = _isBinderAlive.asStateFlow()

    private val _hasPermission = MutableStateFlow(false)
    val hasPermission: StateFlow<Boolean> = _hasPermission.asStateFlow()

    @Volatile
    private var shellService: IUserShellService? = null

    @Volatile
    private var pendingBind: CompletableDeferred<IUserShellService?>? = null

    @Volatile
    private var initialized = false

    private val bindMutex = Mutex()

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, UserShellService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("shizuku_shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        _isBinderAlive.value = false
        _hasPermission.value = false
        shellService = null
        pendingBind?.complete(null)
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_CODE_SHIZUKU) {
                _hasPermission.value = grantResult == PackageManager.PERMISSION_GRANTED
            }
        }

    private val userServiceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val stub = if (service != null && service.pingBinder()) {
                IUserShellService.Stub.asInterface(service)
            } else {
                null
            }
            shellService = stub
            pendingBind?.complete(stub)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
        }
    }

    fun init() {
        if (initialized) return
        initialized = true
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
            refreshState()
        } catch (e: Throwable) {
            Log.w(TAG, "Shizuku init warning: ${e.message}")
        }
    }

    fun destroy() {
        if (!initialized) return
        initialized = false
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
            if (shellService != null) {
                Shizuku.unbindUserService(userServiceArgs, userServiceConnection, true)
            }
        } catch (e: Throwable) {
            Log.w(TAG, "Shizuku destroy warning: ${e.message}")
        } finally {
            shellService = null
        }
    }

    fun refreshState() {
        val alive = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        _isBinderAlive.value = alive
        _hasPermission.value = if (alive) {
            try {
                !Shizuku.isPreV11() &&
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }
    }

    fun requestPermission() {
        refreshState()
        if (!_isBinderAlive.value) return
        try {
            if (!Shizuku.isPreV11() &&
                Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED
            ) {
                Shizuku.requestPermission(REQUEST_CODE_SHIZUKU)
            }
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to request Shizuku permission", e)
        }
    }

    fun getStatusInfo(): ShizukuStatusInfo {
        refreshState()
        val alive = _isBinderAlive.value
        val version = if (alive) runCatching { Shizuku.getVersion() }.getOrNull() else null
        val uid = if (alive) runCatching { Shizuku.getUid() }.getOrNull() else null
        return ShizukuStatusInfo(
            binderAlive = alive,
            hasPermission = _hasPermission.value,
            version = version,
            uid = uid,
            userServiceBound = shellService?.asBinder()?.pingBinder() == true,
        )
    }

    private suspend fun ensureBoundService(): IUserShellService? = bindMutex.withLock {
        val current = shellService
        if (current != null && current.asBinder().pingBinder()) {
            return@withLock current
        }
        refreshState()
        if (!_isBinderAlive.value || !_hasPermission.value) {
            return@withLock null
        }

        val deferred = CompletableDeferred<IUserShellService?>()
        pendingBind = deferred
        try {
            Shizuku.bindUserService(userServiceArgs, userServiceConnection)
        } catch (e: Throwable) {
            Log.e(TAG, "bindUserService failed", e)
            pendingBind = null
            return@withLock null
        }

        val bound = withTimeoutOrNull(BIND_TIMEOUT_MS) { deferred.await() }
        if (pendingBind === deferred) {
            pendingBind = null
        }
        bound
    }

    suspend fun execShell(command: String, timeoutMs: Long = 10_000L): Result<ShellResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                refreshState()
                if (!_isBinderAlive.value) {
                    error("Shizuku service is not running. Start Shizuku via Wireless Debugging or ADB.")
                }
                if (!_hasPermission.value) {
                    error("Shizuku permission not granted. Grant Shizuku access in Agy Mobile Setup.")
                }
                val service = ensureBoundService()
                    ?: error("Failed to bind Shizuku UserShellService.")
                val raw = service.exec(command, timeoutMs.coerceIn(500L, 60_000L))
                val obj = JSONObject(raw)
                ShellResult(
                    exitCode = obj.optInt("exitCode", -1),
                    stdout = obj.optString("stdout", ""),
                    stderr = obj.optString("stderr", ""),
                    timedOut = obj.optBoolean("timedOut", false),
                )
            }
        }

    companion object {
        private const val TAG = "ShizukuManager"
        private const val REQUEST_CODE_SHIZUKU = 9417
        private const val BIND_TIMEOUT_MS = 6_000L
    }
}
