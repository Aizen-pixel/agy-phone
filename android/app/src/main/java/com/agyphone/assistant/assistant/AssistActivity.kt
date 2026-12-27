package com.agyphone.assistant.assistant

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import com.agyphone.assistant.MainActivity
import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.overlay.FloatingOverlayService
import com.agyphone.assistant.services.AgyForegroundService
import com.agyphone.assistant.voice.VoiceLoopManager

/**
 * Transparent trampoline Activity for `android.intent.action.ASSIST`.
 * Starts the foreground + floating overlay services, expands the quick-chat/voice panel,
 * optionally begins voice listening, and finishes immediately.
 */
class AssistActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        AppContainer.init(this)
        VoiceLoopManager.init(this)
        AgyForegroundService.start(this)

        val shouldStartVoice = intent?.getBooleanExtra(EXTRA_START_VOICE, true) ?: true

        if (Settings.canDrawOverlays(this)) {
            FloatingOverlayService.start(
                context = this,
                expand = true,
                startVoice = shouldStartVoice
            )
            AppBus.openOverlayEvents.tryEmit(true)
        } else {
            // Fall back to main app so the user can grant overlay permission
            val mainIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(mainIntent)
        }

        finish()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    companion object {
        const val EXTRA_START_VOICE = "extra_start_voice"
    }
}
