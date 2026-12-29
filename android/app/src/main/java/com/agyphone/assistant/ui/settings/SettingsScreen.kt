package com.agyphone.assistant.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.agyphone.assistant.BuildConfig
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.FALLBACK_MODEL_OPTIONS
import com.agyphone.assistant.data.ModelOption
import com.agyphone.assistant.data.OtaInstallResult
import com.agyphone.assistant.data.OtaUpdateState
import com.agyphone.assistant.data.effortRowTitle
import com.agyphone.assistant.data.groupModelsByFamily
import com.agyphone.assistant.data.pickPreferredVariant
import com.agyphone.assistant.data.resolveSelection
import com.agyphone.assistant.services.AgyForegroundService
import com.agyphone.assistant.ui.chat.PERMISSION_OPTIONS
import com.agyphone.assistant.ui.chat.permissionLabelFor
import com.agyphone.assistant.ui.panels.McpMarketplaceSheet
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.StatusGreen
import com.agyphone.assistant.ui.theme.StatusGreenContainer
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenSetup: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings = AppContainer.settings
    val bridge = AppContainer.bridgeClient
    val embeddedBridge = AppContainer.embeddedBridge
    val otaUpdater = AppContainer.otaUpdater
    val backupRestore = AppContainer.backupRestore

    val otaState by otaUpdater.state.collectAsState()
    val customizations by bridge.customizations.collectAsState()
    var showMarketplaceSheet by remember { mutableStateOf(false) }
    var backupBusy by remember { mutableStateOf(false) }
    var backupStatusText by remember { mutableStateOf<String?>(null) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            backupBusy = true
            backupStatusText = "Exporting safe backup…"
            backupRestore.exportBackup(uri).fold(
                onSuccess = { summary ->
                    val kb = (summary.totalBytes / 1024L).coerceAtLeast(1L)
                    backupStatusText = "Exported ${summary.formatShort()} ($kb KB)"
                    snackbarHostState.showSnackbar("Backup saved ($kb KB, secrets excluded)")
                },
                onFailure = { err ->
                    backupStatusText = "Export failed: ${err.message ?: "unknown error"}"
                    snackbarHostState.showSnackbar("Backup failed: ${err.message}")
                },
            )
            backupBusy = false
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            backupBusy = true
            backupStatusText = "Restoring backup…"
            backupRestore.importBackup(uri).fold(
                onSuccess = { summary ->
                    bridge.refreshCustomizations()
                    backupStatusText = "Restored ${summary.formatShort()} (OAuth & token preserved)"
                    snackbarHostState.showSnackbar("Backup restored safely")
                },
                onFailure = { err ->
                    backupStatusText = "Restore failed: ${err.message ?: "invalid archive"}"
                    snackbarHostState.showSnackbar("Restore failed: ${err.message}")
                },
            )
            backupBusy = false
        }
    }

    val whisperTurboInstalled by embeddedBridge.whisperTurboInstalled.collectAsState()
    val whisperDownloadProgress by embeddedBridge.whisperDownloadProgress.collectAsState()
    val whisperDownloadStatus by embeddedBridge.whisperDownloadStatus.collectAsState()
    val safetyGuardrailsEnabled by settings.safetyGuardrailsEnabled.collectAsState()
    val activeBackend by settings.activeBackend.collectAsState()
    val backends by bridge.backends.collectAsState()
    var installingBackendId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        embeddedBridge.refreshWhisperModelState()
        bridge.fetchCustomizations()
        bridge.fetchBackends()
    }

    val storedToken by settings.token.collectAsState()
    val bridgeHost by settings.bridgeHost.collectAsState()
    val bridgePort by settings.bridgePort.collectAsState()
    val mcpPort by settings.mcpPort.collectAsState()
    val storedProot by settings.prootDistroName.collectAsState()
    val storedEngineUrl by settings.engineDownloadUrl.collectAsState()
    val selectedModel by settings.selectedModel.collectAsState()
    val ttsEnabled by settings.ttsEnabled.collectAsState()
    val handsFreeDefault by settings.handsFreeDefault.collectAsState()
    val voiceEngine by settings.voiceEngine.collectAsState()
    val voiceLanguage by settings.voiceLanguage.collectAsState()
    val silenceTimeoutMs by settings.silenceTimeoutMs.collectAsState()
    val snowEnabled by settings.snowEnabled.collectAsState()
    val permissionMode by bridge.permissionMode.collectAsState()
    val usageSnapshot by bridge.usageSnapshot.collectAsState()
    val isLoadingUsage by bridge.isLoadingUsage.collectAsState()
    val models by bridge.models.collectAsState()

    var tokenDraft by remember(storedToken) { mutableStateOf(storedToken) }
    var showToken by remember { mutableStateOf(false) }
    var bridgeHostDraft by remember(bridgeHost) { mutableStateOf(bridgeHost) }
    var bridgePortDraft by remember(bridgePort) { mutableStateOf(bridgePort.toString()) }
    var mcpPortDraft by remember(mcpPort) { mutableStateOf(mcpPort.toString()) }
    var prootDraft by remember(storedProot) { mutableStateOf(storedProot) }
    var engineUrlDraft by remember(storedEngineUrl) { mutableStateOf(storedEngineUrl) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }
    var effortDropdownExpanded by remember { mutableStateOf(false) }
    var permissionDropdownExpanded by remember { mutableStateOf(false) }

    val voiceEngines = remember {
        listOf(
            "whisper" to "Whisper Large-v3-Turbo",
            "google" to "Google Speech Live"
        )
    }

    val languages = remember {
        listOf(
            "auto" to "Auto (Multilingual)",
            "en" to "English",
            "uz" to "Uzbek",
            "ru" to "Russian",
            "tr" to "Turkish",
            "zh" to "Chinese",
            "ja" to "Japanese",
            "ko" to "Korean",
            "es" to "Spanish",
            "fr" to "French",
            "de" to "German"
        )
    }

    val modelFamilies = remember(models) {
        groupModelsByFamily(models.ifEmpty { FALLBACK_MODEL_OPTIONS })
    }
    val activeSelection = remember(modelFamilies, selectedModel) {
        resolveSelection(modelFamilies, selectedModel)
    }
    val currentFamily = activeSelection?.first
    val currentVariant = activeSelection?.second

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ElectricCyan,
        unfocusedBorderColor = SurfaceBorder,
        focusedContainerColor = AmoledBlack,
        unfocusedContainerColor = AmoledBlack,
        cursorColor = ElectricCyan
    )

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
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Setup & Marketplace shortcut rows
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenSetup)
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Setup & Permissions",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Bridge, MCP, Accessibility & Shizuku",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextMuted
                            )
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = SurfaceBorder,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showMarketplaceSheet = true }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Extension,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "MCP & Plugin Marketplace",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "${customizations.mcpServers.size.coerceAtLeast(1)} active · 1-tap Web Search, GitHub, Context7 & more",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = TextMuted
                            )
                        }
                    }
                }
            }

            // Default Model (2-tier: Model + Effort downlist)
            item {
                SettingsGroupHeader("Default model")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        // Row 1: Model family selector
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        bridge.refreshModels()
                                        modelDropdownExpanded = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Column {
                                    Text(
                                        text = "Model",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                    Text(
                                        text = currentFamily?.baseName ?: selectedModel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Choose default model",
                                    tint = TextSecondary
                                )
                            }

                            DropdownMenu(
                                expanded = modelDropdownExpanded,
                                onDismissRequest = { modelDropdownExpanded = false },
                                modifier = Modifier.background(SurfaceElevated)
                            ) {
                                modelFamilies.forEach { family ->
                                    val selected = family.baseName == currentFamily?.baseName
                                    val efforts = family.variants
                                        .mapNotNull { it.effort.takeIf(String::isNotBlank) }
                                        .joinToString(" · ")
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = family.baseName,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (selected) ElectricCyan else TextPrimary
                                                    )
                                                    if (efforts.isNotBlank()) {
                                                        Text(
                                                            text = efforts,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = TextMuted
                                                        )
                                                    }
                                                }
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = "Selected",
                                                        tint = ElectricCyan,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            val next = pickPreferredVariant(
                                                family = family,
                                                preferredEffort = currentVariant?.effort.orEmpty(),
                                            )
                                            settings.setSelectedModel(next.id)
                                            bridge.setModel(next.id)
                                            modelDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        // Row 2: Effort / Mode downlist
                        if (currentFamily != null && currentFamily.variants.size > 1 && currentVariant != null) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = SurfaceBorder,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { effortDropdownExpanded = true }
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                ) {
                                    Column {
                                        Text(
                                            text = effortRowTitle(currentFamily),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                        Text(
                                            text = currentVariant.effort.ifBlank { "Default" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = ElectricCyan,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Choose effort",
                                        tint = ElectricCyan
                                    )
                                }

                                DropdownMenu(
                                    expanded = effortDropdownExpanded,
                                    onDismissRequest = { effortDropdownExpanded = false },
                                    modifier = Modifier.background(SurfaceElevated)
                                ) {
                                    currentFamily.variants.forEach { variant ->
                                        val selected = variant.id == selectedModel
                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = variant.effort.ifBlank { "Default" },
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (selected) ElectricCyan else TextPrimary,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (selected) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = "Selected",
                                                            tint = ElectricCyan,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            },
                                            onClick = {
                                                settings.setSelectedModel(variant.id)
                                                bridge.setModel(variant.id)
                                                effortDropdownExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Multi-Agent Backend Switcher
            item {
                SettingsGroupHeader("AI agent backend")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Run Antigravity or switch CLI backend on-device",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            IconButton(
                                onClick = { scope.launch { bridge.fetchBackends() } },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh backends",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        backends.forEach { b ->
                            val isSelected = activeBackend.equals(b.id, ignoreCase = true)
                            val isInstalling = installingBackendId == b.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) ElectricCyanContainer else SurfaceElevated,
                                border = BorderStroke(
                                    width = if (isSelected) 0.9.dp else 0.5.dp,
                                    color = if (isSelected) ElectricCyan.copy(alpha = 0.6f) else SurfaceBorder
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = b.installed && !isSelected) {
                                        scope.launch {
                                            bridge.selectBackend(b.id).fold(
                                                onSuccess = {
                                                    snackbarHostState.showSnackbar("Switched backend to ${b.name}")
                                                },
                                                onFailure = { err ->
                                                    snackbarHostState.showSnackbar(err.message ?: "Switch failed")
                                                },
                                            )
                                        }
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = b.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = if (isSelected) ElectricCyan else TextPrimary
                                            )
                                            if (b.version.isNotBlank()) {
                                                Text(
                                                    text = b.version.take(18),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = TextMuted
                                                )
                                            }
                                        }
                                        Text(
                                            text = b.description,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    when {
                                        isInstalling -> {
                                            Text(
                                                text = "Installing…",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = ElectricCyan
                                            )
                                        }

                                        isSelected -> {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Active",
                                                tint = ElectricCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        b.installed -> {
                                            Text(
                                                text = "Use",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = ElectricCyan,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        b.npmPackage.isNotBlank() -> {
                                            OutlinedButton(
                                                onClick = {
                                                    scope.launch {
                                                        installingBackendId = b.id
                                                        snackbarHostState.showSnackbar("Installing ${b.name} via npm…")
                                                        bridge.installBackend(b.id).fold(
                                                            onSuccess = {
                                                                snackbarHostState.showSnackbar("${b.name} installed! Tap Use to switch.")
                                                            },
                                                            onFailure = { err ->
                                                                snackbarHostState.showSnackbar("Install failed: ${err.message}")
                                                            },
                                                        )
                                                        installingBackendId = null
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(0.7.dp, ElectricCyan.copy(alpha = 0.55f))
                                            ) {
                                                Text("Install", style = MaterialTheme.typography.labelSmall, color = ElectricCyan)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Appearance & permissions
            item {
                SettingsGroupHeader("Appearance & permissions")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Snow animation",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Drifting snow & frost drift above composer",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = snowEnabled,
                                onCheckedChange = { settings.setSnowEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF0A0A0C),
                                    checkedTrackColor = ElectricCyan
                                )
                            )
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = SurfaceBorder,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Action safety guardrails",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Ask before sending SMS/replies, calling, buying, or deleting",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = safetyGuardrailsEnabled,
                                onCheckedChange = { settings.setSafetyGuardrailsEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF0A0A0C),
                                    checkedTrackColor = StatusGreen
                                )
                            )
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = SurfaceBorder,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        bridge.refreshPermissions()
                                        permissionDropdownExpanded = true
                                    }
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Shield,
                                        contentDescription = null,
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = "Tool permissions",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                        Text(
                                            text = permissionLabelFor(permissionMode, short = false),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Choose permission mode",
                                    tint = TextSecondary
                                )
                            }

                            DropdownMenu(
                                expanded = permissionDropdownExpanded,
                                onDismissRequest = { permissionDropdownExpanded = false },
                                modifier = Modifier.background(SurfaceElevated)
                            ) {
                                PERMISSION_OPTIONS.forEach { opt ->
                                    val selected = opt.id == permissionMode.lowercase()
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = opt.title,
                                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = if (selected) ElectricCyan else TextPrimary
                                                    )
                                                    Text(
                                                        text = opt.description,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = TextMuted
                                                    )
                                                }
                                                if (selected) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = "Selected",
                                                        tint = ElectricCyan,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        },
                                        onClick = {
                                            permissionDropdownExpanded = false
                                            bridge.setPermissionMode(opt.id)
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Permissions: ${opt.title}")
                                            }
                                        }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = SurfaceBorder,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )

                        val gemini5h = usageSnapshot?.quotas?.firstOrNull {
                            it.group.contains("Gemini", ignoreCase = true) &&
                                it.metric.contains("Five Hour", ignoreCase = true)
                        }
                        val geminiWeekly = usageSnapshot?.quotas?.firstOrNull {
                            it.group.contains("Gemini", ignoreCase = true) &&
                                it.metric.contains("Weekly", ignoreCase = true)
                        }
                        val quotaSummary = when {
                            isLoadingUsage -> "Refreshing live quotas…"
                            gemini5h != null || geminiWeekly != null -> buildString {
                                if (gemini5h != null) append("Gemini 5h: ${gemini5h.percentRemaining}%")
                                if (gemini5h != null && geminiWeekly != null) append(" · ")
                                if (geminiWeekly != null) append("Weekly: ${geminiWeekly.percentRemaining}%")
                            }
                            else -> "Tap to load live account quotas"
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    bridge.refreshUsage(forceRefresh = true)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Refreshing usage & quotas…")
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Usage & quotas",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = quotaSummary,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = if (gemini5h != null || geminiWeekly != null) FontFamily.Monospace else FontFamily.SansSerif
                                    ),
                                    color = TextSecondary
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh usage",
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Voice & Audio
            item {
                SettingsGroupHeader("Voice & audio")
                Surface(
                    shape = RoundedCornerShape(18.dp),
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Speak replies (TTS)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Read answers aloud in voice mode",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = ttsEnabled,
                                onCheckedChange = { settings.setTtsEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF0A0A0C),
                                    checkedTrackColor = ElectricCyan
                                )
                            )
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Hands-free on trigger",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = "Auto-loop mic from assistant gesture",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Switch(
                                checked = handsFreeDefault,
                                onCheckedChange = { settings.setHandsFreeDefault(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF0A0A0C),
                                    checkedTrackColor = ElectricCyan
                                )
                            )
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Voice engine",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = if (voiceEngine != "google") {
                                    "Local Whisper Large-v3-Turbo (best for mixing languages)"
                                } else {
                                    "Android Google Speech (ultra-fast single-language live STT)"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(voiceEngines) { (id, label) ->
                                val selected = voiceEngine.equals(id, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) ElectricCyanContainer else SurfaceElevated,
                                    border = if (selected) BorderStroke(0.6.dp, ElectricCyan.copy(alpha = 0.5f)) else null,
                                    modifier = Modifier.clickable { settings.setVoiceEngine(id) }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) ElectricCyan else TextSecondary,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        if (voiceEngine != "google") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = SurfaceElevated,
                                border = BorderStroke(0.6.dp, SurfaceBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (whisperTurboInstalled) {
                                                    "Large-v3-Turbo Q4_0 ready"
                                                } else {
                                                    "Base Q4_0 active (fast live preview)"
                                                },
                                                style = MaterialTheme.typography.labelLarge,
                                                color = if (whisperTurboInstalled) ElectricCyan else TextPrimary
                                            )
                                            Text(
                                                text = whisperDownloadStatus ?: if (whisperTurboInstalled) {
                                                    "Dual-model KleidiAI: 440ms live + multilingual accuracy"
                                                } else {
                                                    "Download Large-v3-Turbo (452 MB) for Uzbek/Russian/English"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary
                                            )
                                        }
                                        if (whisperTurboInstalled) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Installed",
                                                tint = ElectricCyan,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else if (whisperDownloadProgress == null) {
                                            OutlinedButton(
                                                onClick = { embeddedBridge.downloadWhisperTurboModel() },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(0.8.dp, ElectricCyan.copy(alpha = 0.6f))
                                            ) {
                                                Text(
                                                    text = "Download",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = ElectricCyan
                                                )
                                            }
                                        }
                                    }
                                    val prog = whisperDownloadProgress
                                    if (prog != null) {
                                        LinearProgressIndicator(
                                            progress = { prog.coerceIn(0f, 1f) },
                                            color = ElectricCyan,
                                            trackColor = AmoledBlack,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)

                        Text(
                            text = "Language",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(languages) { (code, label) ->
                                val selected = voiceLanguage.equals(code, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (selected) ElectricCyanContainer else SurfaceElevated,
                                    border = if (selected) BorderStroke(0.6.dp, ElectricCyan.copy(alpha = 0.5f)) else null,
                                    modifier = Modifier.clickable { settings.setVoiceLanguage(code) }
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) ElectricCyan else TextSecondary,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Silence timeout",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "$silenceTimeoutMs ms",
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                                color = ElectricCyan
                            )
                        }
                        Slider(
                            value = silenceTimeoutMs.toFloat().coerceIn(600f, 2500f),
                            onValueChange = { value ->
                                val snapped = ((value / 100f).roundToLong() * 100L).coerceIn(600L, 2500L)
                                settings.setSilenceTimeoutMs(snapped)
                            },
                            valueRange = 600f..2500f,
                            colors = SliderDefaults.colors(
                                thumbColor = ElectricCyan,
                                activeTrackColor = ElectricCyan,
                                inactiveTrackColor = SurfaceElevated
                            )
                        )
                    }
                }
            }

            // Connection & Security
            item {
                SettingsGroupHeader("Connection & security")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Text(
                            text = "Shared Bearer token",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        OutlinedTextField(
                            value = tokenDraft,
                            onValueChange = { tokenDraft = it },
                            singleLine = true,
                            visualTransformation = if (showToken) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimary
                            ),
                            trailingIcon = {
                                Row {
                                    IconButton(onClick = { showToken = !showToken }) {
                                        Icon(
                                            imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                            contentDescription = "Toggle token visibility",
                                            tint = TextSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            copyToClipboard(context, "Agy Mobile Token", tokenDraft)
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Token copied")
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ContentCopy,
                                            contentDescription = "Copy token",
                                            tint = ElectricCyan
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    val cleaned = tokenDraft.trim()
                                    if (cleaned.isNotEmpty()) {
                                        settings.setToken(cleaned)
                                        bridge.disconnect()
                                        bridge.connect()
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Token saved & reconnecting")
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyanContainer,
                                    contentColor = ElectricCyan
                                ),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save token", fontWeight = FontWeight.Medium)
                            }
                            OutlinedButton(
                                onClick = {
                                    val generated = settings.regenerateToken()
                                    tokenDraft = generated
                                    bridge.disconnect()
                                    bridge.connect()
                                    scope.launch {
                                        snackbarHostState.showSnackbar("New token generated")
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.8.dp, SurfaceBorder)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Rotate", color = TextSecondary)
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)

                        OutlinedTextField(
                            value = bridgeHostDraft,
                            onValueChange = { bridgeHostDraft = it },
                            singleLine = true,
                            label = { Text("Bridge host", color = TextMuted) },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = bridgePortDraft,
                                onValueChange = { v -> bridgePortDraft = v.filter { it.isDigit() }.take(5) },
                                singleLine = true,
                                label = { Text("Bridge port", color = TextMuted) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = mcpPortDraft,
                                onValueChange = { v -> mcpPortDraft = v.filter { it.isDigit() }.take(5) },
                                singleLine = true,
                                label = { Text("MCP port", color = TextMuted) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val newBridgePort = bridgePortDraft.toIntOrNull()
                                val newMcpPort = mcpPortDraft.toIntOrNull()
                                if (newBridgePort == null || newBridgePort !in 1..65535 ||
                                    newMcpPort == null || newMcpPort !in 1..65535
                                ) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Ports must be 1–65535")
                                    }
                                    return@OutlinedButton
                                }
                                val mcpChanged = newMcpPort != mcpPort
                                settings.setBridgeHost(bridgeHostDraft)
                                settings.setBridgePort(newBridgePort)
                                settings.setMcpPort(newMcpPort)
                                bridge.disconnect()
                                bridge.connect()
                                if (mcpChanged) {
                                    AgyForegroundService.stop(context)
                                    AgyForegroundService.start(context)
                                }
                                scope.launch {
                                    snackbarHostState.showSnackbar("Saved $bridgeHostDraft:$newBridgePort / MCP :$newMcpPort")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(0.8.dp, SurfaceBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save endpoints & reconnect", color = ElectricCyan)
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = prootDraft,
                                onValueChange = { prootDraft = it },
                                singleLine = true,
                                label = { Text("proot-distro", color = TextMuted) },
                                textStyle = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = FontFamily.Monospace,
                                    color = TextPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val name = prootDraft.trim().ifEmpty { "debian" }
                                    prootDraft = name
                                    settings.setProotDistroName(name)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Saved proot-distro: $name")
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SurfaceElevated,
                                    contentColor = TextPrimary
                                )
                            ) {
                                Text("Save")
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)

                        OutlinedTextField(
                            value = engineUrlDraft,
                            onValueChange = { engineUrlDraft = it },
                            singleLine = true,
                            label = { Text("Engine release URL", color = TextMuted) },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = {
                                    settings.setEngineDownloadUrl(engineUrlDraft)
                                    engineUrlDraft = settings.engineDownloadUrl.value
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Saved engine download URL")
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.8.dp, SurfaceBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Save URL", color = ElectricCyan)
                            }
                            OutlinedButton(
                                onClick = {
                                    settings.setEngineDownloadUrl(com.agyphone.assistant.data.SettingsRepository.DEFAULT_ENGINE_URL)
                                    engineUrlDraft = com.agyphone.assistant.data.SettingsRepository.DEFAULT_ENGINE_URL
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Reset to official GitHub Release")
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(0.8.dp, SurfaceBorder)
                            ) {
                                Text("Reset", color = TextSecondary)
                            }
                        }
                    }
                }
            }

            // App Updates (OTA) & Backup / Restore
            item {
                SettingsGroupHeader("Updates & backup")
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SurfaceDark,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        // GitHub Releases OTA Updater
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Agy Mobile v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary
                                    )
                                    val statusSubtitle = when (val st = otaState) {
                                        OtaUpdateState.Idle -> "1-tap GitHub Releases OTA updater"
                                        OtaUpdateState.Checking -> "Checking GitHub Releases…"
                                        is OtaUpdateState.UpToDate -> "Up to date (latest v${st.latestVersion})"
                                        is OtaUpdateState.UpdateAvailable -> {
                                            val mb = if (st.release.apkSizeBytes > 0L) {
                                                String.format(" · %.1f MB", st.release.apkSizeBytes / (1024.0 * 1024.0))
                                            } else ""
                                            "Update ${st.release.tagName} available$mb"
                                        }
                                        is OtaUpdateState.Downloading -> {
                                            val mb = st.downloadedBytes / (1024.0 * 1024.0)
                                            if (st.totalBytes > 0L) {
                                                val totMb = st.totalBytes / (1024.0 * 1024.0)
                                                String.format("Downloading %.1f / %.1f MB (%d%%)", mb, totMb, st.percent)
                                            } else {
                                                String.format("Downloading %.1f MB…", mb)
                                            }
                                        }
                                        is OtaUpdateState.Verifying -> "Verifying SHA-256 checksum…"
                                        is OtaUpdateState.ReadyToInstall -> {
                                            if (st.sha256Verified) {
                                                "${st.release.tagName} ready · SHA-256 verified"
                                            } else {
                                                "${st.release.tagName} downloaded and ready to install"
                                            }
                                        }
                                        is OtaUpdateState.Error -> st.message
                                    }
                                    Text(
                                        text = statusSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (otaState) {
                                            is OtaUpdateState.Error -> EmergencyRed
                                            is OtaUpdateState.ReadyToInstall,
                                            is OtaUpdateState.UpdateAvailable -> StatusGreen
                                            else -> TextSecondary
                                        }
                                    )
                                }
                            }

                            when (val st = otaState) {
                                OtaUpdateState.Checking, is OtaUpdateState.Verifying -> {
                                    Text(
                                        text = "Working…",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextMuted
                                    )
                                }

                                is OtaUpdateState.Downloading -> {
                                    OutlinedButton(
                                        onClick = { otaUpdater.cancelActiveTask() },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(0.8.dp, SurfaceBorder)
                                    ) {
                                        Text("Cancel", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                                    }
                                }

                                is OtaUpdateState.UpdateAvailable -> {
                                    Button(
                                        onClick = { otaUpdater.downloadUpdate(st.release) },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = ElectricCyanContainer,
                                            contentColor = ElectricCyan
                                        )
                                    ) {
                                        Icon(Icons.Rounded.CloudDownload, null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(5.dp))
                                        Text("Download", style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                is OtaUpdateState.ReadyToInstall -> {
                                    Button(
                                        onClick = {
                                            when (otaUpdater.launchInstall(context, st.apkFile)) {
                                                OtaInstallResult.LAUNCHED_INSTALLER -> Unit
                                                OtaInstallResult.NEED_UNKNOWN_SOURCES_PERMISSION -> {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar("Allow 'Install unknown apps', then tap Install again")
                                                    }
                                                }
                                                OtaInstallResult.MISSING_APK -> {
                                                    otaUpdater.downloadUpdate(st.release)
                                                }
                                                OtaInstallResult.FAILED -> {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar("Could not open Android package installer")
                                                    }
                                                }
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = StatusGreenContainer,
                                            contentColor = StatusGreen
                                        )
                                    ) {
                                        Text("Install", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                    }
                                }

                                else -> {
                                    OutlinedButton(
                                        onClick = { otaUpdater.checkForUpdates() },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        border = BorderStroke(0.8.dp, ElectricCyan.copy(alpha = 0.55f))
                                    ) {
                                        Text("Check", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                                    }
                                }
                            }
                        }

                        val dlState = otaState as? OtaUpdateState.Downloading
                        if (dlState != null) {
                            LinearProgressIndicator(
                                progress = { (dlState.percent / 100f).coerceIn(0f, 1f) },
                                color = ElectricCyan,
                                trackColor = AmoledBlack,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                            )
                        }

                        val notes = when (val st = otaState) {
                            is OtaUpdateState.UpdateAvailable -> st.release.releaseNotes
                            is OtaUpdateState.ReadyToInstall -> st.release.releaseNotes
                            else -> ""
                        }
                        if (notes.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SurfaceElevated,
                                border = BorderStroke(0.5.dp, SurfaceBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = notes.take(320),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)

                        // Safe Backup & Restore
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column {
                                Text(
                                    text = "Backup & restore",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = TextPrimary
                                )
                                Text(
                                    text = backupStatusText ?: "Export or restore settings, rules, skills, agents & SSH hosts (.zip). OAuth logins & Bearer tokens are never exported.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                OutlinedButton(
                                    enabled = !backupBusy,
                                    onClick = {
                                        exportBackupLauncher.launch(backupRestore.suggestedBackupFileName())
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.8.dp, ElectricCyan.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Backup, null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export .zip", color = ElectricCyan)
                                }
                                OutlinedButton(
                                    enabled = !backupBusy,
                                    onClick = {
                                        importBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(0.8.dp, SurfaceBorder),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Rounded.Restore, null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Restore", color = TextPrimary)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        if (showMarketplaceSheet) {
            McpMarketplaceSheet(
                onDismiss = { showMarketplaceSheet = false },
                onToast = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
            )
        }
    }
}

@Composable
private fun SettingsGroupHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = TextMuted,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
    )
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
}
