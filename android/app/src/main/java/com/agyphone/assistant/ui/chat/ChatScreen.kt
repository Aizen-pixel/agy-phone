package com.agyphone.assistant.ui.chat

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ChatMessage
import com.agyphone.assistant.data.ConnectionState
import com.agyphone.assistant.data.ConversationSummary
import com.agyphone.assistant.data.ModelOption
import com.agyphone.assistant.data.ToolActivity
import com.agyphone.assistant.data.VoiceLoopState
import com.agyphone.assistant.overlay.FloatingOverlayService
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.EmergencyRedContainer
import com.agyphone.assistant.ui.theme.StatusAmber
import com.agyphone.assistant.ui.theme.StatusGreen
import com.agyphone.assistant.ui.theme.StatusGreenContainer
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.SurfaceHighest
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import com.agyphone.assistant.ui.theme.VividViolet
import com.agyphone.assistant.ui.theme.VividVioletContainer
import com.agyphone.assistant.voice.VoiceLoopManager
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onOpenSetup: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val bridge = AppContainer.bridgeClient
    val settings = AppContainer.settings

    val connectionState by bridge.connectionState.collectAsState()
    val models by bridge.models.collectAsState()
    val selectedModelId by settings.selectedModel.collectAsState()
    val conversations by bridge.conversations.collectAsState()
    val currentConversationId by bridge.currentConversationId.collectAsState()
    val messages by bridge.messages.collectAsState()
    val isBusy by bridge.isBusy.collectAsState()
    val activeToolName by bridge.activeToolName.collectAsState()
    val overlayRunning by FloatingOverlayService.isRunning.collectAsState()

    val voiceState by VoiceLoopManager.state.collectAsState()
    val handsFreeEnabled by VoiceLoopManager.handsFreeEnabled.collectAsState()
    val amplitude by VoiceLoopManager.amplitude.collectAsState()
    val voiceError by VoiceLoopManager.lastError.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var modelMenuExpanded by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            VoiceLoopManager.onMicButtonTap()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission is needed for voice input")
            }
        }
    }

    LaunchedEffect(Unit) {
        bridge.errors.collect { err ->
            snackbarHostState.showSnackbar(err)
        }
    }

    LaunchedEffect(voiceError) {
        val err = voiceError
        if (err != null) {
            snackbarHostState.showSnackbar(err)
            VoiceLoopManager.clearError()
        }
    }

    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length, messages.lastOrNull()?.tools?.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val currentModelLabel = remember(models, selectedModelId) {
        models.firstOrNull { it.id == selectedModelId }?.label
            ?: selectedModelId.ifBlank { "Select Model" }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ConversationDrawerContent(
                conversations = conversations,
                currentConversationId = currentConversationId,
                connectionState = connectionState,
                onNewChat = {
                    bridge.createConversation()
                    scope.launch { drawerState.close() }
                },
                onSelectConversation = { id ->
                    bridge.selectConversation(id)
                    scope.launch { drawerState.close() }
                },
                onDeleteConversation = { id ->
                    bridge.deleteConversation(id)
                },
                onRefresh = {
                    bridge.refreshConversations()
                    bridge.refreshModels()
                }
            )
        }
    ) {
        Scaffold(
            containerColor = AmoledBlack,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = AmoledBlack,
                        titleContentColor = TextPrimary
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Conversations",
                                tint = TextPrimary
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Live connection dot (tap to reconnect)
                            val dotColor = when (connectionState) {
                                ConnectionState.CONNECTED -> StatusGreen
                                ConnectionState.CONNECTING -> StatusAmber
                                ConnectionState.DISCONNECTED -> EmergencyRed
                            }
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                                    .clickable {
                                        bridge.connect()
                                        bridge.refreshHealth()
                                    }
                            )

                            // Model Picker dropdown trigger
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = SurfaceElevated,
                                    border = BorderStroke(1.dp, SurfaceBorder),
                                    modifier = Modifier.clickable {
                                        if (models.isEmpty()) bridge.refreshModels()
                                        modelMenuExpanded = true
                                    }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = currentModelLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 155.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = "Choose model",
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }

                                ModelPickerDropdown(
                                    expanded = modelMenuExpanded,
                                    models = models,
                                    selectedModelId = selectedModelId,
                                    onDismiss = { modelMenuExpanded = false },
                                    onSelect = { model ->
                                        settings.setSelectedModel(model.id)
                                        bridge.setModel(model.id)
                                        modelMenuExpanded = false
                                    }
                                )
                            }
                        }
                    },
                    actions = {
                        // Floating overlay toggle button
                        IconButton(
                            onClick = {
                                if (!Settings.canDrawOverlays(context)) {
                                    val intent = Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}")
                                    )
                                    context.startActivity(intent)
                                } else if (overlayRunning) {
                                    FloatingOverlayService.stop(context)
                                } else {
                                    FloatingOverlayService.start(context, expand = false, startVoice = false)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = "Toggle Floating Overlay",
                                tint = if (overlayRunning) ElectricCyan else TextSecondary
                            )
                        }
                    }
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
            ) {
                // Disconnected banner
                AnimatedVisibility(visible = connectionState == ConnectionState.DISCONNECTED) {
                    Surface(
                        color = EmergencyRedContainer.copy(alpha = 0.65f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenSetup)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = "Termux bridge disconnected — tap for Setup",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmergencyRed
                            )
                            Text(
                                text = "Retry",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan,
                                modifier = Modifier
                                    .clickable { bridge.connect() }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Active tool live status strip
                AnimatedVisibility(visible = activeToolName != null) {
                    Surface(
                        color = ElectricCyanContainer.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = ElectricCyan
                            )
                            Text(
                                text = "Running tool: ${activeToolName ?: ""}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Message list
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty()) {
                        EmptyChatHero(
                            onPromptClick = { prompt ->
                                bridge.sendMessage(prompt, voiceMode = false)
                            }
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                ChatMessageItem(
                                    message = msg,
                                    onSpeak = { VoiceLoopManager.speakText(msg.text) }
                                )
                            }
                        }
                    }
                }

                // Live voice waveform & status banner
                AnimatedVisibility(visible = voiceState != VoiceLoopState.IDLE || handsFreeEnabled) {
                    VoiceStatusBar(
                        voiceState = voiceState,
                        handsFreeEnabled = handsFreeEnabled,
                        amplitude = amplitude,
                        onInterrupt = { VoiceLoopManager.interruptAndListen() },
                        onStop = { VoiceLoopManager.stopAll() }
                    )
                }

                // Bottom composer & voice/steer/stop bar
                ChatComposerBar(
                    text = inputText,
                    onTextChange = { inputText = it },
                    isBusy = isBusy,
                    voiceState = voiceState,
                    handsFreeEnabled = handsFreeEnabled,
                    onSend = {
                        val trimmed = inputText.trim()
                        if (trimmed.isNotEmpty()) {
                            bridge.sendMessage(trimmed, voiceMode = false)
                            inputText = ""
                        }
                    },
                    onSteer = {
                        val trimmed = inputText.trim()
                        if (trimmed.isNotEmpty()) {
                            bridge.steer(trimmed, voiceMode = false)
                            inputText = ""
                        }
                    },
                    onStop = {
                        AppBus.stopRequested.tryEmit(Unit)
                        bridge.stopCurrentTurn()
                        VoiceLoopManager.stopAll()
                    },
                    onMicClick = {
                        if (VoiceLoopManager.hasAudioPermission()) {
                            VoiceLoopManager.onMicButtonTap()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onHandsFreeClick = {
                        if (VoiceLoopManager.hasAudioPermission()) {
                            VoiceLoopManager.toggleHandsFree()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun ModelPickerDropdown(
    expanded: Boolean,
    models: List<ModelOption>,
    selectedModelId: String,
    onDismiss: () -> Unit,
    onSelect: (ModelOption) -> Unit
) {
    val fallbackModels = remember {
        listOf(
            ModelOption("gemini-4-neon-high", "Gemini Neon (High)"),
            ModelOption("gemini-4-helium", "Gemini Helium"),
            ModelOption("gemini-4-carbon", "Gemini Carbon"),
            ModelOption("orchestrator", "Orchestrator"),
            ModelOption("claude-sonnet-4-5", "Claude Sonnet")
        )
    }
    val displayModels = models.ifEmpty { fallbackModels }

    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .background(SurfaceElevated)
            .widthIn(min = 220.dp)
    ) {
        displayModels.forEach { option ->
            val selected = option.id == selectedModelId
            DropdownMenuItem(
                text = {
                    Column {
                        Text(
                            text = option.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) ElectricCyan else TextPrimary
                        )
                        Text(
                            text = option.id,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                },
                onClick = { onSelect(option) }
            )
        }
    }
}

@Composable
private fun ConversationDrawerContent(
    conversations: List<ConversationSummary>,
    currentConversationId: String?,
    connectionState: ConnectionState,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onRefresh: () -> Unit
) {
    val timeFormatter = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    ModalDrawerSheet(
        drawerContainerColor = SurfaceDark,
        drawerContentColor = TextPrimary,
        modifier = Modifier.width(300.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(ElectricCyan, VividViolet))
                        )
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = AmoledBlack,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Agy Phone",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = connectionState.name.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = when (connectionState) {
                            ConnectionState.CONNECTED -> StatusGreen
                            ConnectionState.CONNECTING -> StatusAmber
                            ConnectionState.DISCONNECTED -> EmergencyRed
                        }
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh",
                        tint = TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = onNewChat,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = AmoledBlack
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "New Chat",
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = SurfaceBorder)
            Spacer(Modifier.height(10.dp))

            Text(
                text = "SESSIONS (${conversations.size})",
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(conversations, key = { it.id }) { convo ->
                    val selected = convo.id == currentConversationId
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) ElectricCyanContainer else SurfaceElevated,
                        border = if (selected) {
                            BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                        } else {
                            BorderStroke(1.dp, Color.Transparent)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectConversation(convo.id) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChatBubbleOutline,
                                contentDescription = null,
                                tint = if (selected) ElectricCyan else TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = convo.title.ifBlank { "Untitled chat" },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) ElectricCyan else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${convo.messageCount} msgs · ${timeFormatter.format(Date(convo.updatedAt))}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    maxLines = 1
                                )
                            }
                            IconButton(
                                onClick = { onDeleteConversation(convo.id) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Delete conversation",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyChatHero(
    onPromptClick: (String) -> Unit
) {
    val suggestions = listOf(
        "Check my battery & notifications",
        "What's currently on my screen?",
        "Set a 10 minute timer",
        "Turn on flashlight"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(ElectricCyan.copy(alpha = 0.25f), VividViolet.copy(alpha = 0.25f))
                    )
                )
                .border(
                    width = 1.5.dp,
                    brush = Brush.linearGradient(listOf(ElectricCyan, VividViolet)),
                    shape = CircleShape
                )
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(30.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "Agy Phone",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "On-device AI agent with full screen automation, voice loop, and 35 native phone tools.",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )

        Spacer(Modifier.height(22.dp))

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 4.dp)
        ) {
            items(suggestions) { suggestion ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, SurfaceBorder),
                    modifier = Modifier.clickable { onPromptClick(suggestion) }
                ) {
                    Text(
                        text = suggestion,
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatMessageItem(
    message: ChatMessage,
    onSpeak: () -> Unit
) {
    val isUser = message.role == "user"

    Column(
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp
            ),
            color = if (isUser) VividVioletContainer else SurfaceDark,
            border = BorderStroke(
                width = 1.dp,
                color = when {
                    isUser -> VividViolet.copy(alpha = 0.45f)
                    message.isStreaming -> ElectricCyan.copy(alpha = 0.55f)
                    else -> SurfaceBorder
                }
            ),
            modifier = Modifier.widthIn(max = 340.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                // Expandable Tool Activity Cards
                if (message.tools.isNotEmpty()) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        message.tools.forEach { tool ->
                            ToolActivityCard(tool)
                        }
                    }
                    if (message.text.isNotBlank() || message.isStreaming) {
                        Spacer(Modifier.height(8.dp))
                    }
                }

                if (message.text.isNotBlank()) {
                    Text(
                        text = message.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                } else if (message.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                        Text(
                            text = "Thinking...",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }

                // Assistant footer actions (streaming pulse or TTS play button)
                if (!isUser && !message.isStreaming && message.text.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.VolumeUp,
                            contentDescription = "Read aloud",
                            tint = TextMuted,
                            modifier = Modifier
                                .size(17.dp)
                                .clickable(onClick = onSpeak)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolActivityCard(tool: ToolActivity) {
    var expanded by remember(tool.stepIndex, tool.name) { mutableStateOf(false) }

    val stateUpper = tool.state.uppercase(Locale.ROOT)
    val (badgeColor, badgeBg) = when (stateUpper) {
        "ACTIVE", "RUNNING" -> ElectricCyan to ElectricCyanContainer
        "DONE", "SUCCESS" -> StatusGreen to StatusGreenContainer
        else -> EmergencyRed to EmergencyRedContainer
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                when (stateUpper) {
                    "ACTIVE", "RUNNING" -> CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = ElectricCyan
                    )

                    "DONE", "SUCCESS" -> Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = StatusGreen,
                        modifier = Modifier.size(15.dp)
                    )

                    else -> Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = EmergencyRed,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Icon(
                    imageVector = Icons.Default.Build,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(13.dp)
                )

                Text(
                    text = tool.name,
                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = badgeBg
                ) {
                    Text(
                        text = stateUpper,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }

                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 8.dp)
                ) {
                    if (tool.params.isNotBlank()) {
                        Text(
                            text = "PARAMS",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AmoledBlack,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = tool.params.take(1500),
                                style = MaterialTheme.typography.labelSmall,
                                color = ElectricCyan,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    if (tool.output.isNotBlank()) {
                        Text(
                            text = "OUTPUT",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AmoledBlack,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = tool.output.take(2000),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceStatusBar(
    voiceState: VoiceLoopState,
    handsFreeEnabled: Boolean,
    amplitude: Float,
    onInterrupt: () -> Unit,
    onStop: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "voiceWave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "voicePhase"
    )

    Surface(
        color = SurfaceDark,
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.GraphicEq,
                contentDescription = null,
                tint = ElectricCyan,
                modifier = Modifier.size(18.dp)
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (voiceState) {
                        VoiceLoopState.LISTENING -> if (handsFreeEnabled) "Listening · Hands-Free" else "Listening..."
                        VoiceLoopState.TRANSCRIBING -> "Transcribing with whisper.cpp..."
                        VoiceLoopState.THINKING -> "Agy is thinking..."
                        VoiceLoopState.SPEAKING -> "Speaking reply..."
                        VoiceLoopState.IDLE -> "Hands-Free loop armed"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = ElectricCyan
                )
            }

            // Live amplitude equalizer bars
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val weights = listOf(0.45f, 0.85f, 1.0f, 0.75f, 0.5f, 0.9f, 0.6f)
                weights.forEachIndexed { idx, w ->
                    val dynamic = if (voiceState == VoiceLoopState.LISTENING) {
                        (amplitude * w).coerceIn(0.08f, 1f)
                    } else if (voiceState == VoiceLoopState.SPEAKING || voiceState == VoiceLoopState.TRANSCRIBING) {
                        (0.2f + 0.6f * ((phase + idx * 0.17f) % 1f))
                    } else {
                        0.15f
                    }
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((5f + 16f * dynamic).dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (handsFreeEnabled) VividViolet else ElectricCyan)
                    )
                }
            }

            if (voiceState == VoiceLoopState.SPEAKING || voiceState == VoiceLoopState.THINKING) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = ElectricCyanContainer,
                    modifier = Modifier.clickable(onClick = onInterrupt)
                ) {
                    Text(
                        text = "Interrupt",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            IconButton(
                onClick = onStop,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Stop voice loop",
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ChatComposerBar(
    text: String,
    onTextChange: (String) -> Unit,
    isBusy: Boolean,
    voiceState: VoiceLoopState,
    handsFreeEnabled: Boolean,
    onSend: () -> Unit,
    onSteer: () -> Unit,
    onStop: () -> Unit,
    onMicClick: () -> Unit,
    onHandsFreeClick: () -> Unit
) {
    Surface(
        color = SurfaceDark,
        border = BorderStroke(1.dp, SurfaceBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            // Push-to-talk / interrupt mic button
            val isListening = voiceState == VoiceLoopState.LISTENING
            IconButton(
                onClick = onMicClick,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (isListening) ElectricCyan else SurfaceElevated)
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = "Voice input",
                    tint = if (isListening) AmoledBlack else ElectricCyan,
                    modifier = Modifier.size(21.dp)
                )
            }

            // Hands-free continuous loop toggle
            IconButton(
                onClick = onHandsFreeClick,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (handsFreeEnabled) VividViolet else SurfaceElevated)
            ) {
                Icon(
                    imageVector = Icons.Default.HeadsetMic,
                    contentDescription = "Toggle continuous hands-free voice",
                    tint = if (handsFreeEnabled) Color.White else VividViolet,
                    modifier = Modifier.size(20.dp)
                )
            }

            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = {
                    Text(
                        text = if (isBusy) "Steer active turn..." else "Message Agy...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                },
                maxLines = 4,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (isBusy) onSteer() else onSend()
                    }
                ),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = if (isBusy) VividViolet else ElectricCyan,
                    unfocusedBorderColor = SurfaceBorder,
                    focusedContainerColor = AmoledBlack,
                    unfocusedContainerColor = AmoledBlack,
                    cursorColor = ElectricCyan
                ),
                modifier = Modifier.weight(1f)
            )

            // Mid-turn Steer + Red STOP controls, or standard Send
            if (isBusy) {
                if (text.isNotBlank()) {
                    Button(
                        onClick = onSteer,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VividViolet,
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier.height(42.dp)
                    ) {
                        Text("Steer", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                IconButton(
                    onClick = onStop,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(EmergencyRed)
                ) {
                    Icon(
                        imageVector = Icons.Default.Stop,
                        contentDescription = "Emergency Stop",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            } else {
                IconButton(
                    onClick = onSend,
                    enabled = text.isNotBlank(),
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (text.isNotBlank()) ElectricCyan else SurfaceHighest)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Send",
                        tint = if (text.isNotBlank()) AmoledBlack else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
