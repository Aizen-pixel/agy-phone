package com.agyphone.assistant.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import com.agyphone.assistant.R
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
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@Serializable
data class ScheduledAutomation(
    val id: String = UUID.randomUUID().toString().take(8),
    val title: String,
    val prompt: String,
    val nextRunAtMs: Long,
    val repeatMinutes: Int = 0, // 0 = one-shot timer
    val enabled: Boolean = true,
    val lastRunAtMs: Long? = null,
    val lastResult: String = "",
)

class AutomationScheduler(
    private val context: Context,
    private val bridgeClient: BridgeClient,
    private val embeddedBridge: EmbeddedBridgeManager,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
    private val storeFile = File(context.filesDir, "automations.json")

    private val _jobs = MutableStateFlow<List<ScheduledAutomation>>(emptyList())
    val jobs: StateFlow<List<ScheduledAutomation>> = _jobs.asStateFlow()

    @Volatile
    private var tickerJob: Job? = null

    init {
        loadFromDisk()
        ensureChannel()
    }

    fun startLoop() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                try {
                    checkDueJobs()
                } catch (e: Exception) {
                    Log.w(TAG, "Scheduler tick error: ${e.message}")
                }
                delay(20_000L)
            }
        }
    }

    fun stopLoop() {
        tickerJob?.cancel()
        tickerJob = null
    }

    fun addJob(
        title: String,
        prompt: String,
        delayMinutes: Int = 5,
        repeatMinutes: Int = 0,
    ): ScheduledAutomation {
        val safeDelay = delayMinutes.coerceAtLeast(1)
        val item = ScheduledAutomation(
            title = title.trim().ifEmpty { prompt.take(36) },
            prompt = prompt.trim(),
            nextRunAtMs = System.currentTimeMillis() + safeDelay * 60_000L,
            repeatMinutes = repeatMinutes.coerceAtLeast(0),
            enabled = true,
        )
        _jobs.value = listOf(item) + _jobs.value
        saveToDisk()
        return item
    }

    fun toggleJob(id: String, enabled: Boolean) {
        _jobs.value = _jobs.value.map {
            if (it.id == id) {
                val next = if (enabled && it.nextRunAtMs < System.currentTimeMillis()) {
                    System.currentTimeMillis() + (it.repeatMinutes.takeIf { m -> m > 0 } ?: 5) * 60_000L
                } else {
                    it.nextRunAtMs
                }
                it.copy(enabled = enabled, nextRunAtMs = next)
            } else {
                it
            }
        }
        saveToDisk()
    }

    fun deleteJob(id: String) {
        _jobs.value = _jobs.value.filterNot { it.id == id }
        saveToDisk()
    }

    fun runNow(id: String) {
        val job = _jobs.value.firstOrNull { it.id == id } ?: return
        scope.launch { executeJob(job, manual = true) }
    }

    private suspend fun checkDueJobs() {
        val now = System.currentTimeMillis()
        val due = _jobs.value.filter { it.enabled && it.nextRunAtMs <= now }
        for (job in due) {
            executeJob(job, manual = false)
        }
    }

    private suspend fun executeJob(job: ScheduledAutomation, manual: Boolean) {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wl = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AgyMobile:Automation")?.apply {
            acquire(120_000L)
        }
        try {
            if (embeddedBridge.hasRootfs() && bridgeClient.connectionState.value != ConnectionState.CONNECTED) {
                embeddedBridge.start()
                bridgeClient.pollUntilConnected(attempts = 10, intervalMs = 1000L)
                delay(2500L)
            }
            val now = System.currentTimeMillis()
            val res = bridgeClient.askBtw(job.prompt)
            val summary = res.fold(
                onSuccess = { it.answer.trim().take(280) },
                onFailure = { "Error: ${it.message}" },
            )
            _jobs.value = _jobs.value.map { cur ->
                if (cur.id != job.id) {
                    cur
                } else if (!manual && cur.repeatMinutes <= 0) {
                    cur.copy(enabled = false, lastRunAtMs = now, lastResult = summary)
                } else {
                    val nextMs = if (cur.repeatMinutes > 0) now + cur.repeatMinutes * 60_000L else cur.nextRunAtMs
                    cur.copy(nextRunAtMs = nextMs, lastRunAtMs = now, lastResult = summary)
                }
            }
            saveToDisk()
            notifyCompletion(job.title, summary.ifBlank { "Completed." })
        } finally {
            try {
                if (wl?.isHeld == true) wl.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun ensureChannel() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Agy Mobile Automations",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Completion alerts for scheduled /schedule and /automation tasks"
        }
        nm.createNotificationChannel(ch)
    }

    private fun notifyCompletion(title: String, body: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = launch?.let {
            PendingIntent.getActivity(
                context,
                title.hashCode(),
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Automation: $title")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        nm.notify(4200 + (title.hashCode() and 0x7FF), notif)
    }

    private fun loadFromDisk() {
        try {
            if (!storeFile.exists()) return
            val raw = storeFile.readText()
            if (raw.isNotBlank()) {
                _jobs.value = json.decodeFromString(raw)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not load automations: ${e.message}")
        }
    }

    private fun saveToDisk() {
        try {
            storeFile.writeText(json.encodeToString(_jobs.value))
        } catch (e: Exception) {
            Log.w(TAG, "Could not save automations: ${e.message}")
        }
    }

    companion object {
        private const val TAG = "AutomationScheduler"
        private const val CHANNEL_ID = "agy_mobile_automations"
    }
}
