package com.agyphone.assistant

import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.agyphone.assistant.ui.theme.NavBarSurface
import com.agyphone.assistant.ui.theme.StatusAmber
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.voice.VoiceLoopManager

private enum class MainTab(val label: String, val icon: ImageVector, val selectedIcon: ImageVector) {
    CHAT("Chat", Icons.Rounded.ChatBubbleOutline, Icons.Rounded.AutoAwesome),
    SETUP("Setup", Icons.Rounded.VerifiedUser, Icons.Rounded.VerifiedUser),
    SETTINGS("Settings", Icons.Rounded.Tune, Icons.Rounded.Tune)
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
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var currentTab by rememberSaveable { mutableStateOf(MainTab.CHAT) }
    var resumeTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                resumeTick++
                if (AppContainer.bridgeClient.connectionState.value == ConnectionState.DISCONNECTED) {
                    AppContainer.bridgeClient.connect()
                }
                AppContainer.bridgeClient.refreshHealth()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val connectionState by AppContainer.bridgeClient.connectionState.collectAsState()
    val accessibilityReady by AgyAccessibilityService.isConnected.collectAsState()
    val overlayReady = remember(resumeTick) { Settings.canDrawOverlays(context) }
    val needsSetupAttention = connectionState != ConnectionState.CONNECTED || !accessibilityReady || !overlayReady
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
        ) {
            when (currentTab) {
                MainTab.CHAT -> ChatScreen(
                    onOpenSetup = { currentTab = MainTab.SETUP },
                    onOpenSettings = { currentTab = MainTab.SETTINGS },
                )

                MainTab.SETUP -> SetupScreen()

                MainTab.SETTINGS -> SettingsScreen(
                    onOpenSetup = { currentTab = MainTab.SETUP }
                )
            }
        }

        if (!isImeVisible) {
            SlimBottomNavBar(
                currentTab = currentTab,
                needsSetupAttention = needsSetupAttention,
                onSelectTab = { currentTab = it }
            )
        }
    }
}

@Composable
private fun SlimBottomNavBar(
    currentTab: MainTab,
    needsSetupAttention: Boolean,
    onSelectTab: (MainTab) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF1D1C24))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .padding(horizontal = 10.dp)
        ) {
            MainTab.entries.forEach { tab ->
                val selected = currentTab == tab
                val iconVec = if (selected) tab.selectedIcon else tab.icon
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .height(30.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(if (selected) Color(0xFF1D1C25) else Color.Transparent)
                        .clickable { onSelectTab(tab) }
                        .padding(horizontal = 14.dp)
                ) {
                    Icon(
                        imageVector = iconVec,
                        contentDescription = tab.label,
                        tint = if (selected) ElectricCyan else TextMuted,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tab.label,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) TextPrimary else TextMuted
                    )
                    if (tab == MainTab.SETUP && needsSetupAttention) {
                        Spacer(Modifier.width(5.dp))
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(StatusAmber)
                        )
                    }
                }
            }
        }
    }
}
