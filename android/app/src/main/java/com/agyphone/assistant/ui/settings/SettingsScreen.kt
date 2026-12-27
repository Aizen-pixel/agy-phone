package com.agyphone.assistant.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ModelOption
import com.agyphone.assistant.services.AgyForegroundService
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import com.agyphone.assistant.ui.theme.VividViolet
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

    val storedToken by settings.token.collectAsState()
    val bridgeHost by settings.bridgeHost.collectAsState()
    val bridgePort by settings.bridgePort.collectAsState()
    val mcpPort by settings.mcpPort.collectAsState()
    val storedProot by settings.prootDistroName.collectAsState()
    val selectedModel by settings.selectedModel.collectAsState()
    val ttsEnabled by settings.ttsEnabled.collectAsState()
    val handsFreeDefault by settings.handsFreeDefault.collectAsState()
    val voiceLanguage by settings.voiceLanguage.collectAsState()
    val silenceTimeoutMs by settings.silenceTimeoutMs.collectAsState()
    val models by bridge.models.collectAsState()

    var tokenDraft by remember(storedToken) { mutableStateOf(storedToken) }
    var showToken by remember { mutableStateOf(false) }
    var bridgeHostDraft by remember(bridgeHost) { mutableStateOf(bridgeHost) }
    var bridgePortDraft by remember(bridgePort) { mutableStateOf(bridgePort.toString()) }
    var mcpPortDraft by remember(mcpPort) { mutableStateOf(mcpPort.toString()) }
    var prootDraft by remember(storedProot) { mutableStateOf(storedProot) }
    var modelDropdownExpanded by remember { mutableStateOf(false) }

    val languages = remember {
        listOf(
            "auto" to "Auto",
            "en" to "English",
            "zh" to "Chinese",
            "ja" to "Japanese",
            "ko" to "Korean",
            "es" to "Spanish",
            "fr" to "French",
            "de" to "German"
        )
    }

    val modelList = remember(models) {
        models.ifEmpty {
            listOf(
                ModelOption("gemini-4-neon-high", "Gemini Neon (High)"),
                ModelOption("gemini-4-helium", "Gemini Helium"),
                ModelOption("gemini-4-carbon", "Gemini Carbon"),
                ModelOption("orchestrator", "Orchestrator"),
                ModelOption("claude-sonnet-4-5", "Claude Sonnet")
            )
        }
    }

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
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Link to Setup Checklist
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ElectricCyanContainer.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenSetup)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Build,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Open Setup Checklist",
                                style = MaterialTheme.typography.titleSmall,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Permissions, Termux Bridge, Shizuku & Phone MCP registration",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = null,
                            tint = ElectricCyan
                        )
                    }
                }
            }

            // Section: Bridge Auth & Termux
            item {
                SettingsSectionCard(title = "Bridge & Security") {
                    Text(
                        text = "Shared Auth Token (Bearer)",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Passed automatically to Termux when launching the bridge, and used to protect local HTTP/WS/MCP endpoints.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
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
                            color = ElectricCyan
                        ),
                        trailingIcon = {
                            Row {
                                IconButton(onClick = { showToken = !showToken }) {
                                    Icon(
                                        imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle token visibility",
                                        tint = TextSecondary
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        copyToClipboard(context, "Agy Phone Token", tokenDraft)
                                        scope.launch {
                                            snackbarHostState.showSnackbar("Auth token copied to clipboard")
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = "Copy token",
                                        tint = ElectricCyan
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = SurfaceBorder,
                            focusedContainerColor = AmoledBlack,
                            unfocusedContainerColor = AmoledBlack
                        ),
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
                                        snackbarHostState.showSnackbar("Token saved & reconnecting bridge")
                                    }
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = AmoledBlack
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Save Token", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                val generated = settings.regenerateToken()
                                tokenDraft = generated
                                bridge.disconnect()
                                bridge.connect()
                                scope.launch {
                                    snackbarHostState.showSnackbar("Generated new token — relaunch Termux Bridge to sync")
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SurfaceBorder)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = TextPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Regenerate", color = TextPrimary)
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    // Editable Bridge Host, Bridge Port & MCP Port
                    Text(
                        text = "Local Endpoints (Host, Bridge Port, MCP Port)",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    OutlinedTextField(
                        value = bridgeHostDraft,
                        onValueChange = { bridgeHostDraft = it },
                        singleLine = true,
                        label = { Text("Bridge Host", color = TextMuted) },
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                            color = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = SurfaceBorder,
                            focusedContainerColor = AmoledBlack,
                            unfocusedContainerColor = AmoledBlack
                        ),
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
                            label = { Text("Bridge Port", color = TextMuted) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = SurfaceBorder,
                                focusedContainerColor = AmoledBlack,
                                unfocusedContainerColor = AmoledBlack
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = mcpPortDraft,
                            onValueChange = { v -> mcpPortDraft = v.filter { it.isDigit() }.take(5) },
                            singleLine = true,
                            label = { Text("MCP Port", color = TextMuted) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = SurfaceBorder,
                                focusedContainerColor = AmoledBlack,
                                unfocusedContainerColor = AmoledBlack
                            ),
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
                                    snackbarHostState.showSnackbar("Ports must be between 1 and 65535")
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
                                snackbarHostState.showSnackbar("Saved endpoints ($bridgeHostDraft:$newBridgePort / MCP :$newMcpPort)")
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Ports & Reconnect", color = ElectricCyan)
                    }

                    Spacer(Modifier.height(6.dp))

                    // proot-distro name
                    Text(
                        text = "Termux proot-distro Name",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = prootDraft,
                            onValueChange = { prootDraft = it },
                            singleLine = true,
                            placeholder = { Text("debian", color = TextMuted) },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                color = TextPrimary
                            ),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = ElectricCyan,
                                unfocusedBorderColor = SurfaceBorder,
                                focusedContainerColor = AmoledBlack,
                                unfocusedContainerColor = AmoledBlack
                            ),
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
                                contentColor = ElectricCyan
                            )
                        ) {
                            Text("Save")
                        }
                    }
                }
            }

            // Section: Model
            item {
                SettingsSectionCard(title = "Default Model") {
                    val activeLabel = modelList.firstOrNull { it.id == selectedModel }?.label ?: selectedModel
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AmoledBlack,
                            border = BorderStroke(1.dp, SurfaceBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    bridge.refreshModels()
                                    modelDropdownExpanded = true
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                            ) {
                                Column {
                                    Text(
                                        text = activeLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = selectedModel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Choose default model",
                                    tint = ElectricCyan
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = modelDropdownExpanded,
                            onDismissRequest = { modelDropdownExpanded = false },
                            modifier = Modifier.background(SurfaceElevated)
                        ) {
                            modelList.forEach { opt ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(
                                                text = opt.label,
                                                color = if (opt.id == selectedModel) ElectricCyan else TextPrimary
                                            )
                                            Text(
                                                text = opt.id,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                    },
                                    onClick = {
                                        settings.setSelectedModel(opt.id)
                                        bridge.setModel(opt.id)
                                        modelDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Section: Voice & TTS
            item {
                SettingsSectionCard(title = "Voice & TTS") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Speak Replies (TTS)",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Automatically read Agy's responses aloud during voice turns & hands-free mode.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = ttsEnabled,
                            onCheckedChange = { settings.setTtsEnabled(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = AmoledBlack,
                                checkedTrackColor = ElectricCyan
                            )
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Hands-Free on Assistant Trigger",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Start continuous voice loop automatically when summoned via power button / assistant gesture.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = handsFreeDefault,
                            onCheckedChange = { settings.setHandsFreeDefault(it) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = VividViolet
                            )
                        )
                    }

                    Spacer(Modifier.height(6.dp))

                    Text(
                        text = "Voice Language (Whisper & TTS)",
                        style = MaterialTheme.typography.labelLarge,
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
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) ElectricCyan else SurfaceBorder
                                ),
                                modifier = Modifier.clickable { settings.setVoiceLanguage(code) }
                            ) {
                                Text(
                                    text = "$label ($code)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) ElectricCyan else TextSecondary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "VAD Silence Timeout",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        Text(
                            text = "${silenceTimeoutMs} ms",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                            color = VividViolet
                        )
                    }
                    Text(
                        text = "How long to wait after you stop speaking before sending audio to whisper.cpp.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Slider(
                        value = silenceTimeoutMs.toFloat().coerceIn(600f, 2500f),
                        onValueChange = { value ->
                            val snapped = ((value / 100f).roundToLong() * 100L).coerceIn(600L, 2500L)
                            settings.setSilenceTimeoutMs(snapped)
                        },
                        valueRange = 600f..2500f,
                        steps = 18,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricCyan,
                            activeTrackColor = ElectricCyan,
                            inactiveTrackColor = SurfaceElevated
                        )
                    )
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceDark,
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(14.dp)
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = ElectricCyan,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

private fun copyToClipboard(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
}
