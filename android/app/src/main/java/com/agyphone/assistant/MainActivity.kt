package com.agyphone.assistant

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ConnectionState
import com.agyphone.assistant.services.AgyAccessibilityService
import com.agyphone.assistant.services.AgyForegroundService
import com.agyphone.assistant.ui.chat.ChatScreen
import com.agyphone.assistant.ui.settings.SettingsScreen
import com.agyphone.assistant.ui.setup.SetupScreen
import com.agyphone.assistant.ui.theme.AgyPhoneTheme
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.StatusAmber
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.voice.VoiceLoopManager

private enum class MainTab(val label: String, val icon: ImageVector) {
    CHAT("Chat", Icons.Default.ChatBubble),
    SETUP("Setup", Icons.Default.Checklist),
    SETTINGS("Settings", Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        AppContainer.init(this)
        VoiceLoopManager.init(this)
        AgyForegroundService.start(this)

        setContent {
            AgyPhoneTheme {
                AgyPhoneRootScreen()
            }
        }
    }
}

@Composable
private fun AgyPhoneRootScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentTab by rememberSaveable { mutableStateOf(MainTab.CHAT) }
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val connectionState by AppContainer.bridgeClient.connectionState.collectAsState()
    val accessibilityReady by AgyAccessibilityService.isConnected.collectAsState()
    val overlayReady = remember(resumeTick) { Settings.canDrawOverlays(context) }
    val needsSetupAttention = connectionState != ConnectionState.CONNECTED || !accessibilityReady || !overlayReady

    Scaffold(
        containerColor = AmoledBlack,
        bottomBar = {
            NavigationBar(
                containerColor = SurfaceDark,
                tonalElevation = 0.dp
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationBarItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = {
                            if (tab == MainTab.SETUP && needsSetupAttention) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = StatusAmber)
                                    }
                                ) {
                                    Icon(imageVector = tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(imageVector = tab.icon, contentDescription = tab.label)
                            }
                        },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ElectricCyan,
                            selectedTextColor = ElectricCyan,
                            indicatorColor = ElectricCyanContainer,
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (currentTab) {
                MainTab.CHAT -> ChatScreen(
                    onOpenSetup = { currentTab = MainTab.SETUP }
                )

                MainTab.SETUP -> SetupScreen()

                MainTab.SETTINGS -> SettingsScreen(
                    onOpenSetup = { currentTab = MainTab.SETUP }
                )
            }
        }
    }
}
