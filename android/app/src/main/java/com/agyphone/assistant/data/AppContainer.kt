package com.agyphone.assistant.data

import android.content.Context
import com.agyphone.assistant.mcp.PhoneMcpServer
import com.agyphone.assistant.shizuku.ShizukuManager
import com.agyphone.assistant.tools.PhoneToolRegistry

object AppContainer {
    @Volatile
    private var initialized = false

    lateinit var appContext: Context
        private set

    lateinit var settings: SettingsRepository
        private set

    lateinit var bridgeClient: BridgeClient
        private set

    lateinit var shizukuManager: ShizukuManager
        private set

    lateinit var toolRegistry: PhoneToolRegistry
        private set

    lateinit var mcpServer: PhoneMcpServer
        private set

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        appContext = context.applicationContext
        settings = SettingsRepository(appContext)
        bridgeClient = BridgeClient(settings)
        shizukuManager = ShizukuManager(appContext)
        shizukuManager.init()
        toolRegistry = PhoneToolRegistry(appContext, shizukuManager)
        mcpServer = PhoneMcpServer(settings, toolRegistry)
        initialized = true
    }
}
