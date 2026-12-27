package com.agyphone.assistant

import android.app.Application
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.voice.VoiceLoopManager

class AgyPhoneApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppContainer.init(this)
        VoiceLoopManager.init(this)
    }
}
