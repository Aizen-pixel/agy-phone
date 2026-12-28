package com.agyphone.assistant.services

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.agyphone.assistant.R
import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

class AgyForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        AppContainer.init(applicationContext)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP_TURN -> {
                AppBus.requestStop()
                return START_STICKY
            }
            ACTION_STOP_SERVICE -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val initialNotification = buildNotification(
            status = "Starting local MCP & Bridge…",
        )
        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val preferredFgType = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> {
                if (hasMicPermission) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                }
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                if (hasMicPermission) ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE else 0
            }
            else -> 0
        }
        val fallbackFgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        try {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, initialNotification, preferredFgType)
        } catch (_: SecurityException) {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, initialNotification, fallbackFgType)
        }

        if (!_isRunning.value) {
            _isRunning.value = true
            startCoreLoops()
        }

        return START_STICKY
    }

    private fun startCoreLoops() {
        try {
            AppContainer.mcpServer.start()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start PhoneMcpServer", e)
        }
        AppContainer.automationScheduler.startLoop()
        if (AppContainer.embeddedBridge.hasRootfs()) {
            AppContainer.embeddedBridge.start()
            AppContainer.bridgeClient.pollUntilConnected(attempts = 20, intervalMs = 1000L)
        } else {
            AppContainer.bridgeClient.connect()
        }

        serviceScope.launch {
            AppBus.stopRequested.collect {
                Log.i(TAG, "Stop requested via AppBus — aborting active turn")
                AppContainer.bridgeClient.stopCurrentTurn()
                AppBus.setActiveAutomationTool(null)
            }
        }

        serviceScope.launch {
            AppContainer.settings.mcpPort.drop(1).collect { newPort ->
                Log.i(TAG, "MCP port changed to $newPort — restarting PhoneMcpServer")
                try {
                    AppContainer.mcpServer.start()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to restart PhoneMcpServer on port $newPort", e)
                }
            }
        }

        serviceScope.launch {
            combine(
                AppContainer.bridgeClient.connectionState,
                AppBus.activeAutomationTool,
            ) { conn, activeTool ->
                when {
                    activeTool != null -> "Running tool: $activeTool"
                    conn == ConnectionState.CONNECTED ->
                        "Connected • MCP :${AppContainer.settings.mcpPort.value}"
                    conn == ConnectionState.CONNECTING -> "Starting Agy Engine…"
                    else -> "Waiting for Agy Engine • MCP :${AppContainer.settings.mcpPort.value}"
                }
            }.collect { statusText ->
                updateNotification(statusText)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        _isRunning.value = false
        serviceScope.cancel()
        AppContainer.automationScheduler.stopLoop()
        try {
            AppContainer.mcpServer.stop()
        } catch (e: Exception) {
            Log.w(TAG, "Error stopping PhoneMcpServer: ${e.message}")
        }
        AppContainer.bridgeClient.disconnect()
        AppContainer.embeddedBridge.stop()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Agy Mobile Core Service",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps the local MCP server and built-in Agy engine alive"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun updateNotification(status: String) {
        try {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(NOTIFICATION_ID, buildNotification(status))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update notification: ${e.message}")
        }
    }

    private fun buildNotification(status: String): Notification {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?.apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        val contentPi = launchIntent?.let {
            PendingIntent.getActivity(
                this,
                0,
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val stopTurnIntent = Intent(this, AgyForegroundService::class.java).apply {
            action = ACTION_STOP_TURN
        }
        val stopTurnPi = PendingIntent.getService(
            this,
            1,
            stopTurnIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopServiceIntent = Intent(this, AgyForegroundService::class.java).apply {
            action = ACTION_STOP_SERVICE
        }
        val stopServicePi = PendingIntent.getService(
            this,
            2,
            stopServiceIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Agy Mobile")
            .setContentText(status)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPi)
            .addAction(0, "Stop Turn", stopTurnPi)
            .addAction(0, "Shutdown", stopServicePi)
            .build()
    }

    companion object {
        private const val TAG = "AgyForegroundService"
        private const val CHANNEL_ID = "agy_phone_core_service"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_STOP_TURN = "com.agyphone.assistant.action.STOP_TURN"
        private const val ACTION_STOP_SERVICE = "com.agyphone.assistant.action.STOP_SERVICE"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, AgyForegroundService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, AgyForegroundService::class.java)
            context.stopService(intent)
        }
    }
}
