package com.agyphone.assistant.ui.setup

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ConnectionState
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
import com.agyphone.assistant.ui.theme.VividViolet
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
    val token by settings.token.collectAsState()
    val prootDistro by settings.prootDistroName.collectAsState()
    val mcpPort by settings.mcpPort.collectAsState()

    val accessibilityReady by AgyAccessibilityService.isConnected.collectAsState()
    val notificationReady by AgyNotificationService.isConnected.collectAsState()
    val foregroundRunning by AgyForegroundService.isRunning.collectAsState()
    val shizukuAlive by shizuku.isBinderAlive.collectAsState()
    val shizukuPerm by shizuku.hasPermission.collectAsState()

    // Trigger re-evaluation when returning from Android Settings screens
    var refreshTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick++
                bridge.refreshHealth()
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
    val overlayGranted = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val batteryExempt = remember(refreshTick) { isIgnoringBatteryOptimizations(context) }
    val termuxInstalled = remember(refreshTick) { TermuxLauncher.isTermuxInstalled(context) }

    var registeringMcp by remember { mutableStateOf(false) }
    var mcpRegisterStatus by remember { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    val bridgeConnected = connectionState == ConnectionState.CONNECTED
    val shizukuReady = shizukuAlive && shizukuPerm

    val completedSteps = listOf(
        bridgeConnected,
        accessibilityReady,
        notificationReady,
        overlayGranted,
        allRuntimeGranted,
        shizukuReady,
        batteryExempt
    ).count { it }
    val totalSteps = 7

    Scaffold(
        containerColor = AmoledBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AmoledBlack,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Column {
                        Text(
                            text = "Setup Checklist",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "$completedSteps of $totalSteps capabilities active",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (completedSteps == totalSteps) StatusGreen else ElectricCyan
                        )
                    }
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
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh status",
                            tint = ElectricCyan
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Readiness progress card
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceDark,
                    border = BorderStroke(1.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "System Readiness",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "${(completedSteps * 100 / totalSteps)}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (completedSteps == totalSteps) StatusGreen else ElectricCyan
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { completedSteps.toFloat() / totalSteps.toFloat() },
                            color = if (completedSteps == totalSteps) StatusGreen else ElectricCyan,
                            trackColor = SurfaceElevated,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Foreground MCP Service: ${if (foregroundRunning) "Running (127.0.0.1:$mcpPort)" else "Stopped"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (foregroundRunning) StatusGreen else StatusAmber
                        )
                    }
                }
            }

            // 1. Termux Bridge
            item {
                val bridgeDetail = buildString {
                    append(
                        when (connectionState) {
                            ConnectionState.CONNECTED -> "Connected"
                            ConnectionState.CONNECTING -> "Connecting..."
                            ConnectionState.DISCONNECTED -> "Disconnected"
                        }
                    )
                    health?.let { h ->
                        h.agyVersion?.let { append(" · agy $it") }
                        append(" · whisper: ${if (h.whisperUp) "up" else "down"}")
                        append(" · phone MCP: ${if (h.phoneMcpUp) "up" else "down"}")
                    }
                    if (!termuxInstalled) {
                        append("\nTermux app not detected.")
                    }
                }

                SetupCheckCard(
                    icon = Icons.Default.Terminal,
                    title = "Termux Agy Bridge",
                    subtitle = bridgeDetail,
                    isReady = bridgeConnected,
                    readyLabel = "Connected",
                    pendingLabel = if (connectionState == ConnectionState.CONNECTING) "Connecting" else "Offline"
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Button(
                            onClick = {
                                val launched = TermuxLauncher.launchBridge(context, token, prootDistro)
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        if (launched) {
                                            "Launched Termux bridge command"
                                        } else {
                                            "Could not launch Termux (enable allow-external-apps=true in ~/.termux/termux.properties)"
                                        }
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = AmoledBlack
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Launch Termux Bridge", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                bridge.connect()
                                bridge.refreshHealth()
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SurfaceBorder)
                        ) {
                            Text("Retry", color = TextPrimary)
                        }
                    }
                }
            }

            // 2. Register Phone MCP in agy
            item {
                val mcpReady = health?.phoneMcpUp == true
                SetupCheckCard(
                    icon = Icons.Default.Extension,
                    title = "Register Phone MCP in agy",
                    subtitle = mcpRegisterStatus
                        ?: "Registers http://127.0.0.1:$mcpPort/mcp with Bearer auth so agy can invoke all 35 phone tools.",
                    isReady = mcpReady,
                    readyLabel = "MCP Reachable",
                    pendingLabel = "Action Needed"
                ) {
                    Button(
                        onClick = {
                            if (registeringMcp) return@Button
                            registeringMcp = true
                            mcpRegisterStatus = "Registering phone MCP server in agy..."
                            scope.launch {
                                val result = bridge.registerPhoneMcp()
                                registeringMcp = false
                                result.onSuccess {
                                    mcpRegisterStatus = "Registered 'phone' MCP server in agy successfully."
                                    bridge.refreshHealth()
                                    snackbarHostState.showSnackbar("Phone MCP registered in agy!")
                                }.onFailure { err ->
                                    mcpRegisterStatus = "Failed: ${err.message ?: "bridge unreachable"}"
                                    snackbarHostState.showSnackbar("MCP registration failed: ${err.message}")
                                }
                            }
                        },
                        enabled = !registeringMcp,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VividViolet,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (registeringMcp) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.White
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Register Phone MCP in agy", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // 3. Accessibility Service
            item {
                SetupCheckCard(
                    icon = Icons.Default.AccessibilityNew,
                    title = "Accessibility Service",
                    subtitle = "Required for screen tree reading, screenshots, taps, swipes, typing, and global navigation actions.",
                    isReady = accessibilityReady,
                    readyLabel = "Enabled",
                    pendingLabel = "Disabled"
                ) {
                    OutlinedButton(
                        onClick = {
                            safeStartActivity(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Accessibility Settings", color = ElectricCyan)
                    }
                }
            }

            // 4. Notification Listener
            item {
                SetupCheckCard(
                    icon = Icons.Default.NotificationsActive,
                    title = "Notification Listener",
                    subtitle = "Allows Agy to read, dismiss, and inline-reply to incoming notifications.",
                    isReady = notificationReady,
                    readyLabel = "Enabled",
                    pendingLabel = "Disabled"
                ) {
                    OutlinedButton(
                        onClick = {
                            safeStartActivity(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Notification Access", color = ElectricCyan)
                    }
                }
            }

            // 5. Floating Overlay
            item {
                SetupCheckCard(
                    icon = Icons.Default.Layers,
                    title = "Floating Overlay Permission",
                    subtitle = "Enables the draggable Launcher Orb, Quick-Chat panel, live tap indicator, and emergency Stop pill.",
                    isReady = overlayGranted,
                    readyLabel = "Granted",
                    pendingLabel = "Required"
                ) {
                    OutlinedButton(
                        onClick = {
                            safeStartActivity(
                                context,
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                )
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Overlay Permission", color = ElectricCyan)
                    }
                }
            }

            // 6. Runtime Permissions
            item {
                val missingNames = remember(refreshTick) {
                    runtimePermissions.filter {
                        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
                    }.map { shortPermissionLabel(it) }
                }

                SetupCheckCard(
                    icon = Icons.Default.VerifiedUser,
                    title = "Runtime Permissions ($grantedPermissionsCount/${runtimePermissions.size})",
                    subtitle = if (allRuntimeGranted) {
                        "Mic, Camera, Location, Contacts, SMS, Calls, Calendar, and Notifications all granted."
                    } else {
                        "Missing: ${missingNames.joinToString(", ")}"
                    },
                    isReady = allRuntimeGranted,
                    readyLabel = "All Granted",
                    pendingLabel = "${missingNames.size} Missing"
                ) {
                    Button(
                        onClick = {
                            permissionLauncher.launch(runtimePermissions.toTypedArray())
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyanContainer,
                            contentColor = ElectricCyan
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Runtime Permissions", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // 7. Shizuku
            item {
                val shizukuSubtitle = when {
                    shizukuReady -> "Shizuku binder alive and permission granted. Shell & system settings tools ready."
                    shizukuAlive -> "Shizuku service detected — tap below to authorize Agy Phone."
                    else -> "Start Shizuku via Wireless Debugging first, then request permission here for shell & secure settings."
                }
                SetupCheckCard(
                    icon = Icons.Default.Security,
                    title = "Shizuku Privileged Bridge",
                    subtitle = shizukuSubtitle,
                    isReady = shizukuReady,
                    readyLabel = "Authorized",
                    pendingLabel = if (shizukuAlive) "Grant Needed" else "Not Running"
                ) {
                    OutlinedButton(
                        onClick = {
                            shizuku.requestPermission()
                            if (!shizukuAlive) {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Shizuku binder not running — open the Shizuku app and start it first.")
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Request Shizuku", color = ElectricCyan)
                    }
                }
            }

            // 8. MagicOS Battery Optimization Exemption
            item {
                SetupCheckCard(
                    icon = Icons.Default.BatteryChargingFull,
                    title = "MagicOS Battery Optimization",
                    subtitle = "Prevents HONOR MagicOS from killing Agy Phone or Termux in the background. Also enable Manual Launch (Auto-launch, Secondary launch, Run in background) in Battery -> App Launch.",
                    isReady = batteryExempt,
                    readyLabel = "Unrestricted",
                    pendingLabel = "Optimized"
                ) {
                    OutlinedButton(
                        onClick = { requestBatteryOptimizationExemption(context) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Disable Battery Optimization", color = ElectricCyan)
                    }
                }
            }

            // 9. Digital Assistant Trigger (Bonus)
            item {
                SetupCheckCard(
                    icon = Icons.Default.RecordVoiceOver,
                    title = "Default Digital Assistant (Optional)",
                    subtitle = "Set Agy Phone as your default assistant app so long-pressing power or corner-swiping launches the voice overlay instantly.",
                    isReady = overlayGranted,
                    readyLabel = "Ready",
                    pendingLabel = "Optional"
                ) {
                    OutlinedButton(
                        onClick = {
                            safeStartActivity(context, Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SurfaceBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Open Digital Assistant Settings", color = TextPrimary)
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SetupCheckCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    isReady: Boolean,
    readyLabel: String,
    pendingLabel: String,
    actionContent: @Composable () -> Unit
) {
    val accent = if (isReady) StatusGreen else StatusAmber
    val badgeBg = if (isReady) StatusGreenContainer else StatusAmberContainer

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, if (isReady) StatusGreen.copy(alpha = 0.35f) else SurfaceBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBg
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = if (isReady) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (isReady) readyLabel else pendingLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent
                        )
                    }
                }
            }

            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )

            actionContent()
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
    }
}

private fun shortPermissionLabel(permission: String): String = when (permission) {
    Manifest.permission.RECORD_AUDIO -> "Mic"
    Manifest.permission.CAMERA -> "Camera"
    Manifest.permission.ACCESS_FINE_LOCATION -> "Fine Location"
    Manifest.permission.ACCESS_COARSE_LOCATION -> "Coarse Location"
    Manifest.permission.READ_CONTACTS -> "Read Contacts"
    Manifest.permission.WRITE_CONTACTS -> "Write Contacts"
    Manifest.permission.READ_SMS -> "Read SMS"
    Manifest.permission.SEND_SMS -> "Send SMS"
    Manifest.permission.CALL_PHONE -> "Calls"
    Manifest.permission.READ_CALENDAR -> "Read Calendar"
    Manifest.permission.WRITE_CALENDAR -> "Write Calendar"
    Manifest.permission.POST_NOTIFICATIONS -> "Notifications"
    else -> permission.substringAfterLast('.')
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
