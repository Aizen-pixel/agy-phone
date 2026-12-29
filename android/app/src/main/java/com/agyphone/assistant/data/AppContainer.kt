package com.agyphone.assistant.data

import android.content.Context
import com.agyphone.assistant.browser.InAppBrowserController
import com.agyphone.assistant.mcp.PhoneMcpServer
import com.agyphone.assistant.shizuku.ShizukuManager
import com.agyphone.assistant.tools.PhoneToolRegistry
import com.agyphone.assistant.tools.SafetyGuardrailManager

object AppContainer {
    @Volatile
    private var initialized = false

    lateinit var appContext: Context
        private set

    lateinit var settings: SettingsRepository
        private set

    lateinit var embeddedBridge: EmbeddedBridgeManager
        private set

    lateinit var bridgeClient: BridgeClient
        private set

    lateinit var engineInstaller: EngineInstaller
        private set

    lateinit var otaUpdater: OtaUpdater
        private set

    lateinit var backupRestore: BackupRestoreManager
        private set

    lateinit var shizukuManager: ShizukuManager
        private set

    lateinit var inAppBrowser: InAppBrowserController
        private set

    lateinit var automationScheduler: AutomationScheduler
        private set

    lateinit var safetyGuardrails: SafetyGuardrailManager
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
        embeddedBridge = EmbeddedBridgeManager(appContext, settings)
        bridgeClient = BridgeClient(settings)
        engineInstaller = EngineInstaller(appContext, settings, embeddedBridge, bridgeClient)
        otaUpdater = OtaUpdater(appContext)
        backupRestore = BackupRestoreManager(appContext, settings)
        shizukuManager = ShizukuManager(appContext)
        shizukuManager.init()
        inAppBrowser = InAppBrowserController(appContext)
        automationScheduler = AutomationScheduler(appContext, bridgeClient, embeddedBridge)
        safetyGuardrails = SafetyGuardrailManager(appContext, settings)
        toolRegistry = PhoneToolRegistry(appContext, shizukuManager, inAppBrowser, safetyGuardrails)
        mcpServer = PhoneMcpServer(settings, toolRegistry)
        initialized = true
    }
}
