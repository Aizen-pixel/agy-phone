package com.agyphone.assistant.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log

object TermuxLauncher {
    private const val TAG = "TermuxLauncher"
    private const val TERMUX_PACKAGE = "com.termux"
    private const val RUN_COMMAND_SERVICE = "com.termux.app.RunCommandService"
    private const val ACTION_RUN_COMMAND = "com.termux.RUN_COMMAND"
    private const val EXTRA_COMMAND_PATH = "com.termux.RUN_COMMAND_PATH"
    private const val EXTRA_ARGUMENTS = "com.termux.RUN_COMMAND_ARGUMENTS"
    private const val EXTRA_WORKDIR = "com.termux.RUN_COMMAND_WORKDIR"
    private const val EXTRA_BACKGROUND = "com.termux.RUN_COMMAND_BACKGROUND"
    private const val EXTRA_SESSION_ACTION = "com.termux.RUN_COMMAND_SESSION_ACTION"

    fun isTermuxInstalled(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    TERMUX_PACKAGE,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    fun launchBridge(
        context: Context,
        token: String,
        prootDistro: String = "debian",
    ): Boolean {
        if (!isTermuxInstalled(context)) {
            Log.w(TAG, "Termux is not installed")
            return false
        }
        val safeDistro = prootDistro.trim().replace(Regex("[^a-zA-Z0-9._-]"), "").ifEmpty { "debian" }
        val safeToken = token.trim().replace(Regex("[^a-zA-Z0-9._:-]"), "")
        val scriptCmd = buildString {
            append("proot-distro login ")
            append(safeDistro)
            append(" -- bash -lc '/root/agy-phone/bridge/start-bridge.sh")
            if (safeToken.isNotEmpty()) {
                append(" --token ")
                append(safeToken)
            }
            append("'")
        }

        val intent = Intent(ACTION_RUN_COMMAND).apply {
            component = ComponentName(TERMUX_PACKAGE, RUN_COMMAND_SERVICE)
            putExtra(EXTRA_COMMAND_PATH, "/data/data/com.termux/files/usr/bin/bash")
            putExtra(EXTRA_ARGUMENTS, arrayOf("-lc", scriptCmd))
            putExtra(EXTRA_WORKDIR, "/data/data/com.termux/files/home")
            putExtra(EXTRA_BACKGROUND, true)
            putExtra(EXTRA_SESSION_ACTION, "0")
        }

        return try {
            context.startForegroundService(intent)
            true
        } catch (e: Exception) {
            Log.w(TAG, "startForegroundService failed, trying startService", e)
            try {
                context.startService(intent)
                true
            } catch (e2: Exception) {
                Log.e(TAG, "Failed to launch Termux bridge via RUN_COMMAND", e2)
                false
            }
        }
    }
}
