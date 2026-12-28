package com.agyphone.assistant.ui.chat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.agyphone.assistant.R
import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ChatAttachment
import com.agyphone.assistant.data.ChatMessage
import com.agyphone.assistant.data.ConnectionState
import com.agyphone.assistant.data.ConversationSummary
import com.agyphone.assistant.data.ConversationUsage
import com.agyphone.assistant.data.EmbeddedRuntimeState
import com.agyphone.assistant.data.EngineInstallState
import com.agyphone.assistant.data.FALLBACK_MODEL_OPTIONS
import com.agyphone.assistant.data.MentionSuggestion
import com.agyphone.assistant.data.ModelFamily
import com.agyphone.assistant.data.ModelVariant
import com.agyphone.assistant.data.QuotaBucket
import com.agyphone.assistant.data.TermuxLauncher
import com.agyphone.assistant.data.ToolActivity
import com.agyphone.assistant.data.UsageSnapshot
import com.agyphone.assistant.data.VoiceLoopState
import com.agyphone.assistant.data.groupModelsByFamily
import com.agyphone.assistant.data.pickPreferredVariant
import com.agyphone.assistant.data.resolveSelection
import com.agyphone.assistant.overlay.FloatingOverlayService
import com.agyphone.assistant.ui.panels.AutomationsSheet
import com.agyphone.assistant.ui.panels.BuiltInBrowserSheet
import com.agyphone.assistant.ui.panels.CustomizationsSheet
import com.agyphone.assistant.ui.panels.DiffArtifactsSheet
import com.agyphone.assistant.ui.panels.HelpChangelogSheet
import com.agyphone.assistant.ui.panels.ProjectsFilesSheet
import com.agyphone.assistant.ui.panels.RemoteSshSheet
import com.agyphone.assistant.ui.panels.SwarmBoardSheet
import com.agyphone.assistant.ui.panels.TerminalSheet
import com.agyphone.assistant.ui.panels.ThemePickerSheet
import com.agyphone.assistant.ui.setup.AntigravitySignInCard
import com.agyphone.assistant.ui.setup.EngineInstallCard
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.BrandBlue
import com.agyphone.assistant.ui.theme.BrandGreen
import com.agyphone.assistant.ui.theme.BrandRed
import com.agyphone.assistant.ui.theme.ComposerSurface
import com.agyphone.assistant.ui.theme.ContextRingAmber
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.EmergencyRedContainer
import com.agyphone.assistant.ui.theme.NavBarSurface
import com.agyphone.assistant.ui.theme.SnowDriftBottom
import com.agyphone.assistant.ui.theme.SnowDriftTop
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
import com.agyphone.assistant.ui.theme.UserBubbleBorder
import com.agyphone.assistant.ui.theme.UserBubbleSurface
import com.agyphone.assistant.ui.theme.VividViolet
import com.agyphone.assistant.ui.theme.VividVioletContainer
import com.agyphone.assistant.voice.VoiceLoopManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.time.Duration
import java.time.Instant
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal data class PermissionOption(
    val id: String,
    val shortLabel: String,
    val title: String,
    val description: String,
)

internal val PERMISSION_OPTIONS = listOf(
    PermissionOption("turbo", "Turbo", "Turbo", "Auto-approve all tool actions"),
    PermissionOption("auto", "Auto", "Auto", "Run safe actions automatically"),
    PermissionOption("accept-edits", "Edits", "Accept Edits", "Auto-accept edits, confirm others"),
    PermissionOption("plan", "Plan", "Plan Only", "Read and plan without mutating"),
)

internal fun permissionLabelFor(mode: String, short: Boolean = true): String {
    val match = PERMISSION_OPTIONS.firstOrNull { it.id == mode.lowercase(Locale.ROOT) }
        ?: PERMISSION_OPTIONS.first()
    return if (short) match.shortLabel else match.title
}

private data class SnowflakeSpec(
    val xFrac: Float,
    val yOffset: Float,
    val speed: Float,
    val radiusDp: Float,
    val alpha: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val phase: Float,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onOpenSetup: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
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
    val snowEnabled by settings.snowEnabled.collectAsState()
    val showThinking by settings.showThinking.collectAsState()
    val conversations by bridge.conversations.collectAsState()
    val currentConversationId by bridge.currentConversationId.collectAsState()
    val messages by bridge.messages.collectAsState()
    val isBusy by bridge.isBusy.collectAsState()
    val turnStartedAtMs by bridge.turnStartedAtMs.collectAsState()
    val permissionMode by bridge.permissionMode.collectAsState()
    val conversationUsage by bridge.conversationUsage.collectAsState()
    val usageSnapshot by bridge.usageSnapshot.collectAsState()
    val isLoadingUsage by bridge.isLoadingUsage.collectAsState()
    val authStatus by bridge.authStatus.collectAsState()
    val customizations by bridge.customizations.collectAsState()
    val btwResult by bridge.btwResult.collectAsState()
    val isBtwLoading by bridge.isBtwLoading.collectAsState()
    val pendingUserQuestion by AppBus.pendingUserQuestion.collectAsState()
    val inlineArtifacts by AppBus.inlineArtifacts.collectAsState()
    val browserSheetRequested by AppContainer.inAppBrowser.sheetRequested.collectAsState()
    val embeddedState by AppContainer.embeddedBridge.state.collectAsState()
    val installState by AppContainer.engineInstaller.state.collectAsState()
    val overlayRunning by FloatingOverlayService.isRunning.collectAsState()

    val voiceState by VoiceLoopManager.state.collectAsState()
    val handsFreeEnabled by VoiceLoopManager.handsFreeEnabled.collectAsState()
    val amplitude by VoiceLoopManager.amplitude.collectAsState()
    val voiceError by VoiceLoopManager.lastError.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var quotedText by remember { mutableStateOf<String?>(null) }
    var mentionSuggestions by remember { mutableStateOf<List<MentionSuggestion>>(emptyList()) }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    var effortMenuExpanded by remember { mutableStateOf(false) }
    var permissionMenuExpanded by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showUsageSheet by remember { mutableStateOf(false) }
    var showProjectsSheet by remember { mutableStateOf(false) }
    var showDiffSheet by remember { mutableStateOf(false) }
    var diffInitialTab by remember { mutableIntStateOf(0) }
    var showCustomizationsSheet by remember { mutableStateOf(false) }
    var custInitialTab by remember { mutableIntStateOf(0) }
    var showSwarmSheet by remember { mutableStateOf(false) }
    var showAutomationsSheet by remember { mutableStateOf(false) }
    var showTerminalSheet by remember { mutableStateOf(false) }
    var terminalInitialCmd by remember { mutableStateOf("") }
    var showBrowserSheet by remember { mutableStateOf(false) }
    var browserInitialUrl by remember { mutableStateOf<String?>(null) }
    var showRemoteSshSheet by remember { mutableStateOf(false) }
    var showThemeSheet by remember { mutableStateOf(false) }
    var showHelpSheet by remember { mutableStateOf(false) }
    var helpInitialTab by remember { mutableIntStateOf(0) }
    var renameDialogConv by remember { mutableStateOf<ConversationSummary?>(null) }
    var renameText by remember { mutableStateOf("") }
    var lightboxImage by remember { mutableStateOf<InlineImageSpec?>(null) }
    var isUploading by remember { mutableStateOf(false) }
    var startingLogin by remember { mutableStateOf(false) }
    var completingLogin by remember { mutableStateOf(false) }
    val pendingAttachments = remember { mutableStateListOf<ChatAttachment>() }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(browserSheetRequested) {
        if (browserSheetRequested) {
            AppContainer.inAppBrowser.consumeOpenSheetRequest()
            showBrowserSheet = true
        }
    }

    LaunchedEffect(Unit) {
        AppBus.openPanelEvents.collect { panel ->
            when (panel) {
                "projects" -> showProjectsSheet = true
                "diff" -> { diffInitialTab = 0; showDiffSheet = true }
                "artifact" -> { diffInitialTab = 1; showDiffSheet = true }
                "plugins" -> { custInitialTab = 0; showCustomizationsSheet = true }
                "mcp" -> { custInitialTab = 3; showCustomizationsSheet = true }
                "swarm" -> showSwarmSheet = true
                "automations" -> showAutomationsSheet = true
                "browser" -> { browserInitialUrl = null; showBrowserSheet = true }
                "terminal" -> { terminalInitialCmd = ""; showTerminalSheet = true }
                "remote" -> showRemoteSshSheet = true
                "theme" -> showThemeSheet = true
                "help" -> { helpInitialTab = 0; showHelpSheet = true }
                "usage" -> { bridge.refreshUsage(forceRefresh = true); showUsageSheet = true }
                "attach" -> showAttachSheet = true
            }
        }
    }

    val activeSlashQuery = remember(inputText) { SlashCommandCatalog.extractActiveSlashQuery(inputText) }
    val slashSuggestions = remember(activeSlashQuery, customizations.skills) {
        if (activeSlashQuery != null) SlashCommandCatalog.filterCommands(activeSlashQuery, customizations.skills)
        else emptyList()
    }
    val activeMentionQuery = remember(inputText) { SlashCommandCatalog.extractActiveMentionQuery(inputText) }
    LaunchedEffect(activeMentionQuery) {
        if (activeMentionQuery != null) {
            mentionSuggestions = bridge.fetchMentions(activeMentionQuery)
        } else {
            mentionSuggestions = emptyList()
        }
    }

    fun handleUploadedUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        scope.launch {
            isUploading = true
            var added = 0
            for (uri in uris) {
                val res = bridge.uploadAttachment(context, uri)
                res.onSuccess { att ->
                    pendingAttachments.add(att)
                    added++
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "Failed to attach file")
                }
            }
            isUploading = false
            if (added > 0 && connectionState != ConnectionState.CONNECTED) {
                snackbarHostState.showSnackbar("Attached $added item(s)")
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 5)
    ) { uris ->
        handleUploadedUris(uris)
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        handleUploadedUris(uris)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            handleUploadedUris(listOf(uri))
        }
    }

    fun launchCameraCapture() {
        try {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val photoFile = File(dir, "photo_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                photoFile,
            )
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } catch (e: Exception) {
            pendingCameraUri = null
            scope.launch {
                snackbarHostState.showSnackbar("Camera unavailable: ${e.message}")
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Camera permission is needed to take a photo")
            }
        }
    }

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
    var listViewportHeightPx by remember { mutableIntStateOf(0) }
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val isImeVisible = imeBottomPx > 0
    val totalListItems = messages.size +
        inlineArtifacts.size +
        (if (pendingUserQuestion != null) 1 else 0) +
        1 // __bottom_anchor__

    fun snapToBottomNow() {
        if (messages.isEmpty() && inlineArtifacts.isEmpty() && pendingUserQuestion == null) return
        scope.launch {
            runCatching {
                listState.scrollToItem((totalListItems - 1).coerceAtLeast(0))
            }
        }
    }

    LaunchedEffect(
        messages.size,
        messages.lastOrNull()?.text?.length,
        messages.lastOrNull()?.tools?.size,
        inlineArtifacts.size,
        pendingUserQuestion?.id,
    ) {
        if (messages.isNotEmpty() || inlineArtifacts.isNotEmpty() || pendingUserQuestion != null) {
            val target = (totalListItems - 1).coerceAtLeast(0)
            if (isImeVisible) {
                listState.scrollToItem(target)
            } else {
                listState.animateScrollToItem(target)
            }
        }
    }

    // Strict bottom-pinning whenever keyboard animates/opens, viewport shrinks, or user types
    LaunchedEffect(imeBottomPx, listViewportHeightPx, inputText) {
        if ((imeBottomPx > 0 || listViewportHeightPx > 0) && (messages.isNotEmpty() || inlineArtifacts.isNotEmpty() || pendingUserQuestion != null)) {
            if (imeBottomPx > 0) {
                listState.scrollToItem((totalListItems - 1).coerceAtLeast(0))
            }
        }
    }

    val modelFamilies = remember(models) {
        groupModelsByFamily(models.ifEmpty { FALLBACK_MODEL_OPTIONS })
    }
    val activeSelection = remember(modelFamilies, selectedModelId) {
        resolveSelection(modelFamilies, selectedModelId)
    }
    val currentFamily = activeSelection?.first
    val currentVariant = activeSelection?.second
    val activeConversation = remember(conversations, currentConversationId) {
        conversations.firstOrNull { it.id == currentConversationId }
    }
    val chatTitle = activeConversation?.title?.takeIf {
        it.isNotBlank() && !it.equals("New chat", ignoreCase = true)
    } ?: "Main chat"

    fun showToast(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    fun dispatchPromptOrCommand(rawInput: String, steerMode: Boolean = false) {
        val trimmed = rawInput.trim()
        val atts = pendingAttachments.toList()
        if (trimmed.isEmpty() && atts.isEmpty()) return

        // Handle local UI slash commands cleanly (single leading slash token when not chained with an agentic command)
        val firstSpace = trimmed.indexOf(' ')
        val cmdToken = (if (firstSpace < 0) trimmed else trimmed.substring(0, firstSpace)).lowercase(Locale.ROOT)
        val cmdArgs = if (firstSpace < 0) "" else trimmed.substring(firstSpace + 1).trim()
        val isChainedAgentCmd = cmdArgs.startsWith("/") && !trimmed.lowercase(Locale.ROOT).startsWith("/swarm board")

        if (trimmed.startsWith("/") && !isChainedAgentCmd) {
            when (cmdToken) {
                "/new", "/clear" -> {
                    bridge.createConversation()
                    AppBus.clearInlineArtifacts()
                    inputText = ""
                    return
                }
                "/compact" -> {
                    inputText = ""
                    scope.launch {
                        bridge.compactCurrentConversation()
                            .onSuccess { showToast(it) }
                            .onFailure { showToast(it.message ?: "Compact failed") }
                    }
                    return
                }
                "/fork", "/branch" -> {
                    val cid = currentConversationId ?: return
                    inputText = ""
                    scope.launch {
                        bridge.forkConversation(cid, cmdArgs.ifBlank { null })
                            .onSuccess { showToast("Forked into '${it.title}'") }
                            .onFailure { showToast(it.message ?: "Fork failed") }
                    }
                    return
                }
                "/rewind", "/undo" -> {
                    val cid = currentConversationId ?: return
                    val count = cmdArgs.toIntOrNull()?.coerceIn(1, 20) ?: 2
                    inputText = ""
                    scope.launch {
                        bridge.rewindConversation(cid, count)
                            .onSuccess { showToast("Rewound last $count message(s)") }
                            .onFailure { showToast(it.message ?: "Rewind failed") }
                    }
                    return
                }
                "/resume", "/switch", "/conversation" -> {
                    inputText = ""
                    scope.launch { drawerState.open() }
                    return
                }
                "/rename" -> {
                    val cid = currentConversationId ?: return
                    inputText = ""
                    if (cmdArgs.isNotBlank()) {
                        scope.launch {
                            bridge.renameConversation(cid, cmdArgs).onSuccess { showToast("Renamed chat") }
                        }
                    } else {
                        activeConversation?.let {
                            renameDialogConv = it
                            renameText = it.title
                        }
                    }
                    return
                }
                "/copy" -> {
                    inputText = ""
                    val target = if (cmdArgs.equals("btw", ignoreCase = true)) {
                        btwResult?.answer
                    } else {
                        messages.lastOrNull { it.role == "assistant" }?.text
                    }
                    if (!target.isNullOrBlank()) {
                        copyMessageText(context, target)
                        showToast("Copied to clipboard")
                    } else {
                        showToast("Nothing to copy yet")
                    }
                    return
                }
                "/btw" -> {
                    inputText = ""
                    if (cmdArgs.isBlank()) {
                        showToast("Usage: /btw <quick side question>")
                    } else {
                        scope.launch {
                            bridge.askBtw(cmdArgs).onFailure { showToast(it.message ?: "/btw failed") }
                        }
                    }
                    return
                }
                "/diff" -> {
                    inputText = ""
                    diffInitialTab = 0
                    showDiffSheet = true
                    return
                }
                "/artifact" -> {
                    inputText = ""
                    diffInitialTab = 1
                    showDiffSheet = true
                    return
                }
                "/projects" -> {
                    inputText = ""
                    showProjectsSheet = true
                    return
                }
                "/add-dir" -> {
                    inputText = ""
                    if (cmdArgs.isNotBlank()) {
                        scope.launch {
                            bridge.updateConversationWorkspace(addDir = cmdArgs)
                                .onSuccess { showToast("Attached directory: $cmdArgs") }
                                .onFailure { showToast(it.message ?: "Failed to add directory") }
                        }
                    } else {
                        showProjectsSheet = true
                    }
                    return
                }
                "/plugin", "/plugins" -> {
                    inputText = ""
                    custInitialTab = 0
                    showCustomizationsSheet = true
                    return
                }
                "/mcp" -> {
                    inputText = ""
                    custInitialTab = 3
                    showCustomizationsSheet = true
                    return
                }
                "/agents" -> {
                    inputText = ""
                    custInitialTab = 3
                    showCustomizationsSheet = true
                    return
                }
                "/automation" -> {
                    inputText = ""
                    showAutomationsSheet = true
                    return
                }
                "/terminal" -> {
                    inputText = ""
                    terminalInitialCmd = cmdArgs
                    showTerminalSheet = true
                    return
                }
                "/browser" -> {
                    if (cmdArgs.isBlank() ||
                        cmdArgs.startsWith("http://", ignoreCase = true) ||
                        cmdArgs.startsWith("https://", ignoreCase = true) ||
                        cmdArgs.startsWith("localhost", ignoreCase = true) ||
                        (!cmdArgs.contains(' ') && cmdArgs.contains('.'))
                    ) {
                        inputText = ""
                        browserInitialUrl = cmdArgs.ifBlank { null }
                        showBrowserSheet = true
                        return
                    }
                    // Otherwise let the agent drive browser_* MCP tools for the user's natural-language browser task!
                }
                "/swarm" -> {
                    if (cmdArgs.equals("board", ignoreCase = true) || cmdArgs.isBlank()) {
                        inputText = ""
                        showSwarmSheet = true
                        return
                    }
                }
                "/remote-control" -> {
                    inputText = ""
                    if (cmdArgs.lowercase(Locale.ROOT) in listOf("start", "stop", "status")) {
                        scope.launch {
                            bridge.runRemoteControl(cmdArgs.lowercase(Locale.ROOT)).onSuccess { showToast(it.take(120)) }
                        }
                    } else {
                        showRemoteSshSheet = true
                    }
                    return
                }
                "/theme" -> {
                    inputText = ""
                    if (cmdArgs.isNotBlank()) {
                        settings.setThemePreset(cmdArgs)
                        showToast("Theme set to $cmdArgs")
                    } else {
                        showThemeSheet = true
                    }
                    return
                }
                "/help" -> {
                    inputText = ""
                    helpInitialTab = 0
                    showHelpSheet = true
                    return
                }
                "/changelog" -> {
                    inputText = ""
                    helpInitialTab = 1
                    showHelpSheet = true
                    return
                }
                "/update" -> {
                    inputText = ""
                    scope.launch {
                        showToast("Checking agy CLI updates…")
                        bridge.runCliUpdate()
                            .onSuccess { showToast(it.take(140)) }
                            .onFailure { showToast(it.message ?: "Update failed") }
                    }
                    return
                }
                "/model" -> {
                    inputText = ""
                    if (cmdArgs.isNotBlank()) {
                        val match = models.firstOrNull {
                            it.id.contains(cmdArgs, ignoreCase = true) || it.label.contains(cmdArgs, ignoreCase = true)
                        }
                        if (match != null) {
                            settings.setSelectedModel(match.id)
                            bridge.setModel(match.id)
                            showToast("Switched model to ${match.label}")
                        } else {
                            modelMenuExpanded = true
                        }
                    } else {
                        modelMenuExpanded = true
                    }
                    return
                }
                "/effort" -> {
                    inputText = ""
                    val fam = currentFamily
                    if (cmdArgs.isNotBlank() && fam != null) {
                        val match = fam.variants.firstOrNull { it.effort.equals(cmdArgs, ignoreCase = true) }
                        if (match != null) {
                            settings.setSelectedModel(match.id)
                            bridge.setModel(match.id)
                            showToast("Effort set to ${match.effort}")
                        } else {
                            effortMenuExpanded = true
                        }
                    } else {
                        effortMenuExpanded = true
                    }
                    return
                }
                "/permissions" -> {
                    inputText = ""
                    if (cmdArgs.lowercase(Locale.ROOT) in listOf("turbo", "auto", "accept-edits", "plan")) {
                        bridge.setPermissionMode(cmdArgs.lowercase(Locale.ROOT))
                        showToast("Permissions: ${permissionLabelFor(cmdArgs, short = false)}")
                    } else {
                        permissionMenuExpanded = true
                    }
                    return
                }
                "/thinking" -> {
                    inputText = ""
                    val next = when (cmdArgs.lowercase(Locale.ROOT)) {
                        "on", "true" -> true
                        "off", "false" -> false
                        else -> !showThinking
                    }
                    settings.setShowThinking(next)
                    showToast("Thinking display: ${if (next) "ON" else "OFF"}")
                    return
                }
                "/context", "/usage", "/quota", "/credits" -> {
                    inputText = ""
                    bridge.refreshUsage(forceRefresh = true)
                    showUsageSheet = true
                    return
                }
                "/voice", "/record" -> {
                    inputText = ""
                    if (!VoiceLoopManager.hasAudioPermission()) {
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else if (cmdArgs.equals("live", ignoreCase = true)) {
                        VoiceLoopManager.toggleHandsFree()
                    } else {
                        VoiceLoopManager.onMicButtonTap()
                    }
                    return
                }
                "/config", "/settings" -> {
                    inputText = ""
                    onOpenSettings()
                    return
                }
                "/logout" -> {
                    inputText = ""
                    scope.launch {
                        bridge.logoutAntigravity()
                            .onSuccess { showToast("Signed out of Antigravity") }
                            .onFailure { showToast(it.message ?: "Logout failed") }
                    }
                    return
                }
            }
        }

        val finalPrompt = buildString {
            quotedText?.takeIf { it.isNotBlank() }?.let { q ->
                append("> ")
                append(q.replace("\n", "\n> "))
                append("\n\n")
            }
            append(trimmed)
        }.trim()

        if (steerMode) {
            bridge.steer(finalPrompt, voiceMode = false, attachments = atts)
        } else {
            bridge.sendMessage(finalPrompt, voiceMode = false, attachments = atts)
        }
        inputText = ""
        quotedText = null
        pendingAttachments.clear()
    }

    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ConversationDrawerContent(
                conversations = conversations,
                currentConversationId = currentConversationId,
                activeCwd = activeConversation?.cwd ?: "/root",
                connectionState = connectionState,
                onNewChat = {
                    bridge.createConversation()
                    AppBus.clearInlineArtifacts()
                    scope.launch { drawerState.close() }
                },
                onSelectConversation = { id ->
                    bridge.selectConversation(id)
                    scope.launch { drawerState.close() }
                },
                onPinConversation = { conv ->
                    scope.launch { bridge.pinConversation(conv.id, !conv.pinned) }
                },
                onRenameConversation = { conv ->
                    renameDialogConv = conv
                    renameText = conv.title
                },
                onForkConversation = { conv ->
                    scope.launch {
                        bridge.forkConversation(conv.id).onSuccess { showToast("Forked '${conv.title}'") }
                        drawerState.close()
                    }
                },
                onRewindConversation = { conv ->
                    scope.launch {
                        bridge.rewindConversation(conv.id, 2).onSuccess { showToast("Rewound last turn") }
                        drawerState.close()
                    }
                },
                onCompactConversation = { conv ->
                    scope.launch {
                        bridge.selectConversation(conv.id)
                        bridge.compactCurrentConversation().onSuccess { showToast(it) }
                    }
                },
                onDeleteConversation = { id ->
                    bridge.deleteConversation(id)
                },
                onOpenProjects = { scope.launch { drawerState.close() }; showProjectsSheet = true },
                onOpenDiff = { scope.launch { drawerState.close() }; diffInitialTab = 0; showDiffSheet = true },
                onOpenCustomizations = { scope.launch { drawerState.close() }; custInitialTab = 0; showCustomizationsSheet = true },
                onOpenSwarm = { scope.launch { drawerState.close() }; showSwarmSheet = true },
                onOpenAutomations = { scope.launch { drawerState.close() }; showAutomationsSheet = true },
                onOpenBrowser = { scope.launch { drawerState.close() }; browserInitialUrl = null; showBrowserSheet = true },
                onOpenTerminal = { scope.launch { drawerState.close() }; terminalInitialCmd = ""; showTerminalSheet = true },
                onOpenRemoteSsh = { scope.launch { drawerState.close() }; showRemoteSshSheet = true },
                onOpenHelp = { scope.launch { drawerState.close() }; helpInitialTab = 0; showHelpSheet = true },
                onRefresh = {
                    bridge.refreshConversations()
                    bridge.refreshModels()
                    bridge.refreshPermissions()
                    bridge.refreshUsage(forceRefresh = true)
                    bridge.refreshCustomizations()
                    bridge.refreshProjects()
                }
            )
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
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
                AntigravityTopBar(
                    title = chatTitle,
                    connectionState = connectionState,
                    handsFreeEnabled = handsFreeEnabled,
                    overlayRunning = overlayRunning,
                    onOpenDrawer = { scope.launch { drawerState.open() } },
                    onToggleHandsFree = {
                        if (VoiceLoopManager.hasAudioPermission()) {
                            VoiceLoopManager.toggleHandsFree()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    onOpenUsage = {
                        bridge.refreshUsage(forceRefresh = true)
                        showUsageSheet = true
                    },
                    onToggleOverlay = {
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
                )
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding)
            ) {
                val showEngineInstallCard = embeddedState == EmbeddedRuntimeState.MISSING_ROOTFS ||
                    installState is EngineInstallState.Downloading ||
                    installState is EngineInstallState.Extracting ||
                    installState is EngineInstallState.Failed

                AnimatedVisibility(visible = showEngineInstallCard) {
                    EngineInstallCard(
                        installState = installState,
                        onDownload = { AppContainer.engineInstaller.startInstall() },
                        onCancel = { AppContainer.engineInstaller.cancelInstall() },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                AnimatedVisibility(
                    visible = !showEngineInstallCard &&
                        connectionState == ConnectionState.CONNECTED &&
                        authStatus.checked &&
                        !authStatus.signedIn
                ) {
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
                                    try {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            }
                                        )
                                    } catch (e: Exception) {
                                        snackbarHostState.showSnackbar("Open browser failed: ${e.message}")
                                    }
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
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                AnimatedVisibility(visible = !showEngineInstallCard && connectionState == ConnectionState.DISCONNECTED) {
                    Surface(
                        color = EmergencyRedContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(0.6.dp, EmergencyRed.copy(alpha = 0.25f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clickable(onClick = onOpenSetup)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            val usingEmbedded = AppContainer.embeddedBridge.hasRootfs()
                            Text(
                                text = if (usingEmbedded) "Engine offline — tap for Setup" else "Bridge offline — tap for Setup",
                                style = MaterialTheme.typography.bodySmall,
                                color = EmergencyRed
                            )
                            Text(
                                text = if (usingEmbedded) "Start Engine" else "Start Bridge",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan,
                                modifier = Modifier
                                    .clickable {
                                        if (usingEmbedded) {
                                            AppContainer.embeddedBridge.restart()
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Starting built-in engine…")
                                                kotlinx.coroutines.delay(1500L)
                                                bridge.pollUntilConnected(attempts = 18, intervalMs = 1000L)
                                            }
                                        } else {
                                            val result = TermuxLauncher.launchBridgeDetailed(
                                                context = context,
                                                token = settings.token.value,
                                                prootDistro = settings.prootDistroName.value,
                                            )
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
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Message area + falling snow layer hugging right above composer
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (messages.isEmpty() && inlineArtifacts.isEmpty() && pendingUserQuestion == null) {
                        EmptyChatHero(
                            onPromptClick = { prompt ->
                                dispatchPromptOrCommand(prompt)
                            }
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = when {
                                    isImeVisible -> 8.dp
                                    snowEnabled -> 52.dp
                                    else -> 16.dp
                                }
                            ),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { sz ->
                                    if (sz.height != listViewportHeightPx) {
                                        listViewportHeightPx = sz.height
                                    }
                                }
                        ) {
                            items(messages, key = { it.id }) { msg ->
                                ChatMessageItem(
                                    message = msg,
                                    turnStartedAtMs = turnStartedAtMs,
                                    showThinking = showThinking,
                                    bridge = bridge,
                                    onImageClick = { spec -> lightboxImage = spec },
                                    onImageLoaded = { snapToBottomNow() },
                                    onOpenDiffReview = {
                                        diffInitialTab = 0
                                        showDiffSheet = true
                                    },
                                    onQuote = {
                                        quotedText = msg.text.take(400)
                                    },
                                    onCopy = {
                                        copyMessageText(context, msg.text)
                                        showToast("Copied")
                                    },
                                    onSpeak = { VoiceLoopManager.speakText(msg.text) }
                                )
                            }

                            items(inlineArtifacts, key = { "art-${it.id}" }) { art ->
                                InlineArtifactCard(
                                    artifact = art,
                                    onProceed = {
                                        AppBus.dismissInlineArtifact(art.id)
                                        bridge.sendMessage("Proceed with the plan.", voiceMode = false)
                                    },
                                    onDismiss = { AppBus.dismissInlineArtifact(art.id) },
                                )
                            }

                            pendingUserQuestion?.let { pq ->
                                item(key = "pq-${pq.id}") {
                                    InlineAskQuestionCard(
                                        pending = pq,
                                        onSubmit = { ans -> AppBus.submitUserQuestionAnswer(ans) },
                                        onDismiss = { AppBus.cancelUserQuestion("User skipped question.") },
                                    )
                                }
                            }

                            item(key = "__bottom_anchor__") {
                                Spacer(Modifier.height(1.dp))
                            }
                        }
                    }

                    if (snowEnabled) {
                        FallingSnowLayer(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(if (isImeVisible) 34.dp else 96.dp)
                        )
                    }
                }

                // Dismissible /btw background side-question answer card
                BtwAnswerBanner(
                    result = btwResult,
                    isLoading = isBtwLoading,
                    onCopy = {
                        btwResult?.answer?.let {
                            copyMessageText(context, it)
                            showToast("Copied /btw answer")
                        }
                    },
                    onDismiss = { bridge.dismissBtw() },
                )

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

                // Floating Slash Command & @ Mention Typeahead Popups right above composer
                if (slashSuggestions.isNotEmpty()) {
                    SlashCommandPopup(
                        commands = slashSuggestions,
                        onSelect = { spec ->
                            val q = activeSlashQuery ?: "/"
                            val prefix = inputText.removeSuffix(q)
                            if (spec.isLocalUiAction && !spec.takesArgs && prefix.isBlank()) {
                                dispatchPromptOrCommand(spec.command)
                            } else {
                                inputText = prefix + spec.command + " "
                            }
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                } else if (mentionSuggestions.isNotEmpty()) {
                    MentionPopup(
                        suggestions = mentionSuggestions,
                        onSelect = { item ->
                            val q = activeMentionQuery ?: ""
                            inputText = inputText.removeSuffix("@$q") + item.insertText + " "
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                // Snowdrift resting cleanly on the top edge of the composer + 2-row Antigravity composer
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = if (isImeVisible) 4.dp else 8.dp)
                ) {
                    quotedText?.let { q ->
                        QuotePreviewChip(quotedText = q, onClear = { quotedText = null })
                    }

                    if (snowEnabled) {
                        SnowDriftCap(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .height(if (isImeVisible) 6.dp else 9.dp)
                        )
                    }

                    ChatComposerBar(
                        text = inputText,
                        onTextChange = { inputText = it },
                        isBusy = isBusy,
                        voiceState = voiceState,
                        pendingAttachments = pendingAttachments,
                        isUploading = isUploading,
                        onRemoveAttachment = { att -> pendingAttachments.remove(att) },
                        currentFamily = currentFamily,
                        currentVariant = currentVariant,
                        modelFamilies = modelFamilies,
                        selectedModelId = selectedModelId,
                        modelMenuExpanded = modelMenuExpanded,
                        effortMenuExpanded = effortMenuExpanded,
                        permissionMode = permissionMode,
                        permissionMenuExpanded = permissionMenuExpanded,
                        contextUsage = conversationUsage,
                        onOpenAttach = { showAttachSheet = true },
                        onModelClick = {
                            if (connectionState == ConnectionState.DISCONNECTED) {
                                bridge.connect()
                                bridge.refreshHealth()
                            }
                            if (models.isEmpty()) bridge.refreshModels()
                            modelMenuExpanded = true
                        },
                        onModelDismiss = { modelMenuExpanded = false },
                        onSelectFamily = { family ->
                            val nextVariant = pickPreferredVariant(
                                family = family,
                                preferredEffort = currentVariant?.effort.orEmpty(),
                            )
                            settings.setSelectedModel(nextVariant.id)
                            bridge.setModel(nextVariant.id)
                            modelMenuExpanded = false
                        },
                        onEffortClick = { effortMenuExpanded = true },
                        onEffortDismiss = { effortMenuExpanded = false },
                        onSelectVariant = { variant ->
                            settings.setSelectedModel(variant.id)
                            bridge.setModel(variant.id)
                            effortMenuExpanded = false
                        },
                        onPermissionClick = { permissionMenuExpanded = true },
                        onPermissionDismiss = { permissionMenuExpanded = false },
                        onSelectPermission = { mode ->
                            permissionMenuExpanded = false
                            bridge.setPermissionMode(mode)
                        },
                        onContextClick = {
                            bridge.refreshUsage(forceRefresh = true)
                            showUsageSheet = true
                        },
                        onSend = { dispatchPromptOrCommand(inputText, steerMode = false) },
                        onSteer = { dispatchPromptOrCommand(inputText, steerMode = true) },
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
                        }
                    )
                }
            }
        }
    }

    if (showAttachSheet) {
        AttachBottomSheet(
            onDismiss = { showAttachSheet = false },
            onPickPhotos = {
                showAttachSheet = false
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onTakePhoto = {
                showAttachSheet = false
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    launchCameraCapture()
                } else {
                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            },
            onPickFiles = {
                showAttachSheet = false
                filePickerLauncher.launch(arrayOf("*/*"))
            }
        )
    }

    if (showUsageSheet) {
        ContextUsageBottomSheet(
            usage = conversationUsage,
            snapshot = usageSnapshot,
            permissionMode = permissionMode,
            isLoading = isLoadingUsage,
            onDismiss = { showUsageSheet = false },
            onRefresh = { bridge.refreshUsage(forceRefresh = true) },
            onCompact = {
                scope.launch {
                    bridge.compactCurrentConversation()
                        .onSuccess { msg -> snackbarHostState.showSnackbar(msg) }
                        .onFailure { err -> snackbarHostState.showSnackbar(err.message ?: "Compact failed") }
                }
            },
            onNewChat = {
                showUsageSheet = false
                bridge.createConversation()
            }
        )
    }

    lightboxImage?.let { activeImg ->
        ImageLightboxDialog(
            image = activeImg,
            bridge = bridge,
            onDismiss = { lightboxImage = null },
            onSaved = { msg -> showToast(msg) }
        )
    }

    if (showProjectsSheet) {
        ProjectsFilesSheet(
            onDismiss = { showProjectsSheet = false },
            onInsertMention = { m -> inputText = (inputText + " " + m + " ").trimStart() },
            onToast = { showToast(it) },
        )
    }

    if (showDiffSheet) {
        DiffArtifactsSheet(
            initialTab = diffInitialTab,
            onDismiss = { showDiffSheet = false },
            onToast = { showToast(it) },
        )
    }

    if (showCustomizationsSheet) {
        CustomizationsSheet(
            initialTab = custInitialTab,
            onDismiss = { showCustomizationsSheet = false },
            onRunSkill = { cmd -> inputText = cmd },
            onToast = { showToast(it) },
        )
    }

    if (showSwarmSheet) {
        SwarmBoardSheet(
            onDismiss = { showSwarmSheet = false },
            onInsertCommand = { cmd -> inputText = cmd },
        )
    }

    if (showAutomationsSheet) {
        AutomationsSheet(
            onDismiss = { showAutomationsSheet = false },
            onToast = { showToast(it) },
        )
    }

    if (showTerminalSheet) {
        TerminalSheet(
            initialCommand = terminalInitialCmd,
            onDismiss = { showTerminalSheet = false },
        )
    }

    if (showBrowserSheet) {
        BuiltInBrowserSheet(
            initialUrl = browserInitialUrl,
            onDismiss = { showBrowserSheet = false },
            onAttachScreenshot = { uri -> handleUploadedUris(listOf(uri)) },
        )
    }

    if (showRemoteSshSheet) {
        RemoteSshSheet(
            onDismiss = { showRemoteSshSheet = false },
            onOpenTerminalCmd = { cmd ->
                terminalInitialCmd = cmd
                showTerminalSheet = true
            },
            onToast = { showToast(it) },
        )
    }

    if (showThemeSheet) {
        ThemePickerSheet(onDismiss = { showThemeSheet = false })
    }

    if (showHelpSheet) {
        HelpChangelogSheet(
            initialTab = helpInitialTab,
            onDismiss = { showHelpSheet = false },
            onSelectCommand = { cmd -> inputText = cmd },
            onToast = { showToast(it) },
        )
    }

    renameDialogConv?.let { targetConv ->
        AlertDialog(
            onDismissRequest = { renameDialogConv = null },
            containerColor = SurfaceDark,
            titleContentColor = TextPrimary,
            title = { Text("Rename chat", fontSize = 15.sp, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val cleaned = renameText.trim()
                    if (cleaned.isNotEmpty()) {
                        scope.launch { bridge.renameConversation(targetConv.id, cleaned) }
                    }
                    renameDialogConv = null
                }) { Text("Save", color = ElectricCyan) }
            },
            dismissButton = {
                TextButton(onClick = { renameDialogConv = null }) { Text("Cancel", color = TextMuted) }
            },
        )
    }
}

@Composable
private fun AntigravityTopBar(
    title: String,
    connectionState: ConnectionState,
    handsFreeEnabled: Boolean,
    overlayRunning: Boolean,
    onOpenDrawer: () -> Unit,
    onToggleHandsFree: () -> Unit,
    onOpenUsage: () -> Unit,
    onToggleOverlay: () -> Unit,
) {
    val dotColor = when (connectionState) {
        ConnectionState.CONNECTED -> StatusGreen
        ConnectionState.CONNECTING -> StatusAmber
        ConnectionState.DISCONNECTED -> EmergencyRed
    }

    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenDrawer)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_antigravity_mark),
                    contentDescription = "Agy Mobile menu",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(20.dp)
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Open chats",
                    tint = TextMuted,
                    modifier = Modifier.size(15.dp)
                )
            }

            Spacer(Modifier.width(4.dp))

            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )

            Spacer(Modifier.width(8.dp))

            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenDrawer)
            )

            IconButton(
                onClick = onToggleHandsFree,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (handsFreeEnabled) VividVioletContainer else Color.Transparent)
            ) {
                Icon(
                    imageVector = Icons.Rounded.HeadsetMic,
                    contentDescription = "Hands-free voice",
                    tint = if (handsFreeEnabled) VividViolet else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onOpenUsage,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Insights,
                    contentDescription = "Usage and context",
                    tint = TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onToggleOverlay,
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (overlayRunning) ElectricCyanContainer else Color.Transparent)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Layers,
                    contentDescription = "Floating overlay",
                    tint = if (overlayRunning) ElectricCyan else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF1D1C24))
    }
}

@Composable
internal fun FallingSnowLayer(modifier: Modifier = Modifier) {
    val flakes = remember {
        val rng = Random(20261228)
        List(44) {
            SnowflakeSpec(
                xFrac = rng.nextFloat(),
                yOffset = rng.nextFloat(),
                speed = 0.14f + rng.nextFloat() * 0.22f,
                radiusDp = 0.75f + rng.nextFloat() * 1.35f,
                alpha = 0.28f + rng.nextFloat() * 0.65f,
                swayAmp = 4f + rng.nextFloat() * 10f,
                swayFreq = 0.7f + rng.nextFloat() * 1.2f,
                phase = rng.nextFloat() * (2f * PI.toFloat()),
            )
        }
    }

    var elapsedSeconds by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val startNanos = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                elapsedSeconds = ((now - startNanos) / 1_000_000L)
            }
        }
    }

    Canvas(modifier = modifier) {
        val t = elapsedSeconds / 1000f
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        for (f in flakes) {
            val progress = (f.yOffset + t * f.speed) % 1f
            val y = progress * h
            // Gentle fade-in from top edge and fade right at snowdrift edge
            val edgeAlpha = when {
                progress < 0.18f -> progress / 0.18f
                progress > 0.90f -> (1f - progress) / 0.10f
                else -> 1f
            }
            val sway = sin(t * f.swayFreq + f.phase) * f.swayAmp * density * 0.45f
            val x = (f.xFrac * w + sway).coerceIn(2f, w - 2f)
            drawCircle(
                color = Color(0xFFEBF2FC).copy(alpha = (f.alpha * edgeAlpha).coerceIn(0f, 1f)),
                radius = f.radiusDp * density,
                center = Offset(x, y)
            )
        }
    }
}

@Composable
internal fun SnowDriftCap(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val path = Path().apply {
            moveTo(0f, h)
            cubicTo(w * 0.04f, h * 0.35f, w * 0.09f, h * 0.42f, w * 0.14f, h * 0.56f)
            cubicTo(w * 0.19f, h * 0.68f, w * 0.24f, h * 0.14f, w * 0.31f, h * 0.20f)
            cubicTo(w * 0.38f, h * 0.26f, w * 0.42f, h * 0.55f, w * 0.48f, h * 0.32f)
            cubicTo(w * 0.55f, h * 0.08f, w * 0.61f, h * 0.12f, w * 0.68f, h * 0.36f)
            cubicTo(w * 0.74f, h * 0.54f, w * 0.79f, h * 0.22f, w * 0.85f, h * 0.30f)
            cubicTo(w * 0.91f, h * 0.38f, w * 0.96f, h * 0.50f, w, h)
            close()
        }

        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(SnowDriftTop, SnowDriftBottom),
                startY = 0f,
                endY = h
            )
        )
    }
}

@Composable
internal fun ModelFamilyDropdown(
    expanded: Boolean,
    families: List<ModelFamily>,
    selectedBaseName: String?,
    onDismiss: () -> Unit,
    onSelectFamily: (ModelFamily) -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .background(SurfaceElevated)
            .widthIn(min = 230.dp)
    ) {
        families.forEach { family ->
            val selected = family.baseName == selectedBaseName
            val effortSummary = family.variants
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
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) ElectricCyan else TextPrimary
                            )
                            if (effortSummary.isNotBlank()) {
                                Text(
                                    text = effortSummary,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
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
                onClick = { onSelectFamily(family) }
            )
        }
    }
}

@Composable
internal fun EffortPickerDropdown(
    expanded: Boolean,
    family: ModelFamily,
    selectedModelId: String,
    onDismiss: () -> Unit,
    onSelectVariant: (ModelVariant) -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .background(SurfaceElevated)
            .widthIn(min = 144.dp)
    ) {
        family.variants.forEach { variant ->
            val selected = variant.id == selectedModelId
            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = variant.effort.ifBlank { "Default" },
                            style = MaterialTheme.typography.bodyMedium,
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
                onClick = { onSelectVariant(variant) }
            )
        }
    }
}

@Composable
internal fun PermissionDropdown(
    expanded: Boolean,
    currentMode: String,
    onDismiss: () -> Unit,
    onSelectMode: (String) -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        modifier = Modifier
            .background(SurfaceElevated)
            .widthIn(min = 232.dp)
    ) {
        PERMISSION_OPTIONS.forEach { opt ->
            val selected = opt.id == currentMode.lowercase(Locale.ROOT)
            DropdownMenuItem(
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = if (selected) ElectricCyan else TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = opt.title,
                                style = MaterialTheme.typography.bodyMedium,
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
                onClick = { onSelectMode(opt.id) }
            )
        }
    }
}

@Composable
private fun ConversationDrawerContent(
    conversations: List<ConversationSummary>,
    currentConversationId: String?,
    activeCwd: String,
    connectionState: ConnectionState,
    onNewChat: () -> Unit,
    onSelectConversation: (String) -> Unit,
    onPinConversation: (ConversationSummary) -> Unit,
    onRenameConversation: (ConversationSummary) -> Unit,
    onForkConversation: (ConversationSummary) -> Unit,
    onRewindConversation: (ConversationSummary) -> Unit,
    onCompactConversation: (ConversationSummary) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onOpenProjects: () -> Unit,
    onOpenDiff: () -> Unit,
    onOpenCustomizations: () -> Unit,
    onOpenSwarm: () -> Unit,
    onOpenAutomations: () -> Unit,
    onOpenBrowser: () -> Unit,
    onOpenTerminal: () -> Unit,
    onOpenRemoteSsh: () -> Unit,
    onOpenHelp: () -> Unit,
    onRefresh: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var workspaceExpanded by remember { mutableStateOf(true) }
    val filtered = remember(conversations, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) conversations else conversations.filter { it.title.contains(q, ignoreCase = true) }
    }
    val pinnedChats = remember(filtered) { filtered.filter { it.pinned } }
    val recentChats = remember(filtered) { filtered.filterNot { it.pinned } }

    val drawerShape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp)
    val dotColor = when (connectionState) {
        ConnectionState.CONNECTED -> StatusGreen
        ConnectionState.CONNECTING -> StatusAmber
        ConnectionState.DISCONNECTED -> EmergencyRed
    }
    val activeProjectLabel = activeCwd.trimEnd('/').substringAfterLast('/').ifBlank { "root" }

    ModalDrawerSheet(
        drawerContainerColor = Color(0xFF0B0B0E),
        drawerContentColor = TextPrimary,
        drawerShape = drawerShape,
        drawerTonalElevation = 0.dp,
        windowInsets = WindowInsets(0, 0, 0, 0),
        modifier = Modifier
            .width(292.dp)
            .border(0.7.dp, Color(0xFF1F1E27), drawerShape)
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 13.dp, vertical = 12.dp)
        ) {
            // Minimal Desktop Antigravity sidebar header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_antigravity_mark),
                    contentDescription = "Agy Mobile",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(9.dp))
                Text(
                    text = "Agy Mobile",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = TextPrimary
                )
                Spacer(Modifier.width(7.dp))
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(Modifier.weight(1f))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(onClick = onOpenHelp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HelpOutline,
                        contentDescription = "Commands & Help",
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(onClick = onRefresh)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh",
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Active Project selector pill + New Chat
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = ComposerSurface,
                    border = BorderStroke(0.7.dp, SurfaceBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(34.dp)
                        .clickable(onClick = onOpenProjects)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 9.dp)
                    ) {
                        Icon(Icons.Rounded.Folder, null, tint = StatusAmber, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = activeProjectLabel,
                            fontSize = 12.sp,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = TextMuted, modifier = Modifier.size(14.dp))
                    }
                }
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = ElectricCyanContainer,
                    border = BorderStroke(0.7.dp, ElectricCyan.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .height(34.dp)
                        .clickable(onClick = onNewChat)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = ElectricCyan, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("New", fontSize = 12.sp, color = ElectricCyan, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Compact search chats bar
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(0xFF121117),
                border = BorderStroke(0.6.dp, Color(0xFF22212A)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 9.dp)
                ) {
                    Icon(Icons.Rounded.Search, null, tint = TextMuted, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(7.dp))
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 12.sp, color = TextPrimary),
                        cursorBrush = SolidColor(ElectricCyan),
                        decorationBox = { inner ->
                            if (searchQuery.isEmpty()) Text("Search chats…", fontSize = 12.sp, color = TextMuted)
                            inner()
                        },
                        modifier = Modifier.weight(1f)
                    )
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(20.dp).clip(CircleShape).clickable { searchQuery = "" }
                        ) {
                            Icon(Icons.Rounded.Close, "Clear", tint = TextMuted, modifier = Modifier.size(13.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Scrollable Workspace surfaces + Pinned + Recent chats
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f)
            ) {
                item(key = "ws-header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { workspaceExpanded = !workspaceExpanded }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "WORKSPACE",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Medium),
                            color = TextMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (workspaceExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                if (workspaceExpanded) {
                    item(key = "ws-grid") {
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                            SidebarNavItem(Icons.Rounded.Folder, "Projects & Files", StatusAmber, onOpenProjects)
                            SidebarNavItem(Icons.Rounded.RateReview, "Diff & Artifacts", StatusGreen, onOpenDiff)
                            SidebarNavItem(Icons.Rounded.Extension, "Plugins, Skills & MCP", VividViolet, onOpenCustomizations)
                            SidebarNavItem(Icons.Rounded.Hub, "Swarm & Subagents", ElectricCyan, onOpenSwarm)
                            SidebarNavItem(Icons.Rounded.Schedule, "Automations & Schedules", BrandBlue, onOpenAutomations)
                            SidebarNavItem(Icons.Rounded.Language, "Built-in Browser", ElectricCyan, onOpenBrowser)
                            SidebarNavItem(Icons.Rounded.Terminal, "Integrated Terminal", TextSecondary, onOpenTerminal)
                            SidebarNavItem(Icons.Rounded.Dns, "Remote Control & SSH", TextSecondary, onOpenRemoteSsh)
                        }
                    }
                }

                if (pinnedChats.isNotEmpty()) {
                    item(key = "pinned-hdr") {
                        Text(
                            text = "PINNED (${pinnedChats.size})",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Medium),
                            color = TextMuted,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }
                    items(pinnedChats, key = { "pin-${it.id}" }) { convo ->
                        DrawerConversationRow(
                            convo = convo,
                            selected = convo.id == currentConversationId,
                            onSelect = { onSelectConversation(convo.id) },
                            onPin = { onPinConversation(convo) },
                            onRename = { onRenameConversation(convo) },
                            onFork = { onForkConversation(convo) },
                            onRewind = { onRewindConversation(convo) },
                            onCompact = { onCompactConversation(convo) },
                            onDelete = { onDeleteConversation(convo.id) },
                        )
                    }
                }

                item(key = "recent-hdr") {
                    Text(
                        text = "RECENT (${recentChats.size})",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 0.8.sp, fontWeight = FontWeight.Medium),
                        color = TextMuted,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }

                items(recentChats, key = { it.id }) { convo ->
                    DrawerConversationRow(
                        convo = convo,
                        selected = convo.id == currentConversationId,
                        onSelect = { onSelectConversation(convo.id) },
                        onPin = { onPinConversation(convo) },
                        onRename = { onRenameConversation(convo) },
                        onFork = { onForkConversation(convo) },
                        onRewind = { onRewindConversation(convo) },
                        onCompact = { onCompactConversation(convo) },
                        onDelete = { onDeleteConversation(convo.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(9.dp))
        Text(label, color = TextSecondary, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DrawerConversationRow(
    convo: ConversationSummary,
    selected: Boolean,
    onSelect: () -> Unit,
    onPin: () -> Unit,
    onRename: () -> Unit,
    onFork: () -> Unit,
    onRewind: () -> Unit,
    onCompact: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Color(0xFF1B1A22) else Color.Transparent)
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp)
    ) {
        if (convo.pinned) {
            Icon(Icons.Rounded.PushPin, null, tint = ElectricCyan, modifier = Modifier.size(12.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text = convo.title.ifBlank { "Main chat" },
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.5.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
            ),
            color = if (selected) TextPrimary else TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = formatRelativeTime(convo.updatedAt),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = TextMuted,
            maxLines = 1
        )
        Box {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable { menuOpen = true }
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Chat actions",
                    tint = TextMuted.copy(alpha = 0.75f),
                    modifier = Modifier.size(14.dp)
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
                modifier = Modifier.background(SurfaceElevated)
            ) {
                DropdownMenuItem(
                    text = { Text(if (convo.pinned) "Unpin" else "Pin", color = TextPrimary, fontSize = 12.5.sp) },
                    onClick = { menuOpen = false; onPin() }
                )
                DropdownMenuItem(
                    text = { Text("Rename", color = TextPrimary, fontSize = 12.5.sp) },
                    onClick = { menuOpen = false; onRename() }
                )
                DropdownMenuItem(
                    text = { Text("Fork (/fork)", color = TextPrimary, fontSize = 12.5.sp) },
                    onClick = { menuOpen = false; onFork() }
                )
                DropdownMenuItem(
                    text = { Text("Rewind (/rewind)", color = TextPrimary, fontSize = 12.5.sp) },
                    onClick = { menuOpen = false; onRewind() }
                )
                DropdownMenuItem(
                    text = { Text("Compact (/compact)", color = TextPrimary, fontSize = 12.5.sp) },
                    onClick = { menuOpen = false; onCompact() }
                )
                DropdownMenuItem(
                    text = { Text("Delete", color = EmergencyRed, fontSize = 12.5.sp) },
                    onClick = { menuOpen = false; onDelete() }
                )
            }
        }
    }
}

private fun formatRelativeTime(timestampMs: Long): String {
    val diffMs = (System.currentTimeMillis() - timestampMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    val days = hours / 24L
    return when {
        mins < 1L -> "now"
        mins < 60L -> "${mins}m"
        hours < 24L -> "${hours}h"
        days < 7L -> "${days}d"
        else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
    }
}

private data class QuickSuggestion(
    val icon: ImageVector,
    val title: String,
    val prompt: String,
    val accent: Color
)

@Composable
private fun EmptyChatHero(
    onPromptClick: (String) -> Unit
) {
    val suggestions = remember {
        listOf(
            QuickSuggestion(
                icon = Icons.Rounded.BatteryChargingFull,
                title = "Battery & alerts",
                prompt = "Check my battery & notifications",
                accent = BrandGreen
            ),
            QuickSuggestion(
                icon = Icons.Rounded.Smartphone,
                title = "Read my screen",
                prompt = "What's currently on my screen?",
                accent = BrandBlue
            ),
            QuickSuggestion(
                icon = Icons.Rounded.Timer,
                title = "Quick timer",
                prompt = "Set a 10 minute timer",
                accent = ElectricCyan
            ),
            QuickSuggestion(
                icon = Icons.Rounded.FlashlightOn,
                title = "Flashlight",
                prompt = "Turn on flashlight",
                accent = BrandRed
            )
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Image(
            painter = painterResource(R.drawable.ic_antigravity_mark),
            contentDescription = "Agy Mobile",
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(54.dp)
        )

        Spacer(Modifier.height(14.dp))

        Text(
            text = "Agy Mobile",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "On-device Antigravity · 46 tools · / commands · @ mentions",
            style = MaterialTheme.typography.bodySmall,
            color = TextMuted,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(28.dp))

        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            suggestions.chunked(2).forEach { rowItems ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    rowItems.forEach { item ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SurfaceDark,
                            border = BorderStroke(0.7.dp, SurfaceBorder),
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onPromptClick(item.prompt) }
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = item.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = TextPrimary,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = item.prompt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal data class InlineImageSpec(
    val path: String,
    val caption: String = "",
    val localUri: String? = null,
)

internal data class ParsedAssistantContent(
    val cleanText: String,
    val images: List<InlineImageSpec>,
)

private val MD_IMAGE_REGEX = Regex("""!\[([^\]]*)\]\(([^)\s]+)\)""")
private val MD_FILE_LINK_REGEX = Regex("""\[([^\]]+)\]\((file:///[^)\s]+)\)""")
private val IMAGE_EXT_REGEX = Regex("""\.(png|jpe?g|webp|gif|bmp)$""", RegexOption.IGNORE_CASE)

private fun normalizeImagePath(raw: String): String {
    var p = raw.trim()
    if (p.startsWith("file://", ignoreCase = true)) {
        p = p.removePrefix("file://").removePrefix("FILE://")
    }
    return p
}

internal fun parseAssistantContent(rawText: String, tools: List<ToolActivity>): ParsedAssistantContent {
    val images = LinkedHashMap<String, InlineImageSpec>()

    // 1. Extract markdown images ![caption](path)
    var cleaned = MD_IMAGE_REGEX.replace(rawText) { m ->
        val alt = m.groupValues[1].trim()
        val path = normalizeImagePath(m.groupValues[2])
        if (path.startsWith("/") && IMAGE_EXT_REGEX.containsMatchIn(path)) {
            images.putIfAbsent(path, InlineImageSpec(path = path, caption = alt))
            ""
        } else {
            m.value
        }
    }

    // 2. Clean [label](file:///...) links (and extract image links if not already extracted)
    cleaned = MD_FILE_LINK_REGEX.replace(cleaned) { m ->
        val label = m.groupValues[1].trim()
        val path = normalizeImagePath(m.groupValues[2])
        if (path.startsWith("/") && IMAGE_EXT_REGEX.containsMatchIn(path)) {
            images.putIfAbsent(path, InlineImageSpec(path = path, caption = label))
            ""
        } else {
            "`$label`"
        }
    }

    // 3. Fallback: scan tool params/outputs for newly generated brain images if none in markdown
    if (images.isEmpty()) {
        val pathRe = Regex("""(/root/\.gemini/antigravity-cli/brain/[^\s"'`)]+\.(?:png|jpe?g|webp))""", RegexOption.IGNORE_CASE)
        for (tool in tools) {
            val isImgTool = tool.name.contains("image", ignoreCase = true) ||
                tool.name.contains("subagent", ignoreCase = true) ||
                tool.name.contains("read_file", ignoreCase = true)
            if (!isImgTool) continue
            for (src in listOf(tool.output, tool.params)) {
                pathRe.findAll(src).forEach { m ->
                    val p = m.groupValues[1]
                    if (!p.contains("/.system_generated/") && !p.contains("/.tempmediaStorage/")) {
                        images.putIfAbsent(p, InlineImageSpec(path = p, caption = p.substringAfterLast('/')))
                    }
                }
            }
        }
    }

    // Remove orphan "Saved to:" lines left empty after stripping the image link
    cleaned = cleaned.lines()
        .filterNot { line ->
            val t = line.trim()
            images.isNotEmpty() && (t.equals("Saved to:", ignoreCase = true) || t.equals("Saved at:", ignoreCase = true))
        }
        .joinToString("\n")
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()

    return ParsedAssistantContent(cleanText = cleaned, images = images.values.toList())
}

internal fun humanizeToolStep(tool: ToolActivity): String {
    val rawName = tool.name.trim()
    val jsonObj = rememberJsonOrNull(tool.params)
    return when (rawName) {
        "call_mcp_tool" -> {
            val toolName = jsonObj?.optString("ToolName").orEmpty().ifBlank {
                jsonObj?.optString("tool_name").orEmpty()
            }
            when (toolName) {
                "capture_screenshot" -> "Capture phone screenshot"
                "get_screen_tree" -> "Inspect phone screen layout"
                "get_battery_status" -> "Check battery status"
                "list_notifications" -> "Read phone notifications"
                "open_app" -> "Open app"
                "tap_element", "tap_coordinates" -> "Tap screen element"
                "swipe" -> "Swipe on screen"
                "type_text" -> "Type text on screen"
                "toggle_flashlight" -> "Toggle flashlight"
                "set_timer", "set_alarm" -> "Set timer / alarm"
                else -> if (toolName.isNotBlank()) {
                    toolName.replace('_', ' ').replaceFirstChar { it.uppercase() }
                } else {
                    "Run phone tool"
                }
            }
        }
        "invoke_subagent" -> {
            val role = jsonObj?.optString("Role").orEmpty()
            val typeName = jsonObj?.optString("TypeName").orEmpty()
            when {
                typeName.contains("image", ignoreCase = true) || role.contains("image", ignoreCase = true) ->
                    "Generate image with Nano Banana"
                typeName.contains("browser", ignoreCase = true) ->
                    if (role.isNotBlank()) "Browser: $role" else "Run browser agent"
                role.isNotBlank() -> role
                else -> "Run specialist agent"
            }
        }
        "generate_image" -> "Generate image"
        "read_file", "view_file" -> {
            val p = jsonObj?.optString("Path").orEmpty().ifBlank { jsonObj?.optString("path").orEmpty() }
            val base = p.substringAfterLast('/').takeIf { it.isNotBlank() }
            when {
                base != null && IMAGE_EXT_REGEX.containsMatchIn(base) -> "Inspect image $base"
                base != null && base.endsWith(".json") && p.contains("/mcp/") ->
                    "Load ${base.removeSuffix(".json").replace('_', ' ')} tool"
                base != null -> "Read $base"
                else -> "Read file"
            }
        }
        "write_to_file", "replace_file_content", "multi_replace_file_content" -> {
            val p = jsonObj?.optString("Path").orEmpty().ifBlank { jsonObj?.optString("TargetFile").orEmpty() }
            val base = p.substringAfterLast('/').takeIf { it.isNotBlank() }
            if (base != null) "Update $base" else "Edit file"
        }
        "run_command" -> {
            val cmd = jsonObj?.optString("CommandLine").orEmpty().trim()
            if (cmd.isNotBlank()) "Run ${cmd.take(36)}" else "Run shell command"
        }
        "search_web" -> {
            val q = jsonObj?.optString("query").orEmpty().trim()
            if (q.isNotBlank()) "Search web: ${q.take(34)}" else "Search the web"
        }
        "read_url_content" -> "Read web page"
        else -> rawName.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

private fun rememberJsonOrNull(raw: String): JSONObject? {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("{")) return null
    return try {
        JSONObject(trimmed)
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun ChatMessageItem(
    message: ChatMessage,
    turnStartedAtMs: Long,
    showThinking: Boolean,
    bridge: com.agyphone.assistant.data.BridgeClient,
    onImageClick: (InlineImageSpec) -> Unit,
    onImageLoaded: () -> Unit,
    onOpenDiffReview: () -> Unit,
    onQuote: () -> Unit,
    onCopy: () -> Unit,
    onSpeak: () -> Unit
) {
    val isUser = message.role == "user"

    if (isUser) {
        val imageAtts = message.attachments.filter { it.isImage }
        val fileAtts = message.attachments.filterNot { it.isImage }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (imageAtts.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.widthIn(max = 300.dp)
                ) {
                    items(imageAtts, key = { it.path }) { att ->
                        val spec = InlineImageSpec(path = att.path, caption = att.name, localUri = att.localUri)
                        RemoteChatImageCard(
                            image = spec,
                            bridge = bridge,
                            compact = true,
                            onClick = { onImageClick(spec) }
                        )
                    }
                }
            }
            if (message.text.isNotBlank() || fileAtts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = UserBubbleSurface,
                    border = BorderStroke(0.6.dp, UserBubbleBorder),
                    modifier = Modifier.widthIn(max = 310.dp)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        if (fileAtts.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(fileAtts) { att ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = SurfaceElevated,
                                        border = BorderStroke(0.5.dp, SurfaceBorder)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                                                contentDescription = null,
                                                tint = ElectricCyan,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = att.name,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.widthIn(max = 150.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (message.text.isNotBlank()) {
                            Text(
                                text = message.text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                                color = TextPrimary
                            )
                        }
                    }
                }
            }
        }
    } else {
        val parsed = remember(message.text, message.tools) {
            parseAssistantContent(message.text, message.tools)
        }
        val activeTool = message.tools.lastOrNull {
            val s = it.state.uppercase(Locale.ROOT)
            s == "ACTIVE" || s == "RUNNING"
        }
        val hasValidDuration = message.durationSeconds != null &&
            message.durationSeconds > 0.0 &&
            message.durationSeconds <= 600.0
        var toolsExpanded by remember(message.id) { mutableStateOf(message.isStreaming) }
        LaunchedEffect(message.isStreaming) {
            if (message.isStreaming) {
                toolsExpanded = true
            } else {
                toolsExpanded = false
            }
        }

        // Live 1-second ticker while assistant is working
        var liveElapsedSecs by remember(message.id) { mutableLongStateOf(1L) }
        LaunchedEffect(message.isStreaming, turnStartedAtMs) {
            if (message.isStreaming) {
                val base = if (turnStartedAtMs > 0L) turnStartedAtMs else message.timestamp
                while (true) {
                    liveElapsedSecs = ((System.currentTimeMillis() - base) / 1000L).coerceAtLeast(1L)
                    delay(1000L)
                }
            }
        }

        val showWorkHeader = message.isStreaming || message.tools.isNotEmpty() || hasValidDuration

        Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (showWorkHeader) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = message.tools.isNotEmpty() || message.isStreaming) {
                            toolsExpanded = !toolsExpanded
                        }
                        .padding(vertical = 2.dp)
                ) {
                    val headerLabel = when {
                        message.isStreaming -> "Working for ${liveElapsedSecs}s"
                        hasValidDuration -> "Worked for ${formatDuration(message.durationSeconds!!)}"
                        else -> "${message.tools.size} step${if (message.tools.size == 1) "" else "s"}"
                    }
                    Text(
                        text = headerLabel,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = TextMuted
                    )
                    if (message.tools.isNotEmpty() || message.isStreaming) {
                        Icon(
                            imageVector = if (toolsExpanded) Icons.Rounded.ExpandMore else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Toggle steps",
                            tint = TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Desktop Antigravity live step checklist card
            val showStepCard = showThinking && toolsExpanded && (message.isStreaming || message.tools.isNotEmpty())
            AnimatedVisibility(visible = showStepCard) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0B0B0F),
                    border = BorderStroke(0.7.dp, Color(0xFF22212A)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp)
                    ) {
                        if (message.isStreaming && message.tools.isEmpty()) {
                            LiveThinkingStepRow(
                                label = message.thinkingSummary.ifBlank { "Analyzing request & planning steps…" },
                                elapsedSecs = liveElapsedSecs,
                                isDone = false
                            )
                        } else if (message.thinkingSummary.isNotBlank()) {
                            LiveThinkingStepRow(
                                label = message.thinkingSummary,
                                elapsedSecs = null,
                                isDone = true
                            )
                        }

                        message.tools.forEach { tool ->
                            ToolActivityRow(tool = tool, liveElapsedSecs = liveElapsedSecs)
                        }

                        if (message.isStreaming && message.tools.isNotEmpty() && activeTool == null && parsed.cleanText.isBlank()) {
                            LiveThinkingStepRow(
                                label = "Synthesizing response…",
                                elapsedSecs = liveElapsedSecs,
                                isDone = false
                            )
                        }
                    }
                }
            }

            // Live running status footer line (matching Desktop Antigravity's "Running ... 18s >")
            if (message.isStreaming && activeTool != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 2.dp)
                ) {
                    Text(
                        text = "Running ${humanizeToolStep(activeTool)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                        color = TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Text(
                        text = "${liveElapsedSecs}s",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        ),
                        color = TextMuted
                    )
                }
            }

            if (parsed.cleanText.isNotBlank()) {
                val rendered = remember(parsed.cleanText) { renderSimpleMarkdown(parsed.cleanText) }
                Text(
                    text = rendered,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 14.5.sp,
                        lineHeight = 22.sp
                    ),
                    color = TextPrimary
                )
            }

            // Inline generated / referenced images (just like Desktop Antigravity)
            if (parsed.images.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    parsed.images.forEach { imgSpec ->
                        RemoteChatImageCard(
                            image = imgSpec,
                            bridge = bridge,
                            compact = false,
                            onImageLoaded = onImageLoaded,
                            onClick = { onImageClick(imgSpec) }
                        )
                    }
                }
            }

            // Desktop Antigravity inline diff review bar ("3 files changed +42 -11 · Review")
            message.diffSummary?.takeIf { it.filesChanged > 0 && !message.isStreaming }?.let { diff ->
                InlineDiffPill(diff = diff, onReviewClick = onOpenDiffReview)
            }

            if (!message.isStreaming && (parsed.cleanText.isNotBlank() || parsed.images.isNotEmpty())) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onCopy,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy response",
                            tint = TextMuted,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (parsed.cleanText.isNotBlank()) {
                        IconButton(
                            onClick = onQuote,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FormatQuote,
                                contentDescription = "Quote reply",
                                tint = TextMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onSpeak,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Read aloud",
                            tint = TextMuted,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiveThinkingStepRow(
    label: String,
    elapsedSecs: Long?,
    isDone: Boolean,
) {
    val infinite = rememberInfiniteTransition(label = "thinkPulse")
    val pulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseAlpha"
    )

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        if (isDone) {
            Icon(
                imageVector = Icons.Outlined.CheckCircle,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(14.dp)
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                strokeWidth = 1.7.dp,
                color = ElectricCyan.copy(alpha = pulse)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontSize = 12.5.sp,
                fontWeight = if (isDone) FontWeight.Normal else FontWeight.Medium
            ),
            color = if (isDone) TextMuted else TextPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (elapsedSecs != null && !isDone) {
            Text(
                text = "${elapsedSecs}s",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                ),
                color = TextMuted
            )
        }
    }
}

@Composable
internal fun RemoteChatImageCard(
    image: InlineImageSpec,
    bridge: com.agyphone.assistant.data.BridgeClient,
    compact: Boolean,
    onImageLoaded: () -> Unit = {},
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = image.path, key2 = image.localUri) {
        value = withContext(Dispatchers.IO) {
            try {
                val bytes = if (!image.localUri.isNullOrBlank()) {
                    context.contentResolver.openInputStream(Uri.parse(image.localUri))?.use { it.readBytes() }
                } else {
                    bridge.fetchRemoteImageBytes(image.path)
                }
                if (bytes != null && bytes.isNotEmpty()) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    val maxDim = if (compact) 420 else 1280
                    var sample = 1
                    while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                        sample *= 2
                    }
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
                } else {
                    null
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    LaunchedEffect(bitmap) {
        if (bitmap != null && !compact) {
            onImageLoaded()
        }
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF101015),
        border = BorderStroke(0.7.dp, SurfaceBorder),
        modifier = if (compact) {
            Modifier
                .size(112.dp)
                .clickable(onClick = onClick)
        } else {
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
        }
    ) {
        if (bitmap != null) {
            Box {
                Image(
                    bitmap = bitmap!!,
                    contentDescription = image.caption.ifBlank { "Image" },
                    contentScale = if (compact) ContentScale.Crop else ContentScale.FillWidth,
                    modifier = if (compact) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 340.dp)
                    }
                )
                if (!compact) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xAA070709)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = "Expand image",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    if (image.caption.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Color(0xCC070709))
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = image.caption,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = if (compact) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 1.8.dp,
                        color = ElectricCyan
                    )
                    if (!compact) {
                        Text(
                            text = "Loading image…",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageLightboxDialog(
    image: InlineImageSpec,
    bridge: com.agyphone.assistant.data.BridgeClient,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }

    val loaded by produceState<Pair<ImageBitmap?, ByteArray?>>(initialValue = null to null, key1 = image.path, key2 = image.localUri) {
        value = withContext(Dispatchers.IO) {
            try {
                val bytes = if (!image.localUri.isNullOrBlank()) {
                    context.contentResolver.openInputStream(Uri.parse(image.localUri))?.use { it.readBytes() }
                } else {
                    bridge.fetchRemoteImageBytes(image.path)
                }
                val bmp = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
                bmp to bytes
            } catch (_: Exception) {
                null to null
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xF5070709))
                .clickable(onClick = onDismiss)
        ) {
            if (loaded.first != null) {
                Image(
                    bitmap = loaded.first!!,
                    contentDescription = image.caption.ifBlank { "Image preview" },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 64.dp)
                )
            } else {
                CircularProgressIndicator(
                    color = ElectricCyan,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
            ) {
                Text(
                    text = image.caption.ifBlank { image.path.substringAfterLast('/') },
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(0.6.dp, SurfaceBorder),
                    modifier = Modifier.clickable(enabled = !saving && loaded.second != null) {
                        val rawBytes = loaded.second ?: return@clickable
                        saving = true
                        scope.launch {
                            val ok = saveImageToGallery(context, image.path, rawBytes)
                            saving = false
                            onSaved(if (ok) "Saved to Gallery (Pictures/AgyMobile)" else "Could not save image")
                        }
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Save to gallery",
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (saving) "Saving…" else "Save",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(SurfaceElevated)
                        .clickable(onClick = onDismiss)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private suspend fun saveImageToGallery(context: Context, sourcePath: String, bytes: ByteArray): Boolean =
    withContext(Dispatchers.IO) {
        try {
            val baseName = sourcePath.substringAfterLast('/').ifBlank { "agy_${System.currentTimeMillis()}.jpg" }
            val mime = when {
                baseName.endsWith(".png", ignoreCase = true) -> "image/png"
                baseName.endsWith(".webp", ignoreCase = true) -> "image/webp"
                else -> "image/jpeg"
            }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, baseName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AgyMobile")
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext false
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: return@withContext false
            true
        } catch (_: Exception) {
            false
        }
    }

internal fun formatDuration(secs: Double): String {
    if (secs < 60.0) return "${secs.roundToInt().coerceAtLeast(1)}s"
    val total = secs.roundToInt()
    val m = total / 60
    val s = total % 60
    return if (s == 0) "${m}m" else "${m}m ${s}s"
}

internal fun copyMessageText(context: Context, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("Agy Mobile", value))
}

internal fun renderSimpleMarkdown(raw: String): AnnotatedString {
    val lines = raw.replace("\r\n", "\n").split('\n')
    val inlineRegex = Regex("""(`[^`\n]+`|\*\*[^*\n]+\*\*|\*[^*\n]+\*)""")
    return buildAnnotatedString {
        lines.forEachIndexed { lineIdx, origLine ->
            val trimmedStart = origLine.trimStart()
            val leading = origLine.length - trimmedStart.length
            val line = when {
                trimmedStart.startsWith("- ") || trimmedStart.startsWith("* ") ->
                    " ".repeat(leading) + "• " + trimmedStart.substring(2)
                else -> origLine
            }

            var cursor = 0
            for (match in inlineRegex.findAll(line)) {
                if (match.range.first > cursor) {
                    append(line.substring(cursor, match.range.first))
                }
                val token = match.value
                when {
                    token.startsWith("`") && token.endsWith("`") -> {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                color = ElectricCyan,
                                background = Color(0xFF1A1920),
                                fontSize = 13.sp
                            )
                        ) {
                            append(token.substring(1, token.length - 1))
                        }
                    }
                    token.startsWith("**") && token.endsWith("**") -> {
                        withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = TextPrimary)) {
                            append(token.substring(2, token.length - 2))
                        }
                    }
                    token.startsWith("*") && token.endsWith("*") -> {
                        withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                            append(token.substring(1, token.length - 1))
                        }
                    }
                    else -> append(token)
                }
                cursor = match.range.last + 1
            }
            if (cursor < line.length) {
                append(line.substring(cursor))
            }
            if (lineIdx < lines.lastIndex) append('\n')
        }
    }
}

@Composable
internal fun ToolActivityRow(tool: ToolActivity, liveElapsedSecs: Long = 0L) {
    var expanded by remember(tool.stepIndex, tool.name) { mutableStateOf(false) }

    val stateUpper = tool.state.uppercase(Locale.ROOT)
    val isActive = stateUpper == "ACTIVE" || stateUpper == "RUNNING"
    val isDone = stateUpper == "DONE" || stateUpper == "SUCCESS"
    val displayTitle = remember(tool.name, tool.params) { humanizeToolStep(tool) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { expanded = !expanded }
            .padding(vertical = 4.dp, horizontal = 2.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            when {
                isActive -> CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.7.dp,
                    color = ElectricCyan
                )
                isDone -> Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(14.dp)
                )
                else -> Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = EmergencyRed,
                    modifier = Modifier.size(14.dp)
                )
            }

            Text(
                text = displayTitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.5.sp,
                    fontWeight = if (isActive) FontWeight.Medium else FontWeight.Normal
                ),
                color = if (isActive) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            val durLabel = when {
                isActive && liveElapsedSecs > 0L -> "${liveElapsedSecs}s"
                tool.durationSeconds != null && tool.durationSeconds > 0.0 ->
                    String.format(Locale.US, "%.1fs", tool.durationSeconds)
                else -> ""
            }
            if (durLabel.isNotBlank()) {
                Text(
                    text = durLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.5.sp
                    ),
                    color = TextMuted
                )
            }

            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = TextMuted.copy(alpha = 0.7f),
                modifier = Modifier.size(15.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 6.dp, start = 22.dp)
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
                        border = BorderStroke(0.5.dp, SurfaceBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tool.params.take(1500),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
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
                        border = BorderStroke(0.5.dp, SurfaceBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = tool.output.take(2000),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = TextSecondary,
                            modifier = Modifier.padding(8.dp)
                        )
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
        border = BorderStroke(0.8.dp, ElectricCyan.copy(alpha = 0.35f)),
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
                imageVector = Icons.Rounded.GraphicEq,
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
                    imageVector = Icons.Rounded.Close,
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
    pendingAttachments: List<ChatAttachment>,
    isUploading: Boolean,
    onRemoveAttachment: (ChatAttachment) -> Unit,
    currentFamily: ModelFamily?,
    currentVariant: ModelVariant?,
    modelFamilies: List<ModelFamily>,
    selectedModelId: String,
    modelMenuExpanded: Boolean,
    effortMenuExpanded: Boolean,
    permissionMode: String,
    permissionMenuExpanded: Boolean,
    contextUsage: ConversationUsage,
    onOpenAttach: () -> Unit,
    onModelClick: () -> Unit,
    onModelDismiss: () -> Unit,
    onSelectFamily: (ModelFamily) -> Unit,
    onEffortClick: () -> Unit,
    onEffortDismiss: () -> Unit,
    onSelectVariant: (ModelVariant) -> Unit,
    onPermissionClick: () -> Unit,
    onPermissionDismiss: () -> Unit,
    onSelectPermission: (String) -> Unit,
    onContextClick: () -> Unit,
    onSend: () -> Unit,
    onSteer: () -> Unit,
    onStop: () -> Unit,
    onMicClick: () -> Unit,
) {
    val canSend = text.isNotBlank() || pendingAttachments.isNotEmpty()
    val isListening = voiceState == VoiceLoopState.LISTENING

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 8.dp, top = 10.dp, bottom = 7.dp)
        ) {
            // Pending attachment chips
            if (pendingAttachments.isNotEmpty() || isUploading) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 2.dp, end = 2.dp, bottom = 8.dp)
                ) {
                    items(pendingAttachments, key = { it.path }) { att ->
                        PendingAttachmentChip(
                            attachment = att,
                            onRemove = { onRemoveAttachment(att) }
                        )
                    }
                    if (isUploading) {
                        item(key = "uploading") {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = UserBubbleSurface,
                                border = BorderStroke(0.6.dp, SurfaceBorder)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(12.dp),
                                        strokeWidth = 1.6.dp,
                                        color = ElectricCyan
                                    )
                                    Text(
                                        text = "Uploading…",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Row 1: Prompt input
            BasicTextField(
                value = text,
                onValueChange = onTextChange,
                textStyle = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 14.5.sp,
                    lineHeight = 20.sp,
                    color = TextPrimary
                ),
                cursorBrush = SolidColor(ElectricCyan),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (isBusy) onSteer() else onSend()
                    }
                ),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        if (text.isEmpty()) {
                            Text(
                                text = if (isBusy) "Steer active turn..." else "Ask anything, type / or @…",
                                style = TextStyle(
                                    fontFamily = FontFamily.SansSerif,
                                    fontSize = 14.5.sp,
                                    color = TextMuted
                                )
                            )
                        }
                        innerTextField()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(9.dp))

            // Row 2: Desktop Antigravity bottom toolbar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Left: + button + compact Model + Effort
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenAttach)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Attach image or file",
                            tint = TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                    }

                    Box(modifier = Modifier.weight(1f, fill = false)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable(onClick = onModelClick)
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = currentFamily?.baseName ?: "Model",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Normal
                                ),
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Choose model",
                                tint = TextMuted,
                                modifier = Modifier.size(13.dp)
                            )
                        }

                        ModelFamilyDropdown(
                            expanded = modelMenuExpanded,
                            families = modelFamilies,
                            selectedBaseName = currentFamily?.baseName,
                            onDismiss = onModelDismiss,
                            onSelectFamily = onSelectFamily
                        )
                    }

                    if (currentFamily != null && currentFamily.variants.size > 1 && currentVariant != null) {
                        Box {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF21202A))
                                    .clickable(onClick = onEffortClick)
                                    .padding(start = 5.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                            ) {
                                Text(
                                    text = currentVariant.effort.ifBlank { "Std" },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = ElectricCyan,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Choose effort",
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(12.dp)
                                )
                            }

                            EffortPickerDropdown(
                                expanded = effortMenuExpanded,
                                family = currentFamily,
                                selectedModelId = selectedModelId,
                                onDismiss = onEffortDismiss,
                                onSelectVariant = onSelectVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.width(4.dp))

                // Right: Shield Permission, Context Ring, Mic, Blue Send ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .clickable(onClick = onPermissionClick)
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Shield,
                                contentDescription = "Tool permissions",
                                tint = TextMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = permissionLabelFor(permissionMode, short = true),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = TextSecondary,
                                maxLines = 1
                            )
                        }

                        PermissionDropdown(
                            expanded = permissionMenuExpanded,
                            currentMode = permissionMode,
                            onDismiss = onPermissionDismiss,
                            onSelectMode = onSelectPermission
                        )
                    }

                    ContextRingButton(
                        percent = contextUsage.contextPercent,
                        onClick = onContextClick
                    )

                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(if (isListening) ElectricCyan else Color.Transparent)
                            .clickable(onClick = onMicClick)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Voice input",
                            tint = if (isListening) Color(0xFF0A0A0C) else TextSecondary,
                            modifier = Modifier.size(15.5.dp)
                        )
                    }

                    if (isBusy) {
                        if (canSend) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = VividVioletContainer,
                                modifier = Modifier
                                    .clickable(onClick = onSteer)
                                    .padding(horizontal = 1.dp)
                            ) {
                                Text(
                                    text = "Steer",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = VividViolet,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onStop)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(EmergencyRed)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Stop,
                                    contentDescription = "Stop turn",
                                    tint = Color(0xFF260E0D),
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    } else {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(enabled = canSend, onClick = onSend)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(if (canSend) BrandBlue else SurfaceHighest)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Send",
                                    tint = if (canSend) Color.White else TextMuted,
                                    modifier = Modifier.size(13.dp)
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
private fun PendingAttachmentChip(
    attachment: ChatAttachment,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val thumb by produceState<ImageBitmap?>(initialValue = null, key1 = attachment.localUri) {
        if (!attachment.isImage || attachment.localUri.isNullOrBlank()) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(attachment.localUri)
                val opts = BitmapFactory.Options().apply { inSampleSize = 8 }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = UserBubbleSurface,
        border = BorderStroke(0.6.dp, UserBubbleBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 5.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!,
                    contentDescription = attachment.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceElevated)
                ) {
                    Icon(
                        imageVector = if (attachment.isImage) Icons.Rounded.Image else Icons.Rounded.Description,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Text(
                text = attachment.name,
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 110.dp)
            )

            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(20.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove attachment",
                    tint = TextMuted,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
internal fun ContextRingButton(
    percent: Float,
    onClick: () -> Unit
) {
    val clamped = percent.coerceIn(0f, 100f)
    val arcColor = when {
        clamped >= 80f -> EmergencyRed
        clamped >= 50f -> StatusAmber
        else -> ContextRingAmber
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Canvas(modifier = Modifier.size(16.dp)) {
            val strokePx = 2.1.dp.toPx()
            val inset = strokePx / 2f
            val arcSize = Size(size.width - strokePx, size.height - strokePx)
            drawArc(
                color = Color(0xFF32313B),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )
            val sweep = if (clamped <= 0f) 0f else ((clamped / 100f) * 360f).coerceAtLeast(18f)
            if (sweep > 0f) {
                drawArc(
                    color = arcColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachBottomSheet(
    onDismiss: () -> Unit,
    onPickPhotos: () -> Unit,
    onTakePhoto: () -> Unit,
    onPickFiles: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDark,
        contentColor = TextPrimary
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, bottom = 28.dp)
        ) {
            Text(
                text = "Attach to prompt",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.padding(bottom = 4.dp)
            )
            AttachOptionRow(
                icon = Icons.Rounded.PhotoLibrary,
                title = "Photos & Images",
                subtitle = "Pick up to 5 images from gallery",
                accent = BrandBlue,
                onClick = onPickPhotos
            )
            AttachOptionRow(
                icon = Icons.Rounded.CameraAlt,
                title = "Take Photo",
                subtitle = "Capture directly with camera",
                accent = StatusGreen,
                onClick = onTakePhoto
            )
            AttachOptionRow(
                icon = Icons.AutoMirrored.Rounded.InsertDriveFile,
                title = "Files & Documents",
                subtitle = "PDF, code, text, JSON, logs, and more",
                accent = VividViolet,
                onClick = onPickFiles
            )
        }
    }
}

@Composable
private fun AttachOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceElevated,
        border = BorderStroke(0.6.dp, SurfaceBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f))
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
                    color = TextPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContextUsageBottomSheet(
    usage: ConversationUsage,
    snapshot: UsageSnapshot?,
    permissionMode: String,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onCompact: () -> Unit,
    onNewChat: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val contextFraction = (usage.contextPercent / 100f).coerceIn(0f, 1f)
    val ringColor = when {
        usage.contextPercent >= 80f -> EmergencyRed
        usage.contextPercent >= 50f -> StatusAmber
        else -> ContextRingAmber
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceDark,
        contentColor = TextPrimary
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 18.dp, end = 18.dp, bottom = 28.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "Context & Usage",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "Permissions: ${permissionLabelFor(permissionMode, short = false)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                IconButton(onClick = onRefresh, enabled = !isLoading) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = ElectricCyan
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Refresh usage",
                            tint = TextSecondary
                        )
                    }
                }
            }

            // Context Window Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ComposerSurface,
                border = BorderStroke(0.7.dp, SurfaceBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Context window",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "${formatCompactTokens(usage.contextTokens)} / ${formatCompactTokens(usage.contextLimit)} · ${String.format(Locale.US, "%.1f%%", usage.contextPercent)}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                            color = ringColor
                        )
                    }

                    LinearProgressIndicator(
                        progress = { contextFraction.coerceAtLeast(if (usage.contextTokens > 0) 0.015f else 0f) },
                        color = ringColor,
                        trackColor = SurfaceHighest,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MetricMiniCard("Input", formatCompactTokens(usage.inputTokens), Modifier.weight(1f))
                        MetricMiniCard("Output", formatCompactTokens(usage.outputTokens), Modifier.weight(1f))
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MetricMiniCard("Thinking", formatCompactTokens(usage.thinkingTokens), Modifier.weight(1f))
                        MetricMiniCard("Cached", formatCompactTokens(usage.cacheReadTokens), Modifier.weight(1f))
                    }

                    Text(
                        text = "${usage.turns} turn${if (usage.turns == 1) "" else "s"} · ${usage.toolCalls} tool call${if (usage.toolCalls == 1) "" else "s"} · ${formatCompactTokens(usage.totalTokens)} total tokens",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onCompact,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(0.8.dp, SurfaceBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Compact", color = TextPrimary)
                        }
                        Button(
                            onClick = onNewChat,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandBlue,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("New chat")
                        }
                    }
                }
            }

            // Account Quotas Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ComposerSurface,
                border = BorderStroke(0.7.dp, SurfaceBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        text = "Account usage & quotas",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary
                    )
                    val quotas = snapshot?.quotas.orEmpty()
                    if (quotas.isEmpty()) {
                        Text(
                            text = if (isLoading) "Loading live quotas from agy…" else "Tap refresh to load live quotas from agy.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    } else {
                        quotas.forEach { bucket ->
                            QuotaBucketRow(bucket)
                        }
                    }

                    if (snapshot != null) {
                        HorizontalDivider(thickness = 0.5.dp, color = SurfaceBorder)
                        Text(
                            text = "Local totals: ${snapshot.totalConversations} chats · ${snapshot.totalMessages} msgs · ${formatCompactTokens(snapshot.totalTokens)} tokens · ${snapshot.totalToolCalls} tools",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = UserBubbleSurface,
        border = BorderStroke(0.5.dp, SurfaceBorder),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                color = TextPrimary
            )
        }
    }
}

@Composable
private fun QuotaBucketRow(bucket: QuotaBucket) {
    val barColor = when {
        bucket.percentRemaining <= 20 -> EmergencyRed
        bucket.percentRemaining <= 45 -> StatusAmber
        else -> BrandBlue
    }
    val resetLabel = remember(bucket.resetAt) { formatResetTime(bucket.resetAt) }
    val shortMetric = bucket.metric
        .replace(" Limit Remaining", "")
        .replace("Five Hour", "5-Hour")

    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "${bucket.group} · $shortMetric",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${bucket.percentRemaining}%",
                style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace),
                color = TextPrimary
            )
        }
        LinearProgressIndicator(
            progress = { (bucket.percentRemaining / 100f).coerceIn(0f, 1f) },
            color = barColor,
            trackColor = SurfaceHighest,
            gapSize = 0.dp,
            drawStopIndicator = {},
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(999.dp))
        )
        if (resetLabel.isNotBlank()) {
            Text(
                text = resetLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = TextMuted
            )
        }
    }
}

private fun formatCompactTokens(tokens: Long): String {
    return when {
        tokens >= 1_000_000L -> String.format(Locale.US, "%.1fM", tokens / 1_000_000.0)
        tokens >= 1_000L -> String.format(Locale.US, "%.1fK", tokens / 1_000.0)
        else -> tokens.toString()
    }
}

private fun formatResetTime(iso: String): String {
    if (iso.isBlank()) return ""
    return try {
        val target = Instant.parse(iso)
        val dur = Duration.between(Instant.now(), target)
        if (dur.isNegative) return "Resetting soon"
        val days = dur.toDays()
        val hours = dur.minusDays(days).toHours()
        val mins = dur.minusDays(days).minusHours(hours).toMinutes()
        when {
            days > 0 -> "Resets in ${days}d ${hours}h"
            hours > 0 -> "Resets in ${hours}h ${mins}m"
            else -> "Resets in ${mins.coerceAtLeast(1)}m"
        }
    } catch (_: Exception) {
        ""
    }
}
