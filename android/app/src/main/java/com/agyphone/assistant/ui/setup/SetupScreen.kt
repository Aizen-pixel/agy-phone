package com.agyphone.assistant.ui.setup

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ConnectionState
import com.agyphone.assistant.data.EmbeddedRuntimeState
import com.agyphone.assistant.data.EngineInstallState
import com.agyphone.assistant.data.TermuxLauncher
import com.agyphone.assistant.services.AgyAccessibilityService
import com.agyphone.assistant.services.AgyForegroundService
import com.agyphone.assistant.services.AgyNotificationService
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.StatusAmber
import com.agyphone.assistant.ui.theme.StatusAmberContainer
import com.agyphone.assistant.ui.theme.StatusGreen
import com.agyphone.assistant.ui.theme.StatusGreenContainer
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val bridge = AppContainer.bridgeClient
    val settings = AppContainer.settings
    val shizuku = AppContainer.shizukuManager

    val connectionState by bridge.connectionState.collectAsState()
    val health by bridge.health.collectAsState()
    val authStatus by bridge.authStatus.collectAsState()
    val embeddedState by AppContainer.embeddedBridge.state.collectAsState()
    val installState by AppContainer.engineInstaller.state.collectAsState()
    val token by settings.token.collectAsState()
    val prootDistro by settings.prootDistroName.collectAsState()
    val mcpPort by settings.mcpPort.collectAsState()

    val accessibilityReady by AgyAccessibilityService.isConnected.collectAsState()
    val notificationReady by AgyNotificationService.isConnected.collectAsState()
    val foregroundRunning by AgyForegroundService.isRunning.collectAsState()
    val shizukuAlive by shizuku.isBinderAlive.collectAsState()
    val shizukuPerm by shizuku.hasPermission.collectAsState()

    var refreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                bridge.refreshHealth()
                bridge.refreshAuthStatus()
                shizuku.refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val runtimePermissions = remember { requiredRuntimePermissions() }
    val grantedPermissionsCount = remember(refreshTick) {
        runtimePermissions.count { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }
    val allRuntimeGranted = grantedPermissionsCount == runtimePermissions.size
    val allFilesGranted = remember(refreshTick) { hasAllFilesAccess(context) }
    val overlayGranted = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val batteryExempt = remember(refreshTick) { isIgnoringBatteryOptimizations(context) }
    val termuxInstalled = remember(refreshTick) { TermuxLauncher.isTermuxInstalled(context) }

    var registeringMcp by remember { mutableStateOf(false) }
    var mcpRegisterStatus by remember { mutableStateOf<String?>(null) }
    var startingLogin by remember { mutableStateOf(false) }
    var completingLogin by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    val bridgeConnected = connectionState == ConnectionState.CONNECTED
    val usingEmbedded = embeddedState != EmbeddedRuntimeState.MISSING_ROOTFS && AppContainer.embeddedBridge.hasRootfs()
    val whisperUp = health?.whisperUp == true
    val mcpReady = health?.phoneMcpUp == true
    val shizukuReady = shizukuAlive && shizukuPerm

    val completedSteps = listOf(
        bridgeConnected,
        accessibilityReady,
        notificationReady,
        overlayGranted,
        allFilesGranted,
        allRuntimeGranted,
        shizukuReady,
        batteryExempt
    ).count { it }
    val totalSteps = 8
    val pct = completedSteps * 100 / totalSteps

    Scaffold(
        containerColor = AmoledBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = SurfaceElevated,
                    contentColor = TextPrimary,
                    actionColor = ElectricCyan,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0, 0, 0, 0),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AmoledBlack,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Text(
                        text = "Setup",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    IconButton(
                        onClick = {
                            refreshTick++
                            AgyForegroundService.start(context)
                            bridge.connect()
                            bridge.refreshHealth()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh status",
                            tint = TextSecondary
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Compact Readiness Overview
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "System Readiness",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "$completedSteps of $totalSteps capabilities active · ${if (foregroundRunning) "MCP :$mcpPort" else "MCP stopped"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (completedSteps == totalSteps) StatusGreen else ElectricCyan
                            )
                        }

                        LinearProgressIndicator(
                            progress = { completedSteps.toFloat() / totalSteps.toFloat() },
                            color = if (completedSteps == totalSteps) StatusGreen else ElectricCyan,
                            trackColor = SurfaceElevated,
                            gapSize = 0.dp,
                            drawStopIndicator = {},
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            StatusMiniChip(
                                label = "Bridge",
                                ok = bridgeConnected,
                                modifier = Modifier.weight(1f)
                            )
                            StatusMiniChip(
                                label = "Whisper",
                                ok = whisperUp,
                                modifier = Modifier.weight(1f)
                            )
                            StatusMiniChip(
                                label = "MCP",
                                ok = mcpReady,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Section: AI Engine & Antigravity Account
            item {
                SetupGroupHeader("AI Engine & Account")
                val needEngineDownload = !usingEmbedded ||
                    installState is EngineInstallState.Downloading ||
                    installState is EngineInstallState.Extracting ||
                    installState is EngineInstallState.Failed

                if (needEngineDownload) {
                    EngineInstallCard(
                        installState = installState,
                        onDownload = { AppContainer.engineInstaller.startInstall() },
                        onCancel = { AppContainer.engineInstaller.cancelInstall() }
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = SurfaceDark,
                        border = BorderStroke(0.6.dp, SurfaceBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            SetupRow(
                                icon = Icons.Rounded.Download,
                                title = "Built-in AI Engine",
                                subtitle = "Installed · proot + Node + agy ${health?.agyVersion ?: ""} + Whisper".trim(),
                                isReady = true,
                                actionLabel = "Update",
                                onAction = { AppContainer.engineInstaller.startInstall() }
                            )
                            RowDivider()
                            val acctSub = when {
                                !bridgeConnected -> "Waiting for engine…"
                                !authStatus.checked -> "Checking sign-in status…"
                                authStatus.signedIn -> "Signed in${authStatus.account?.let { " as $it" } ?: ""}"
                                else -> "Not signed in — tap below to sign in"
                            }
                            SetupRow(
                                icon = Icons.Rounded.AccountCircle,
                                title = "Antigravity Account",
                                subtitle = acctSub,
                                isReady = bridgeConnected && authStatus.checked && authStatus.signedIn,
                                showCheckWhenReady = false,
                                actionLabel = if (authStatus.signedIn) "Sign out" else "Refresh",
                                onAction = {
                                    if (authStatus.signedIn) {
                                        showSignOutDialog = true
                                    } else {
                                        bridge.refreshAuthStatus()
                                    }
                                }
                            )
                        }
                    }

                    if (bridgeConnected && authStatus.checked && !authStatus.signedIn) {
                        Spacer(Modifier.height(10.dp))
                        AntigravitySignInCard(
                            authStatus = authStatus,
                            startingLogin = startingLogin,
                            completingLogin = completingLogin,
                            onStartLogin = {
                                if (startingLogin) return@AntigravitySignInCard
                                startingLogin = true
                                scope.launch {
                                    val res = bridge.startAntigravityLogin()
                                    startingLogin = false
                                    res.onSuccess { url ->
                                        safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: "Failed to start sign-in")
                                    }
                                }
                            },
                            onCompleteLogin = { code ->
                                if (completingLogin) return@AntigravitySignInCard
                                completingLogin = true
                                scope.launch {
                                    val res = bridge.completeAntigravityLogin(code)
                                    completingLogin = false
                                    res.onSuccess { status ->
                                        snackbarHostState.showSnackbar(
                                            "Signed in${status.account?.let { " as $it" } ?: ""}"
                                        )
                                    }.onFailure { err ->
                                        snackbarHostState.showSnackbar(err.message ?: "Sign-in failed")
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Section: Services
            item {
                SetupGroupHeader("Services")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        val bridgeDetail = buildString {
                            append(
                                when (connectionState) {
                                    ConnectionState.CONNECTED -> "Connected"
                                    ConnectionState.CONNECTING -> "Starting…"
                                    ConnectionState.DISCONNECTED -> "Offline"
                                }
                            )
                            if (usingEmbedded) append(" · built-in")
                            health?.agyVersion?.let { append(" · agy $it") }
                            if (!usingEmbedded && !termuxInstalled) append(" · Termux missing")
                        }

                        SetupRow(
                            icon = Icons.Rounded.Terminal,
                            title = if (usingEmbedded) "Built-in Agy Engine" else "Termux Agy Bridge",
                            subtitle = bridgeDetail,
                            isReady = bridgeConnected,
                            actionLabel = if (bridgeConnected) "Restart" else if (usingEmbedded) "Start" else "Launch",
                            onAction = {
                                if (usingEmbedded) {
                                    AppContainer.embeddedBridge.restart()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Restarting built-in engine…")
                                        kotlinx.coroutines.delay(1500L)
                                        bridge.pollUntilConnected(attempts = 18, intervalMs = 1000L)
                                    }
                                } else if (bridgeConnected) {
                                    bridge.connect()
                                    bridge.refreshHealth()
                                } else {
                                    val result = TermuxLauncher.launchBridgeDetailed(context, token, prootDistro)
                                    scope.launch {
                                        when (result) {
                                            TermuxLauncher.LaunchResult.RUN_COMMAND_SENT -> {
                                                snackbarHostState.showSnackbar("Starting Termux bridge…")
                                                bridge.pollUntilConnected()
                                            }
                                            TermuxLauncher.LaunchResult.TERMUX_ACTIVITY_OPENED -> {
                                                snackbarHostState.showSnackbar("Starting bridge in Termux…")
                                                kotlinx.coroutines.delay(2200L)
                                                TermuxLauncher.bringAgyMobileToFront(context)
                                                bridge.pollUntilConnected()
                                            }
                                            TermuxLauncher.LaunchResult.TERMUX_NOT_INSTALLED -> {
                                                snackbarHostState.showSnackbar("Termux app is not installed")
                                            }
                                            TermuxLauncher.LaunchResult.FAILED -> {
                                                snackbarHostState.showSnackbar("Could not open Termux — run ./start-agy.sh manually")
                                            }
                                        }
                                    }
                                }
                            }
                        )

                        RowDivider()

                        SetupRow(
                            icon = Icons.Rounded.Extension,
                            title = "Register Phone MCP",
                            subtitle = mcpRegisterStatus ?: "35 tools at 127.0.0.1:$mcpPort/mcp",
                            isReady = mcpReady,
                            loading = registeringMcp,
                            actionLabel = "Sync",
                            onAction = {
                                if (registeringMcp) return@SetupRow
                                registeringMcp = true
                                scope.launch {
                                    val result = bridge.registerPhoneMcp()
                                    registeringMcp = false
                                    result.onSuccess {
                                        mcpRegisterStatus = "Registered in agy"
                                        bridge.refreshHealth()
                                        snackbarHostState.showSnackbar("Phone MCP registered in agy")
                                    }.onFailure { err ->
                                        mcpRegisterStatus = err.message ?: "Bridge unreachable"
                                        snackbarHostState.showSnackbar("Registration failed")
                                    }
                                }
                            }
                        )

                        RowDivider()

                        val shizukuSubtitle = when {
                            shizukuReady -> "Authorized & ready"
                            shizukuAlive -> "Tap Grant to authorize"
                            else -> "Start Shizuku app first"
                        }
                        SetupRow(
                            icon = Icons.Rounded.Security,
                            title = "Shizuku Bridge",
                            subtitle = shizukuSubtitle,
                            isReady = shizukuReady,
                            actionLabel = "Grant",
                            onAction = {
                                shizuku.requestPermission()
                                if (!shizukuAlive) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Start Shizuku first via Wireless Debugging")
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Section: Permissions
            item {
                SetupGroupHeader("Permissions")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SetupRow(
                            icon = Icons.Rounded.AccessibilityNew,
                            title = "Accessibility Service",
                            subtitle = "Screen tree, taps, swipes & typing",
                            isReady = accessibilityReady,
                            actionLabel = "Open",
                            onAction = {
                                safeStartActivity(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                            }
                        )
                        RowDivider()
                        SetupRow(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Notification Listener",
                            subtitle = "Read, dismiss & reply to alerts",
                            isReady = notificationReady,
                            actionLabel = "Open",
                            onAction = {
                                safeStartActivity(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            }
                        )
                        RowDivider()
                        SetupRow(
                            icon = Icons.Rounded.Layers,
                            title = "Floating Overlay",
                            subtitle = "Launcher orb & emergency stop pill",
                            isReady = overlayGranted,
                            actionLabel = "Grant",
                            onAction = {
                                safeStartActivity(
                                    context,
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                )
                            }
                        )
                        RowDivider()
                        SetupRow(
                            icon = Icons.Rounded.FolderOpen,
                            title = "All Files Access",
                            subtitle = if (allFilesGranted) {
                                "Full /sdcard & Android storage access granted"
                            } else {
                                "Allow full /sdcard & Android file access for agy"
                            },
                            isReady = allFilesGranted,
                            actionLabel = "Grant",
                            onAction = { requestAllFilesAccess(context) }
                        )
                        RowDivider()
                        val missingNames = remember(refreshTick) {
                            runtimePermissions.filter {
                                ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                            }.map { shortPermissionLabel(it) }
                        }
                        SetupRow(
                            icon = Icons.Rounded.VerifiedUser,
                            title = "Runtime Permissions ($grantedPermissionsCount/${runtimePermissions.size})",
                            subtitle = if (allRuntimeGranted) {
                                "Mic, camera, SMS, calls, contacts & calendar"
                            } else {
                                "Missing: ${missingNames.joinToString(", ")}"
                            },
                            isReady = allRuntimeGranted,
                            actionLabel = "Allow",
                            onAction = {
                                permissionLauncher.launch(runtimePermissions.toTypedArray())
                            }
                        )
                    }
                }
            }

            // Section: Background & Assistant
            item {
                SetupGroupHeader("Background & Trigger")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        SetupRow(
                            icon = Icons.Rounded.BatteryChargingFull,
                            title = "Battery Unrestricted",
                            subtitle = if (usingEmbedded) {
                                "Keeps Agy Mobile alive in the background on mobile data"
                            } else {
                                "Keeps Agy Mobile & Termux alive on mobile data"
                            },
                            isReady = batteryExempt,
                            actionLabel = "Allow",
                            onAction = { requestBatteryOptimizationExemption(context) }
                        )
                        RowDivider()
                        SetupRow(
                            icon = Icons.Rounded.RecordVoiceOver,
                            title = "Default Assistant App",
                            subtitle = "Summon Agy Mobile with system gesture",
                            isReady = overlayGranted,
                            showCheckWhenReady = false,
                            actionLabel = "Set",
                            onAction = {
                                safeStartActivity(context, Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                            }
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = SurfaceElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("Sign out of Antigravity?") },
            text = {
                Text("This clears your saved Google Antigravity credentials on this phone so you can sign in with another account.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        scope.launch {
                            bridge.logoutAntigravity()
                                .onSuccess { snackbarHostState.showSnackbar("Signed out") }
                                .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "Sign out failed") }
                        }
                    }
                ) {
                    Text("Sign out", color = ElectricCyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SetupGroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = TextMuted,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = SurfaceBorder,
        modifier = Modifier.padding(start = 58.dp, end = 16.dp)
    )
}

@Composable
private fun StatusMiniChip(
    label: String,
    ok: Boolean,
    modifier: Modifier = Modifier
) {
    val dot = if (ok) StatusGreen else StatusAmber
    val bg = if (ok) StatusGreenContainer else StatusAmberContainer
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = bg,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "$label · ${if (ok) "up" else "off"}",
                style = MaterialTheme.typography.labelSmall,
                color = dot,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SetupRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isReady: Boolean,
    actionLabel: String,
    loading: Boolean = false,
    showCheckWhenReady: Boolean = true,
    onAction: () -> Unit
) {
    val accent = if (isReady) StatusGreen else ElectricCyan
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onAction)
            .padding(horizontal = 14.dp, vertical = 13.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(if (isReady) StatusGreenContainer else SurfaceElevated)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isReady) StatusGreen else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
                color = ElectricCyan
            )
        } else if (isReady && showCheckWhenReady) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Ready",
                tint = StatusGreen,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ElectricCyanContainer,
                modifier = Modifier.clickable(onClick = onAction)
            ) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

private fun requiredRuntimePermissions(): List<String> = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    add(Manifest.permission.CAMERA)
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    add(Manifest.permission.READ_CONTACTS)
    add(Manifest.permission.WRITE_CONTACTS)
    add(Manifest.permission.READ_SMS)
    add(Manifest.permission.SEND_SMS)
    add(Manifest.permission.CALL_PHONE)
    add(Manifest.permission.READ_CALENDAR)
    add(Manifest.permission.WRITE_CALENDAR)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        add(Manifest.permission.POST_NOTIFICATIONS)
        add(Manifest.permission.READ_MEDIA_IMAGES)
        add(Manifest.permission.READ_MEDIA_VIDEO)
        add(Manifest.permission.READ_MEDIA_AUDIO)
    } else {
        add(Manifest.permission.READ_EXTERNAL_STORAGE)
    }
}

private fun shortPermissionLabel(permission: String): String = when (permission) {
    Manifest.permission.RECORD_AUDIO -> "Mic"
    Manifest.permission.CAMERA -> "Camera"
    Manifest.permission.ACCESS_FINE_LOCATION -> "Location"
    Manifest.permission.ACCESS_COARSE_LOCATION -> "Coarse Loc"
    Manifest.permission.READ_CONTACTS -> "Contacts"
    Manifest.permission.WRITE_CONTACTS -> "Write Contacts"
    Manifest.permission.READ_SMS -> "Read SMS"
    Manifest.permission.SEND_SMS -> "Send SMS"
    Manifest.permission.CALL_PHONE -> "Calls"
    Manifest.permission.READ_CALENDAR -> "Calendar"
    Manifest.permission.WRITE_CALENDAR -> "Write Cal"
    Manifest.permission.POST_NOTIFICATIONS -> "Notifications"
    Manifest.permission.READ_MEDIA_IMAGES -> "Photos"
    Manifest.permission.READ_MEDIA_VIDEO -> "Videos"
    Manifest.permission.READ_MEDIA_AUDIO -> "Audio"
    Manifest.permission.READ_EXTERNAL_STORAGE -> "Storage"
    else -> permission.substringAfterLast('.')
}

private fun hasAllFilesAccess(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }
}

private fun requestAllFilesAccess(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val direct = Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        if (!safeStartActivity(context, direct)) {
            safeStartActivity(context, Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
        }
    } else {
        safeStartActivity(
            context,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        )
    }
}

private fun isIgnoringBatteryOptimizations(context: Context): Boolean {
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
    return pm.isIgnoringBatteryOptimizations(context.packageName)
}

@SuppressLint("BatteryLife")
private fun requestBatteryOptimizationExemption(context: Context) {
    val direct = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}")
    )
    if (!safeStartActivity(context, direct)) {
        safeStartActivity(context, Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
}

private fun safeStartActivity(context: Context, intent: Intent): Boolean {
    return try {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    } catch (_: Exception) {
        false
    }
}
