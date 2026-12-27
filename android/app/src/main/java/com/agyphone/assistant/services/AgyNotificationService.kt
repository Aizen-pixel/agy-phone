package com.agyphone.assistant.services

import android.app.Notification
import android.app.RemoteInput
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationItem(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val subText: String,
    val postTime: Long,
    val isOngoing: Boolean,
    val canReply: Boolean,
)

class AgyNotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        instance = this
        _isConnected.value = true
        Log.i(TAG, "AgyNotificationService connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
    }

    fun listActiveNotifications(): List<NotificationItem> {
        val active: Array<StatusBarNotification> = try {
            activeNotifications ?: emptyArray()
        } catch (e: Exception) {
            Log.w(TAG, "Failed to read activeNotifications: ${e.message}")
            emptyArray()
        }
        return active.map { sbn ->
            val extras = sbn.notification.extras
            val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val text = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
            val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()
            val canReply = findReplyAction(sbn) != null
            NotificationItem(
                key = sbn.key,
                packageName = sbn.packageName,
                title = title,
                text = text,
                subText = subText,
                postTime = sbn.postTime,
                isOngoing = sbn.isOngoing,
                canReply = canReply,
            )
        }
    }

    fun dismissByKey(key: String): Boolean {
        return try {
            cancelNotification(key)
            true
        } catch (e: Exception) {
            Log.e(TAG, "cancelNotification failed", e)
            false
        }
    }

    fun replyToNotification(key: String, replyText: String): Result<Unit> {
        val sbn = activeNotifications?.firstOrNull { it.key == key }
            ?: return Result.failure(IllegalArgumentException("Notification not found for key: $key"))

        val action = findReplyAction(sbn)
            ?: return Result.failure(IllegalStateException("Notification does not support direct reply"))

        val remoteInputs = action.remoteInputs
            ?: return Result.failure(IllegalStateException("No RemoteInput found on reply action"))

        return try {
            val fillInIntent = Intent()
            val resultsBundle = Bundle()
            for (input in remoteInputs) {
                resultsBundle.putCharSequence(input.resultKey, replyText)
            }
            RemoteInput.addResultsToIntent(remoteInputs, fillInIntent, resultsBundle)
            action.actionIntent.send(this, 0, fillInIntent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun findReplyAction(sbn: StatusBarNotification): Notification.Action? {
        val actions = sbn.notification.actions ?: return null
        return actions.firstOrNull { action ->
            action.actionIntent != null && !action.remoteInputs.isNullOrEmpty()
        }
    }

    companion object {
        private const val TAG = "AgyNotificationService"

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        var instance: AgyNotificationService? = null
            private set
    }
}
