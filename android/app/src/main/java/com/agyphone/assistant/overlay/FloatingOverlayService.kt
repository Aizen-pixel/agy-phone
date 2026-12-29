package com.agyphone.assistant.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.RateReview
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.agyphone.assistant.MainActivity
import com.agyphone.assistant.R
import com.agyphone.assistant.data.AppBus
import com.agyphone.assistant.data.AppContainer
import com.agyphone.assistant.data.ChatMessage
import com.agyphone.assistant.data.ConnectionState
import com.agyphone.assistant.data.FALLBACK_MODEL_OPTIONS
import com.agyphone.assistant.data.MentionSuggestion
import com.agyphone.assistant.data.VoiceLoopState
import com.agyphone.assistant.data.groupModelsByFamily
import com.agyphone.assistant.data.pickPreferredVariant
import com.agyphone.assistant.data.resolveSelection
import com.agyphone.assistant.ui.chat.AntigravityActivityStream
import com.agyphone.assistant.ui.chat.AntigravityDotsSpinner
import com.agyphone.assistant.ui.chat.AntigravityStepsCard
import com.agyphone.assistant.ui.chat.BtwAnswerBanner
import com.agyphone.assistant.ui.chat.CodeEditInspection
import com.agyphone.assistant.ui.chat.ContextRingButton
import com.agyphone.assistant.ui.chat.EffortPickerDropdown
import com.agyphone.assistant.ui.chat.FallingSnowLayer
import com.agyphone.assistant.ui.chat.InlineArtifactCard
import com.agyphone.assistant.ui.chat.InlineAskQuestionCard
import com.agyphone.assistant.ui.chat.InlineDiffPill
import com.agyphone.assistant.ui.chat.InlineImageSpec
import com.agyphone.assistant.ui.chat.LiveThinkingStepRow
import com.agyphone.assistant.ui.chat.MentionPopup
import com.agyphone.assistant.ui.chat.ModelFamilyDropdown
import com.agyphone.assistant.ui.chat.PermissionDropdown
import com.agyphone.assistant.ui.chat.QuotePreviewChip
import com.agyphone.assistant.ui.chat.RemoteChatImageCard
import com.agyphone.assistant.ui.chat.SlashCommandCatalog
import com.agyphone.assistant.ui.chat.SlashCommandPopup
import com.agyphone.assistant.ui.chat.SnowDriftCap
import com.agyphone.assistant.ui.chat.ToolActivityRow
import com.agyphone.assistant.ui.chat.copyMessageText
import com.agyphone.assistant.ui.chat.extractChecklistSteps
import com.agyphone.assistant.ui.chat.extractClickableActivities
import com.agyphone.assistant.ui.chat.extractLatestFocus
import com.agyphone.assistant.ui.chat.formatDuration
import com.agyphone.assistant.ui.chat.humanizeToolStep
import com.agyphone.assistant.ui.chat.parseAssistantContent
import com.agyphone.assistant.ui.chat.permissionLabelFor
import com.agyphone.assistant.ui.chat.renderSimpleMarkdown
import com.agyphone.assistant.ui.theme.AgyPhoneTheme
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.BrandBlue
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.StatusAmber
import com.agyphone.assistant.ui.theme.StatusGreen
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private enum class OverlayMode {
    ORB,
    EXPANDED,
    AUTOMATION_PILL
}

private enum class MiniSizeTier {
    COMPACT,
    MEDIUM,
    LARGE
}

private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    override val viewModelStore: ViewModelStore = ViewModelStore()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModelStore.clear()
    }
}

class FloatingOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var overlayParams: WindowManager.LayoutParams
    private var composeView: ComposeView? = null
    private var tapIndicatorView: TapIndicatorView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _isExpanded = MutableStateFlow(false)
    private var savedCompactX = 24
    private var savedCompactY = 240

    private var expandedWidthPx = 900
    private var expandedHeightPx = 1200
    private var expandedX = 40
    private var expandedY = 220

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        AppContainer.init(this)
        VoiceLoopManager.init(this)
        createOverlayNotificationChannel()
        ensureForeground()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        savedCompactX = (dm.widthPixels - (72 * dm.density).roundToInt()).coerceAtLeast(16)
        savedCompactY = (dm.heightPixels * 0.34f).roundToInt()

        val savedWdp = AppContainer.settings.miniWidthDp.value
        val savedHdp = AppContainer.settings.miniHeightDp.value
        expandedWidthPx = clampExpandedWidth((savedWdp * dm.density).roundToInt())
        expandedHeightPx = clampExpandedHeight((savedHdp * dm.density).roundToInt())
        expandedX = ((dm.widthPixels - expandedWidthPx) / 2).coerceAtLeast(12)
        expandedY = (84 * dm.density).roundToInt()

        setupTapIndicatorOverlay()
        setupMainComposeOverlay()
        observeAppBus()

        _isRunning.value = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val dm = resources.displayMetrics
        if (intent?.hasExtra(EXTRA_WIDTH_DP) == true && intent.hasExtra(EXTRA_HEIGHT_DP)) {
            val wDp = intent.getIntExtra(EXTRA_WIDTH_DP, 340)
            val hDp = intent.getIntExtra(EXTRA_HEIGHT_DP, 450)
            setExpandedSizeDp(wDp, hDp)
        }

        if (intent?.hasExtra(EXTRA_EXPAND) == true) {
            val shouldExpand = intent.getBooleanExtra(EXTRA_EXPAND, false)
            _isExpanded.value = shouldExpand
            val mode = when {
                AppBus.activeAutomationTool.value != null -> OverlayMode.AUTOMATION_PILL
                shouldExpand -> OverlayMode.EXPANDED
                else -> OverlayMode.ORB
            }
            updateWindowParamsForMode(mode)
        }
        if (intent?.getBooleanExtra(EXTRA_START_VOICE, false) == true) {
            if (VoiceLoopManager.hasAudioPermission()) {
                if (AppContainer.settings.handsFreeDefault.value) {
                    VoiceLoopManager.setHandsFree(true)
                } else {
                    VoiceLoopManager.startSingleTurn()
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        serviceScope.cancel()
        if (::windowManager.isInitialized) {
            try {
                composeView?.let { windowManager.removeView(it) }
            } catch (_: Exception) {
            }
            try {
                tapIndicatorView?.let { windowManager.removeView(it) }
            } catch (_: Exception) {
            }
        }
        lifecycleOwner?.onDestroy()
        composeView = null
        tapIndicatorView = null
        lifecycleOwner = null
        super.onDestroy()
    }

    private fun clampExpandedWidth(px: Int): Int {
        val dm = resources.displayMetrics
        val minW = (244 * dm.density).roundToInt()
        val maxW = (dm.widthPixels - (16 * dm.density).roundToInt()).coerceAtLeast(minW)
        return px.coerceIn(minW, maxW)
    }

    private fun clampExpandedHeight(px: Int): Int {
        val dm = resources.displayMetrics
        val minH = (224 * dm.density).roundToInt()
        val maxH = (dm.heightPixels * 0.84f).roundToInt().coerceAtLeast(minH)
        return px.coerceIn(minH, maxH)
    }

    private fun clampExpandedPosition() {
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - expandedWidthPx - (8 * dm.density).roundToInt()).coerceAtLeast(8)
        val minY = (34 * dm.density).roundToInt()
        val maxY = (dm.heightPixels - (140 * dm.density).roundToInt()).coerceAtLeast(minY)
        expandedX = expandedX.coerceIn((8 * dm.density).roundToInt(), maxX)
        expandedY = expandedY.coerceIn(minY, maxY)
    }

    private fun persistExpandedSize() {
        val d = resources.displayMetrics.density
        AppContainer.settings.setMiniSizeDp(
            (expandedWidthPx / d).roundToInt(),
            (expandedHeightPx / d).roundToInt(),
        )
    }

    private fun setExpandedSizeDp(widthDp: Int, heightDp: Int) {
        val dm = resources.displayMetrics
        expandedWidthPx = clampExpandedWidth((widthDp * dm.density).roundToInt())
        expandedHeightPx = clampExpandedHeight((heightDp * dm.density).roundToInt())
        expandedX = ((dm.widthPixels - expandedWidthPx) / 2).coerceAtLeast((8 * dm.density).roundToInt())
        clampExpandedPosition()
        persistExpandedSize()
        if (_isExpanded.value && AppBus.activeAutomationTool.value == null) {
            updateWindowParamsForMode(OverlayMode.EXPANDED)
        }
    }

    private fun cycleExpandedSizePreset() {
        val dm = resources.displayMetrics
        val curWdp = (expandedWidthPx / dm.density).roundToInt()
        val curHdp = (expandedHeightPx / dm.density).roundToInt()
        val screenWdp = (dm.widthPixels / dm.density).roundToInt()
        val screenHdp = (dm.heightPixels / dm.density).roundToInt()
        val largeHdp = (screenHdp * 0.72f).roundToInt().coerceAtLeast(560)
        when {
            curWdp < 295 || curHdp < 330 -> setExpandedSizeDp((screenWdp - 24).coerceAtMost(344), 450) // Compact -> Medium
            curHdp < 530 -> setExpandedSizeDp(screenWdp - 14, largeHdp) // Medium -> Large
            else -> setExpandedSizeDp(266, 290) // Large -> Compact
        }
    }

    private fun dragExpandedWindow(dx: Int, dy: Int) {
        val view = composeView ?: return
        expandedX += dx
        expandedY += dy
        clampExpandedPosition()
        overlayParams.x = expandedX
        overlayParams.y = expandedY
        try {
            windowManager.updateViewLayout(view, overlayParams)
        } catch (_: Exception) {
        }
    }

    private fun resizeExpandedWindow(dw: Int, dh: Int) {
        val view = composeView ?: return
        expandedWidthPx = clampExpandedWidth(expandedWidthPx + dw)
        expandedHeightPx = clampExpandedHeight(expandedHeightPx + dh)
        clampExpandedPosition()
        overlayParams.width = expandedWidthPx
        overlayParams.height = expandedHeightPx
        overlayParams.x = expandedX
        overlayParams.y = expandedY
        try {
            windowManager.updateViewLayout(view, overlayParams)
        } catch (_: Exception) {
        }
    }

    private fun createOverlayNotificationChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            OVERLAY_CHANNEL_ID,
            "Agy Mobile Floating Overlay",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps the Agy Mobile floating orb and resizable mini window active"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun ensureForeground() {
        val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(
            this,
            OVERLAY_NOTIFICATION_ID,
            buildOverlayNotification(),
            fgType
        )
    }

    private fun buildOverlayNotification(): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, OVERLAY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Agy Mobile Mini")
            .setContentText("Floating assistant overlay is active")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(contentPi)
            .build()
    }

    private fun setupTapIndicatorOverlay() {
        val indicator = TapIndicatorView(this)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        windowManager.addView(indicator, params)
        tapIndicatorView = indicator
    }

    private fun openFullAppAndPanel(panelId: String? = null) {
        _isExpanded.value = false
        updateWindowParamsForMode(OverlayMode.ORB)
        if (!panelId.isNullOrBlank()) {
            AppBus.requestOpenPanel(panelId)
        }
        val launch = Intent(this@FloatingOverlayService, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(launch)
    }

    private fun setupMainComposeOverlay() {
        val owner = OverlayLifecycleOwner().also { it.onCreate() }
        lifecycleOwner = owner

        overlayParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = savedCompactX
            y = savedCompactY
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        val view = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)

            setContent {
                AgyPhoneTheme {
                    OverlayRootContent(
                        isExpandedState = _isExpanded,
                        onExpandChange = { expand ->
                            _isExpanded.value = expand
                            val activeTool = AppBus.activeAutomationTool.value
                            val mode = when {
                                activeTool != null -> OverlayMode.AUTOMATION_PILL
                                expand -> OverlayMode.EXPANDED
                                else -> OverlayMode.ORB
                            }
                            updateWindowParamsForMode(mode)
                        },
                        onDragCompact = { dx, dy -> dragCompactOverlay(dx, dy) },
                        onDragExpanded = { dx, dy -> dragExpandedWindow(dx, dy) },
                        onResizeExpanded = { dw, dh -> resizeExpandedWindow(dw, dh) },
                        onResizeEnd = { persistExpandedSize() },
                        onCyclePreset = { cycleExpandedSizePreset() },
                        onOpenFullApp = { panel -> openFullAppAndPanel(panel) },
                    )
                }
            }
        }

        windowManager.addView(view, overlayParams)
        composeView = view
    }

    private fun observeAppBus() {
        serviceScope.launch {
            AppBus.hideOverlayForCapture.collect { hidden ->
                val vis = if (hidden) View.INVISIBLE else View.VISIBLE
                composeView?.visibility = vis
                tapIndicatorView?.visibility = vis
            }
        }

        serviceScope.launch {
            AppBus.tapEvents.collect { event ->
                tapIndicatorView?.showTap(event.x, event.y)
            }
        }

        serviceScope.launch {
            AppBus.openOverlayEvents.collect { open ->
                _isExpanded.value = open
                val mode = when {
                    AppBus.activeAutomationTool.value != null -> OverlayMode.AUTOMATION_PILL
                    open -> OverlayMode.EXPANDED
                    else -> OverlayMode.ORB
                }
                updateWindowParamsForMode(mode)
            }
        }

        serviceScope.launch {
            AppBus.activeAutomationTool.collect { toolName ->
                if (toolName != null) {
                    _isExpanded.value = false
                    updateWindowParamsForMode(OverlayMode.AUTOMATION_PILL)
                } else {
                    val mode = if (_isExpanded.value) OverlayMode.EXPANDED else OverlayMode.ORB
                    updateWindowParamsForMode(mode)
                }
            }
        }
    }

    private fun dragCompactOverlay(dx: Int, dy: Int) {
        val view = composeView ?: return
        val dm = resources.displayMetrics
        val maxX = (dm.widthPixels - (56 * dm.density).roundToInt()).coerceAtLeast(0)
        val maxY = (dm.heightPixels - (64 * dm.density).roundToInt()).coerceAtLeast(0)
        savedCompactX = (savedCompactX + dx).coerceIn(0, maxX)
        savedCompactY = (savedCompactY + dy).coerceIn(0, maxY)
        overlayParams.x = savedCompactX
        overlayParams.y = savedCompactY
        try {
            windowManager.updateViewLayout(view, overlayParams)
        } catch (_: Exception) {
        }
    }

    private fun updateWindowParamsForMode(mode: OverlayMode) {
        val view = composeView ?: return
        when (mode) {
            OverlayMode.ORB, OverlayMode.AUTOMATION_PILL -> {
                overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                overlayParams.gravity = Gravity.TOP or Gravity.START
                overlayParams.x = savedCompactX
                overlayParams.y = savedCompactY
                overlayParams.width = WindowManager.LayoutParams.WRAP_CONTENT
                overlayParams.height = WindowManager.LayoutParams.WRAP_CONTENT
            }

            OverlayMode.EXPANDED -> {
                clampExpandedPosition()
                overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                overlayParams.gravity = Gravity.TOP or Gravity.START
                overlayParams.x = expandedX
                overlayParams.y = expandedY
                overlayParams.width = expandedWidthPx
                overlayParams.height = expandedHeightPx
            }
        }
        try {
            windowManager.updateViewLayout(view, overlayParams)
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val OVERLAY_CHANNEL_ID = "agy_phone_overlay_service"
        private const val OVERLAY_NOTIFICATION_ID = 4102
        private const val EXTRA_EXPAND = "extra_expand"
        private const val EXTRA_START_VOICE = "extra_start_voice"
        private const val EXTRA_WIDTH_DP = "extra_width_dp"
        private const val EXTRA_HEIGHT_DP = "extra_height_dp"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context, expand: Boolean = false, startVoice: Boolean = false) {
            if (!Settings.canDrawOverlays(context)) return
            val intent = Intent(context, FloatingOverlayService::class.java).apply {
                putExtra(EXTRA_EXPAND, expand)
                putExtra(EXTRA_START_VOICE, startVoice)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOverlayService::class.java))
        }
    }
}

@Composable
private fun OverlayRootContent(
    isExpandedState: StateFlow<Boolean>,
    onExpandChange: (Boolean) -> Unit,
    onDragCompact: (Int, Int) -> Unit,
    onDragExpanded: (Int, Int) -> Unit,
    onResizeExpanded: (Int, Int) -> Unit,
    onResizeEnd: () -> Unit,
    onCyclePreset: () -> Unit,
    onOpenFullApp: (String?) -> Unit,
) {
    val activeAutomationTool by AppBus.activeAutomationTool.collectAsState()
    val isExpanded by isExpandedState.collectAsState()
    val voiceState by VoiceLoopManager.state.collectAsState()
    val isBusy by AppContainer.bridgeClient.isBusy.collectAsState()

    val mode = when {
        activeAutomationTool != null -> OverlayMode.AUTOMATION_PILL
        isExpanded -> OverlayMode.EXPANDED
        else -> OverlayMode.ORB
    }

    when (mode) {
        OverlayMode.ORB -> LauncherOrb(
            isActive = isBusy || voiceState != VoiceLoopState.IDLE,
            voiceState = voiceState,
            onTap = { onExpandChange(true) },
            onDrag = onDragCompact
        )

        OverlayMode.AUTOMATION_PILL -> AutomationStatusPill(
            toolName = activeAutomationTool ?: "Automating…",
            onStop = {
                AppBus.stopRequested.tryEmit(Unit)
                AppContainer.bridgeClient.stopCurrentTurn()
                VoiceLoopManager.stopAll()
            },
            onDrag = onDragCompact
        )

        OverlayMode.EXPANDED -> ResizableAntigravityMiniWindow(
            onCollapse = { onExpandChange(false) },
            onDragWindow = onDragExpanded,
            onResizeWindow = onResizeExpanded,
            onResizeEnd = onResizeEnd,
            onCyclePreset = onCyclePreset,
            onOpenFullApp = onOpenFullApp,
        )
    }
}

@Composable
private fun LauncherOrb(
    isActive: Boolean,
    voiceState: VoiceLoopState,
    onTap: () -> Unit,
    onDrag: (Int, Int) -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "orbPulse")
    val pulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (isActive) 1.09f else 1.02f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(6.dp)
            .size(56.dp)
            .scale(pulse)
            .clip(CircleShape)
            .background(Color(0xF5111015))
            .border(
                width = 1.dp,
                color = if (isActive) ElectricCyan else Color(0xFF2C2B36),
                shape = CircleShape
            )
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                }
            }
            .clickable(onClick = onTap)
    ) {
        if (voiceState == VoiceLoopState.LISTENING || voiceState == VoiceLoopState.SPEAKING) {
            Icon(
                imageVector = if (voiceState == VoiceLoopState.LISTENING) Icons.Rounded.Mic else Icons.Rounded.GraphicEq,
                contentDescription = "Open Agy Mobile Mini",
                tint = ElectricCyan,
                modifier = Modifier.size(25.dp)
            )
        } else {
            Image(
                painter = painterResource(R.drawable.ic_antigravity_mark),
                contentDescription = "Open Agy Mobile Mini",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun AutomationStatusPill(
    toolName: String,
    onStop: () -> Unit,
    onDrag: (Int, Int) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = Color(0xF4111015),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.65f)),
        shadowElevation = 10.dp,
        modifier = Modifier
            .padding(6.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    onDrag(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                }
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                color = ElectricCyan,
                strokeWidth = 2.dp
            )
            Text(
                text = toolName.replace('_', ' '),
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp)
            )
            Button(
                onClick = onStop,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = EmergencyRed, contentColor = Color.White),
                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 4.dp),
                modifier = Modifier.height(28.dp)
            ) {
                Icon(Icons.Rounded.Stop, "Emergency Stop", modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("STOP", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ResizableAntigravityMiniWindow(
    onCollapse: () -> Unit,
    onDragWindow: (Int, Int) -> Unit,
    onResizeWindow: (Int, Int) -> Unit,
    onResizeEnd: () -> Unit,
    onCyclePreset: () -> Unit,
    onOpenFullApp: (String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
    val customizations by bridge.customizations.collectAsState()
    val btwResult by bridge.btwResult.collectAsState()
    val isBtwLoading by bridge.isBtwLoading.collectAsState()
    val pendingUserQuestion by AppBus.pendingUserQuestion.collectAsState()
    val inlineArtifacts by AppBus.inlineArtifacts.collectAsState()

    val voiceState by VoiceLoopManager.state.collectAsState()
    val handsFree by VoiceLoopManager.handsFreeEnabled.collectAsState()
    val amplitude by VoiceLoopManager.amplitude.collectAsState()
    val liveTranscript by VoiceLoopManager.liveTranscript.collectAsState()
    val dictationSessionId by VoiceLoopManager.dictationSessionId.collectAsState()

    var inputText by remember { mutableStateOf("") }
    var dictationBaseText by remember { mutableStateOf("") }
    var quotedText by remember { mutableStateOf<String?>(null) }
    var previewImage by remember { mutableStateOf<InlineImageSpec?>(null) }
    var previewCodeFile by remember { mutableStateOf<CodeEditInspection?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(dictationSessionId) {
        if (dictationSessionId > 0) dictationBaseText = inputText.trim()
    }
    LaunchedEffect(liveTranscript, dictationSessionId) {
        if (dictationSessionId > 0 && liveTranscript.isNotBlank()) {
            inputText = if (dictationBaseText.isBlank()) liveTranscript else "$dictationBaseText $liveTranscript"
        }
    }
    var mentionSuggestions by remember { mutableStateOf<List<MentionSuggestion>>(emptyList()) }
    var modelMenuExpanded by remember { mutableStateOf(false) }
    var effortMenuExpanded by remember { mutableStateOf(false) }
    var permissionMenuExpanded by remember { mutableStateOf(false) }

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

    val activeSlashQuery = remember(inputText) { SlashCommandCatalog.extractActiveSlashQuery(inputText) }
    val slashSuggestions = remember(activeSlashQuery, customizations.skills) {
        if (activeSlashQuery != null) SlashCommandCatalog.filterCommands(activeSlashQuery, customizations.skills)
        else emptyList()
    }
    val activeMentionQuery = remember(inputText) { SlashCommandCatalog.extractActiveMentionQuery(inputText) }
    LaunchedEffect(activeMentionQuery) {
        mentionSuggestions = if (activeMentionQuery != null) bridge.fetchMentions(activeMentionQuery) else emptyList()
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(2400L)
            statusBanner = null
        }
    }

    fun flashToast(msg: String) {
        statusBanner = msg
    }

    fun dispatchMiniCommand(rawInput: String, steerMode: Boolean = false) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return

        val firstSpace = trimmed.indexOf(' ')
        val cmdToken = (if (firstSpace < 0) trimmed else trimmed.substring(0, firstSpace)).lowercase(Locale.ROOT)
        val cmdArgs = if (firstSpace < 0) "" else trimmed.substring(firstSpace + 1).trim()
        val isChained = cmdArgs.startsWith("/") && !trimmed.lowercase(Locale.ROOT).startsWith("/swarm board")

        if (trimmed.startsWith("/") && !isChained) {
            when (cmdToken) {
                "/new", "/clear" -> {
                    bridge.createConversation()
                    AppBus.clearInlineArtifacts()
                    inputText = ""
                    flashToast("Started new chat")
                    return
                }
                "/compact" -> {
                    inputText = ""
                    scope.launch {
                        bridge.compactCurrentConversation()
                            .onSuccess { flashToast(it) }
                            .onFailure { flashToast(it.message ?: "Compact failed") }
                    }
                    return
                }
                "/fork", "/branch" -> {
                    val cid = currentConversationId ?: return
                    inputText = ""
                    scope.launch {
                        bridge.forkConversation(cid, cmdArgs.ifBlank { null })
                            .onSuccess { flashToast("Forked '${it.title}'") }
                            .onFailure { flashToast(it.message ?: "Fork failed") }
                    }
                    return
                }
                "/rewind", "/undo" -> {
                    val cid = currentConversationId ?: return
                    val cnt = cmdArgs.toIntOrNull()?.coerceIn(1, 20) ?: 2
                    inputText = ""
                    scope.launch {
                        bridge.rewindConversation(cid, cnt).onSuccess { flashToast("Rewound $cnt msg(s)") }
                    }
                    return
                }
                "/rename" -> {
                    val cid = currentConversationId ?: return
                    inputText = ""
                    if (cmdArgs.isNotBlank()) {
                        scope.launch { bridge.renameConversation(cid, cmdArgs).onSuccess { flashToast("Renamed") } }
                    }
                    return
                }
                "/copy" -> {
                    inputText = ""
                    val target = if (cmdArgs.equals("btw", ignoreCase = true)) btwResult?.answer
                    else messages.lastOrNull { it.role == "assistant" }?.text
                    if (!target.isNullOrBlank()) {
                        copyMessageText(context, target)
                        flashToast("Copied")
                    }
                    return
                }
                "/btw" -> {
                    inputText = ""
                    if (cmdArgs.isBlank()) {
                        flashToast("Usage: /btw <question>")
                    } else {
                        scope.launch { bridge.askBtw(cmdArgs).onFailure { flashToast(it.message ?: "/btw failed") } }
                    }
                    return
                }
                "/theme" -> {
                    inputText = ""
                    if (cmdArgs.isNotBlank()) {
                        settings.setThemePreset(cmdArgs)
                        flashToast("Theme: $cmdArgs")
                    } else {
                        onOpenFullApp("theme")
                    }
                    return
                }
                "/permissions" -> {
                    inputText = ""
                    if (cmdArgs.lowercase(Locale.ROOT) in listOf("turbo", "auto", "accept-edits", "plan")) {
                        bridge.setPermissionMode(cmdArgs.lowercase(Locale.ROOT))
                        flashToast("Mode: ${permissionLabelFor(cmdArgs, short = false)}")
                    } else {
                        permissionMenuExpanded = true
                    }
                    return
                }
                "/effort" -> {
                    inputText = ""
                    val fam = currentFamily
                    if (cmdArgs.isNotBlank() && fam != null) {
                        val m = fam.variants.firstOrNull { it.effort.equals(cmdArgs, ignoreCase = true) }
                        if (m != null) {
                            settings.setSelectedModel(m.id)
                            bridge.setModel(m.id)
                            flashToast("Effort: ${m.effort}")
                        } else {
                            effortMenuExpanded = true
                        }
                    } else {
                        effortMenuExpanded = true
                    }
                    return
                }
                "/model" -> {
                    inputText = ""
                    if (cmdArgs.isNotBlank()) {
                        val m = models.firstOrNull {
                            it.id.contains(cmdArgs, ignoreCase = true) || it.label.contains(cmdArgs, ignoreCase = true)
                        }
                        if (m != null) {
                            settings.setSelectedModel(m.id)
                            bridge.setModel(m.id)
                            flashToast("Model: ${m.label}")
                        } else {
                            modelMenuExpanded = true
                        }
                    } else {
                        modelMenuExpanded = true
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
                    flashToast("Thinking: ${if (next) "ON" else "OFF"}")
                    return
                }
                "/voice", "/record" -> {
                    inputText = ""
                    if (cmdArgs.equals("live", ignoreCase = true)) VoiceLoopManager.toggleHandsFree()
                    else VoiceLoopManager.onMicButtonTap()
                    return
                }
                "/diff" -> { inputText = ""; onOpenFullApp("diff"); return }
                "/artifact" -> { inputText = ""; onOpenFullApp("artifact"); return }
                "/projects", "/add-dir" -> { inputText = ""; onOpenFullApp("projects"); return }
                "/plugin", "/plugins" -> { inputText = ""; onOpenFullApp("plugins"); return }
                "/mcp", "/agents" -> { inputText = ""; onOpenFullApp("mcp"); return }
                "/automation" -> { inputText = ""; onOpenFullApp("automations"); return }
                "/terminal" -> { inputText = ""; onOpenFullApp("terminal"); return }
                "/remote-control" -> { inputText = ""; onOpenFullApp("remote"); return }
                "/help", "/changelog" -> { inputText = ""; onOpenFullApp("help"); return }
                "/context", "/usage", "/quota", "/credits" -> { inputText = ""; onOpenFullApp("usage"); return }
                "/browser" -> {
                    if (cmdArgs.isBlank() ||
                        cmdArgs.startsWith("http://", ignoreCase = true) ||
                        cmdArgs.startsWith("https://", ignoreCase = true) ||
                        cmdArgs.startsWith("localhost", ignoreCase = true) ||
                        (!cmdArgs.contains(' ') && cmdArgs.contains('.'))
                    ) {
                        inputText = ""
                        if (cmdArgs.isNotBlank()) AppContainer.inAppBrowser.navigateUser(cmdArgs)
                        onOpenFullApp("browser")
                        return
                    }
                }
                "/swarm" -> {
                    if (cmdArgs.isBlank() || cmdArgs.equals("board", ignoreCase = true)) {
                        inputText = ""
                        onOpenFullApp("swarm")
                        return
                    }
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
            bridge.steer(finalPrompt, voiceMode = false)
        } else {
            bridge.sendMessage(finalPrompt, voiceMode = false)
        }
        inputText = ""
        quotedText = null
    }

    val listState = rememberLazyListState()
    var listViewportHeightPx by remember { mutableIntStateOf(0) }
    val imeBottomPx = WindowInsets.ime.getBottom(LocalDensity.current)
    val isImeVisible = imeBottomPx > 0
    val recentMessages = remember(messages) { messages.takeLast(24) }
    val totalListItems = recentMessages.size +
        inlineArtifacts.size +
        (if (pendingUserQuestion != null) 1 else 0) +
        1 // __bottom_anchor__

    fun snapToBottom() {
        if (recentMessages.isEmpty() && inlineArtifacts.isEmpty() && pendingUserQuestion == null) return
        scope.launch {
            runCatching { listState.scrollToItem((totalListItems - 1).coerceAtLeast(0)) }
        }
    }

    LaunchedEffect(
        recentMessages.size,
        recentMessages.lastOrNull()?.text?.length,
        recentMessages.lastOrNull()?.tools?.size,
        inlineArtifacts.size,
        pendingUserQuestion?.id,
        listViewportHeightPx,
        imeBottomPx,
        inputText,
    ) {
        if (recentMessages.isNotEmpty() || inlineArtifacts.isNotEmpty() || pendingUserQuestion != null) {
            listState.scrollToItem((totalListItems - 1).coerceAtLeast(0))
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(4.dp)
    ) {
        val tier = when {
            maxWidth < 295.dp || maxHeight < 330.dp -> MiniSizeTier.COMPACT
            maxWidth >= 320.dp && maxHeight >= 530.dp -> MiniSizeTier.LARGE
            else -> MiniSizeTier.MEDIUM
        }
        val showSnow = snowEnabled && tier != MiniSizeTier.COMPACT && !isImeVisible

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(0.9.dp, Color(0xFF282732)),
            shadowElevation = 18.dp,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Draggable Antigravity Mini Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    onDragWindow(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                                }
                            }
                            .padding(
                                horizontal = if (tier == MiniSizeTier.COMPACT) 8.dp else 10.dp,
                                vertical = if (tier == MiniSizeTier.COMPACT) 6.dp else 8.dp,
                            )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DragIndicator,
                            contentDescription = "Drag mini window",
                            tint = TextMuted.copy(alpha = 0.65f),
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Image(
                            painter = painterResource(R.drawable.ic_antigravity_mark),
                            contentDescription = "Agy Mobile",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        val dotColor = when (connectionState) {
                            ConnectionState.CONNECTED -> StatusGreen
                            ConnectionState.CONNECTING -> StatusAmber
                            ConnectionState.DISCONNECTED -> EmergencyRed
                        }
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = chatTitle,
                            color = TextPrimary,
                            fontSize = if (tier == MiniSizeTier.COMPACT) 12.sp else 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        if (tier != MiniSizeTier.COMPACT) {
                            MiniHeaderIconBtn(
                                icon = Icons.Rounded.HeadsetMic,
                                desc = "Hands-free voice",
                                tint = if (handsFree) VividViolet else TextSecondary,
                                activeBg = if (handsFree) VividVioletContainer else Color.Transparent,
                                onClick = { VoiceLoopManager.toggleHandsFree() },
                            )
                        }
                        MiniHeaderIconBtn(
                            icon = Icons.Rounded.AspectRatio,
                            desc = "Resize preset",
                            tint = TextSecondary,
                            onClick = onCyclePreset,
                        )
                        MiniHeaderIconBtn(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            desc = "Open full app",
                            tint = TextSecondary,
                            onClick = { onOpenFullApp(null) },
                        )
                        MiniHeaderIconBtn(
                            icon = Icons.Rounded.Close,
                            desc = "Collapse overlay",
                            tint = TextSecondary,
                            onClick = onCollapse,
                        )
                    }

                    HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF1D1C24))

                    // Large-tier Antigravity quick-surface ribbon
                    if (tier == MiniSizeTier.LARGE) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.7f))
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            MiniQuickChip(Icons.Rounded.Add, "New", ElectricCyan) {
                                bridge.createConversation()
                                AppBus.clearInlineArtifacts()
                                flashToast("New chat")
                            }
                            MiniQuickChip(Icons.Rounded.Folder, "Files", StatusAmber) { onOpenFullApp("projects") }
                            MiniQuickChip(Icons.Rounded.RateReview, "Diff", StatusGreen) { onOpenFullApp("diff") }
                            MiniQuickChip(Icons.Rounded.Language, "Browser", ElectricCyan) { onOpenFullApp("browser") }
                            MiniQuickChip(Icons.Rounded.Terminal, "Terminal", TextSecondary) { onOpenFullApp("terminal") }
                            MiniQuickChip(Icons.Rounded.Extension, "Plugins", VividViolet) { onOpenFullApp("plugins") }
                            MiniQuickChip(Icons.Rounded.Schedule, "Auto", BrandBlue) { onOpenFullApp("automations") }
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF1D1C24))
                    }

                    // Transient feedback toast inside mini window
                    AnimatedVisibility(visible = statusBanner != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ElectricCyanContainer)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = statusBanner.orEmpty(),
                                color = ElectricCyan,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    // Chat messages area (same rendering as full app, responsive to window size!)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    ) {
                        if (recentMessages.isEmpty() && inlineArtifacts.isEmpty() && pendingUserQuestion == null) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                            ) {
                                Image(
                                    painter = painterResource(R.drawable.ic_antigravity_mark),
                                    contentDescription = null,
                                    modifier = Modifier.size(if (tier == MiniSizeTier.COMPACT) 28.dp else 36.dp),
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Ask anything, type / or @…",
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                )
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                contentPadding = PaddingValues(
                                    horizontal = if (tier == MiniSizeTier.COMPACT) 10.dp else 12.dp,
                                    vertical = 10.dp,
                                ),
                                verticalArrangement = Arrangement.spacedBy(if (tier == MiniSizeTier.COMPACT) 10.dp else 14.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onSizeChanged { sz ->
                                        if (sz.height != listViewportHeightPx) listViewportHeightPx = sz.height
                                    }
                            ) {
                                items(recentMessages, key = { it.id }) { msg ->
                                    MiniAntigravityMessageItem(
                                        message = msg,
                                        tier = tier,
                                        turnStartedAtMs = turnStartedAtMs,
                                        showThinking = showThinking,
                                        bridge = bridge,
                                        onImageClick = { spec -> previewImage = spec },
                                        onFileInspect = { insp -> previewCodeFile = insp },
                                        onImageLoaded = { snapToBottom() },
                                        onOpenDiffReview = { onOpenFullApp("diff") },
                                        onQuote = { quotedText = msg.text.take(300) },
                                        onCopy = {
                                            copyMessageText(context, msg.text)
                                            flashToast("Copied")
                                        },
                                        onSpeak = { VoiceLoopManager.speakText(msg.text) },
                                    )
                                }

                                items(inlineArtifacts, key = { "mini-art-${it.id}" }) { art ->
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
                                    item(key = "mini-pq-${pq.id}") {
                                        InlineAskQuestionCard(
                                            pending = pq,
                                            onSubmit = { ans -> AppBus.submitUserQuestionAnswer(ans) },
                                            onDismiss = { AppBus.cancelUserQuestion("User skipped question.") },
                                        )
                                    }
                                }

                                item(key = "__bottom_anchor__") {
                                    Spacer(Modifier.height(if (showSnow) 28.dp else 2.dp))
                                }
                            }
                        }

                        if (showSnow) {
                            FallingSnowLayer(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(if (tier == MiniSizeTier.LARGE) 64.dp else 44.dp)
                            )
                        }

                        // Floating `/` Slash Command & `@` Mention Popups overlay inside chat area so composer NEVER squishes!
                        if (slashSuggestions.isNotEmpty()) {
                            SlashCommandPopup(
                                commands = slashSuggestions,
                                onSelect = { spec ->
                                    val q = activeSlashQuery ?: "/"
                                    val prefix = inputText.removeSuffix(q)
                                    if (spec.isLocalUiAction && !spec.takesArgs && prefix.isBlank()) {
                                        dispatchMiniCommand(spec.command)
                                    } else {
                                        inputText = prefix + spec.command + " "
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .heightIn(max = if (tier == MiniSizeTier.COMPACT) 110.dp else 180.dp),
                            )
                        } else if (mentionSuggestions.isNotEmpty()) {
                            MentionPopup(
                                suggestions = mentionSuggestions,
                                onSelect = { item ->
                                    val q = activeMentionQuery ?: ""
                                    inputText = inputText.removeSuffix("@$q") + item.insertText + " "
                                },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .heightIn(max = if (tier == MiniSizeTier.COMPACT) 110.dp else 170.dp),
                            )
                        }
                    }

                    // Live /btw answer banner
                    BtwAnswerBanner(
                        result = btwResult,
                        isLoading = isBtwLoading,
                        onCopy = {
                            btwResult?.answer?.let {
                                copyMessageText(context, it)
                                flashToast("Copied /btw")
                            }
                        },
                        onDismiss = { bridge.dismissBtw() },
                    )

                    // Live voice bar
                    if (voiceState != VoiceLoopState.IDLE || handsFree) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceDark)
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = ElectricCyan, modifier = Modifier.size(14.dp))
                            Text(
                                text = when (voiceState) {
                                    VoiceLoopState.LISTENING -> "Listening…"
                                    VoiceLoopState.TRANSCRIBING -> "Transcribing…"
                                    VoiceLoopState.THINKING -> "Thinking…"
                                    VoiceLoopState.SPEAKING -> "Speaking…"
                                    VoiceLoopState.IDLE -> "Hands-free ready"
                                },
                                color = ElectricCyan,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                listOf(0.5f, 0.9f, 1.0f, 0.7f, 0.4f).forEach { f ->
                                    Box(
                                        modifier = Modifier
                                            .width(2.5.dp)
                                            .height((4f + 12f * (amplitude * f).coerceIn(0f, 1f)).dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(ElectricCyan)
                                    )
                                }
                            }
                        }
                    }

                    // Responsive Antigravity Composer + Snowdrift Cap
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = 8.dp,
                                end = 16.dp, // keeps bottom-right resize grip comfortably clear
                                bottom = 8.dp,
                            )
                    ) {
                        quotedText?.let { q ->
                            QuotePreviewChip(quotedText = q, onClear = { quotedText = null })
                        }

                        if (showSnow) {
                            SnowDriftCap(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp)
                                    .height(6.dp)
                            )
                        }

                        val canSend = inputText.isNotBlank()
                        val isListening = voiceState == VoiceLoopState.LISTENING

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(15.dp),
                            border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (tier == MiniSizeTier.COMPACT) {
                                // Compact tier: streamlined single-row composer for maximum chat room
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 9.dp, vertical = 6.dp),
                                ) {
                                    BasicTextField(
                                        value = inputText,
                                        onValueChange = { inputText = it },
                                        textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp),
                                        cursorBrush = SolidColor(ElectricCyan),
                                        maxLines = 2,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(
                                            onSend = { dispatchMiniCommand(inputText, steerMode = isBusy) }
                                        ),
                                        decorationBox = { inner ->
                                            if (inputText.isEmpty()) {
                                                Text(
                                                    if (isBusy) "Steer…" else "Ask or /…",
                                                    color = TextMuted,
                                                    fontSize = 13.sp,
                                                )
                                            }
                                            inner()
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                    MiniSendMicControls(
                                        isBusy = isBusy,
                                        canSend = canSend,
                                        isListening = isListening,
                                        onMic = { VoiceLoopManager.onMicButtonTap() },
                                        onSend = { dispatchMiniCommand(inputText, steerMode = false) },
                                        onSteer = { dispatchMiniCommand(inputText, steerMode = true) },
                                        onStop = {
                                            AppBus.stopRequested.tryEmit(Unit)
                                            bridge.stopCurrentTurn()
                                            VoiceLoopManager.stopAll()
                                        },
                                    )
                                }
                            } else {
                                // Medium & Large tiers: full 2-row Desktop Antigravity composer!
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 9.dp, end = 7.dp, top = 8.dp, bottom = 6.dp),
                                ) {
                                    BasicTextField(
                                        value = inputText,
                                        onValueChange = { inputText = it },
                                        textStyle = TextStyle(color = TextPrimary, fontSize = 13.5.sp, lineHeight = 19.sp),
                                        cursorBrush = SolidColor(ElectricCyan),
                                        maxLines = 3,
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                        keyboardActions = KeyboardActions(
                                            onSend = { dispatchMiniCommand(inputText, steerMode = isBusy) }
                                        ),
                                        decorationBox = { inner ->
                                            Box(Modifier.fillMaxWidth().padding(horizontal = 3.dp, vertical = 1.dp)) {
                                                if (inputText.isEmpty()) {
                                                    Text(
                                                        if (isBusy) "Steer active turn…" else "Ask anything, type / or @…",
                                                        color = TextMuted,
                                                        fontSize = 13.5.sp,
                                                    )
                                                }
                                                inner()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    Spacer(Modifier.height(7.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        // Left: +, Model, Effort
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .clickable { onOpenFullApp("attach") }
                                            ) {
                                                Icon(Icons.Rounded.Add, "Attach", tint = TextSecondary, modifier = Modifier.size(16.dp))
                                            }
                                            Box(modifier = Modifier.weight(1f, fill = false)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable { modelMenuExpanded = true }
                                                        .padding(horizontal = 3.dp, vertical = 3.dp),
                                                ) {
                                                    Text(
                                                        text = currentFamily?.baseName ?: "Model",
                                                        color = TextSecondary,
                                                        fontSize = 11.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false),
                                                    )
                                                    Icon(Icons.Rounded.KeyboardArrowDown, null, tint = TextMuted, modifier = Modifier.size(12.dp))
                                                }
                                                ModelFamilyDropdown(
                                                    expanded = modelMenuExpanded,
                                                    families = modelFamilies,
                                                    selectedBaseName = currentFamily?.baseName,
                                                    onDismiss = { modelMenuExpanded = false },
                                                    onSelectFamily = { fam ->
                                                        val v = pickPreferredVariant(fam, currentVariant?.effort.orEmpty())
                                                        settings.setSelectedModel(v.id)
                                                        bridge.setModel(v.id)
                                                        modelMenuExpanded = false
                                                    },
                                                )
                                            }
                                            if (currentFamily != null && currentFamily.variants.size > 1 && currentVariant != null) {
                                                Box {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(5.dp))
                                                            .background(Color(0xFF21202A))
                                                            .clickable { effortMenuExpanded = true }
                                                            .padding(start = 4.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
                                                    ) {
                                                        Text(
                                                            currentVariant.effort.ifBlank { "Std" },
                                                            color = ElectricCyan,
                                                            fontSize = 9.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                        )
                                                        Icon(Icons.Rounded.KeyboardArrowDown, null, tint = ElectricCyan, modifier = Modifier.size(11.dp))
                                                    }
                                                    EffortPickerDropdown(
                                                        expanded = effortMenuExpanded,
                                                        family = currentFamily,
                                                        selectedModelId = selectedModelId,
                                                        onDismiss = { effortMenuExpanded = false },
                                                        onSelectVariant = { v ->
                                                            settings.setSelectedModel(v.id)
                                                            bridge.setModel(v.id)
                                                            effortMenuExpanded = false
                                                        },
                                                    )
                                                }
                                            }
                                        }

                                        // Right: Permissions, Context Ring, Mic, Send
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Box {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable { permissionMenuExpanded = true }
                                                        .padding(horizontal = 3.dp, vertical = 3.dp),
                                                ) {
                                                    Icon(Icons.Outlined.Shield, "Permissions", tint = TextMuted, modifier = Modifier.size(12.dp))
                                                    Text(permissionLabelFor(permissionMode, short = true), color = TextSecondary, fontSize = 10.5.sp)
                                                }
                                                PermissionDropdown(
                                                    expanded = permissionMenuExpanded,
                                                    currentMode = permissionMode,
                                                    onDismiss = { permissionMenuExpanded = false },
                                                    onSelectMode = { m ->
                                                        permissionMenuExpanded = false
                                                        bridge.setPermissionMode(m)
                                                    },
                                                )
                                            }
                                            ContextRingButton(
                                                percent = conversationUsage.contextPercent,
                                                onClick = { onOpenFullApp("usage") },
                                            )
                                            MiniSendMicControls(
                                                isBusy = isBusy,
                                                canSend = canSend,
                                                isListening = isListening,
                                                onMic = { VoiceLoopManager.onMicButtonTap() },
                                                onSend = { dispatchMiniCommand(inputText, steerMode = false) },
                                                onSteer = { dispatchMiniCommand(inputText, steerMode = true) },
                                                onStop = {
                                                    AppBus.stopRequested.tryEmit(Unit)
                                                    bridge.stopCurrentTurn()
                                                    VoiceLoopManager.stopAll()
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Inline Image / Code Diff Preview Pane right inside Mini window when user taps any image or edited file!
                if (previewImage != null || previewCodeFile != null) {
                    Surface(
                        color = Color(0xF809090D),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = previewImage?.caption?.ifBlank { previewImage?.path?.substringAfterLast('/') ?: "Image" }
                                        ?: previewCodeFile?.displayName.orEmpty(),
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (previewCodeFile != null && (previewCodeFile!!.addedLines > 0 || previewCodeFile!!.removedLines > 0)) {
                                    Text("+${previewCodeFile!!.addedLines}", color = StatusGreen, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                                    Spacer(Modifier.width(4.dp))
                                    Text("-${previewCodeFile!!.removedLines}", color = EmergencyRed, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                                    Spacer(Modifier.width(8.dp))
                                }
                                Icon(
                                    Icons.Rounded.Close,
                                    "Close preview",
                                    tint = TextSecondary,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .clickable { previewImage = null; previewCodeFile = null },
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            previewImage?.let { img ->
                                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    RemoteChatImageCard(image = img, bridge = bridge, compact = false, onClick = {})
                                }
                            }
                            previewCodeFile?.let { insp ->
                                val lines = insp.diffLines.ifEmpty {
                                    (insp.fullContent ?: insp.rawOutput).lines()
                                }
                                LazyColumn(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(AmoledBlack)
                                        .padding(8.dp),
                                ) {
                                    items(lines.take(160)) { ln ->
                                        val fg = when {
                                            ln.startsWith("+") -> StatusGreen
                                            ln.startsWith("-") -> EmergencyRed
                                            ln.startsWith("@@") -> ElectricCyan
                                            else -> TextSecondary
                                        }
                                        Text(ln, color = fg, fontSize = 11.sp, fontFamily = FontFamily.Monospace, lineHeight = 15.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom-Right Corner Resize Grip Handle (smooth free-resize in both X & Y!)
                Box(
                    contentAlignment = Alignment.BottomEnd,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(28.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragEnd = onResizeEnd,
                                onDragCancel = onResizeEnd,
                            ) { change, dragAmount ->
                                change.consume()
                                onResizeWindow(dragAmount.x.roundToInt(), dragAmount.y.roundToInt())
                            }
                        }
                        .padding(4.dp)
                ) {
                    Canvas(modifier = Modifier.size(12.dp)) {
                        val c = TextMuted.copy(alpha = 0.75f)
                        val sw = 1.6.dp.toPx()
                        drawLine(c, Offset(size.width * 0.35f, size.height), Offset(size.width, size.height * 0.35f), sw, StrokeCap.Round)
                        drawLine(c, Offset(size.width * 0.72f, size.height), Offset(size.width, size.height * 0.72f), sw, StrokeCap.Round)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniHeaderIconBtn(
    icon: ImageVector,
    desc: String,
    tint: Color,
    activeBg: Color = Color.Transparent,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(activeBg)
            .clickable(onClick = onClick),
    ) {
        Icon(icon, contentDescription = desc, tint = tint, modifier = Modifier.size(15.dp))
    }
}

@Composable
private fun MiniQuickChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Surface(
        color = SurfaceElevated,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(0.6.dp, SurfaceBorder),
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(12.dp))
            Text(label, color = TextSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun MiniSendMicControls(
    isBusy: Boolean,
    canSend: Boolean,
    isListening: Boolean,
    onMic: () -> Unit,
    onSend: () -> Unit,
    onSteer: () -> Unit,
    onStop: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(24.dp)
            .clip(CircleShape)
            .background(if (isListening) ElectricCyan else Color.Transparent)
            .clickable(onClick = onMic),
    ) {
        Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = "Voice input",
            tint = if (isListening) Color(0xFF0A0A0C) else TextSecondary,
            modifier = Modifier.size(14.5.dp),
        )
    }
    if (isBusy) {
        if (canSend) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = VividVioletContainer,
                modifier = Modifier.clickable(onClick = onSteer),
            ) {
                Text(
                    "Steer",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = VividViolet,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(26.dp).clip(CircleShape).clickable(onClick = onStop),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(21.dp).clip(CircleShape).background(EmergencyRed),
            ) {
                Icon(Icons.Rounded.Stop, "Stop turn", tint = Color(0xFF260E0D), modifier = Modifier.size(11.dp))
            }
        }
    } else {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(26.dp).clip(CircleShape).clickable(enabled = canSend, onClick = onSend),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(21.dp).clip(CircleShape).background(if (canSend) BrandBlue else SurfaceHighest),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "Send",
                    tint = if (canSend) Color.White else TextMuted,
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
private fun MiniAntigravityMessageItem(
    message: ChatMessage,
    tier: MiniSizeTier,
    turnStartedAtMs: Long,
    showThinking: Boolean,
    bridge: com.agyphone.assistant.data.BridgeClient,
    onImageClick: (InlineImageSpec) -> Unit,
    onFileInspect: (CodeEditInspection) -> Unit,
    onImageLoaded: () -> Unit,
    onOpenDiffReview: () -> Unit,
    onQuote: () -> Unit,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
) {
    val isUser = message.role == "user"
    val bodyFontSize = if (tier == MiniSizeTier.COMPACT) 12.5.sp else 13.5.sp
    val bodyLineHeight = if (tier == MiniSizeTier.COMPACT) 18.sp else 20.sp

    if (isUser) {
        val imageAtts = message.attachments.filter { it.isImage }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (imageAtts.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    items(imageAtts, key = { it.path }) { att ->
                        val spec = InlineImageSpec(path = att.path, caption = att.name, localUri = att.localUri)
                        RemoteChatImageCard(image = spec, bridge = bridge, compact = true, onClick = {})
                    }
                }
            }
            if (message.text.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(15.dp),
                    color = UserBubbleSurface,
                    border = BorderStroke(0.6.dp, UserBubbleBorder),
                    modifier = Modifier.widthIn(max = if (tier == MiniSizeTier.COMPACT) 200.dp else 270.dp),
                ) {
                    Text(
                        text = message.text,
                        color = TextPrimary,
                        fontSize = bodyFontSize,
                        lineHeight = bodyLineHeight,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    )
                }
            }
        }
        return
    }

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
        toolsExpanded = message.isStreaming
    }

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
    val checklistSteps = remember(message.tools) { extractChecklistSteps(message.tools) }
    val clickableActivities = remember(message.tools) { extractClickableActivities(message.tools) }
    val latestFocus = remember(message.tools) { extractLatestFocus(message.tools) }

    Column(
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (showWorkHeader) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = message.tools.isNotEmpty() || message.isStreaming) {
                        toolsExpanded = !toolsExpanded
                    }
                    .padding(vertical = 1.dp),
            ) {
                if (message.isStreaming && checklistSteps.isEmpty()) {
                    AntigravityDotsSpinner(size = 11.dp)
                }
                val label = when {
                    message.isStreaming -> "Working for ${liveElapsedSecs}s"
                    hasValidDuration -> "Worked for ${formatDuration(message.durationSeconds!!)}"
                    else -> "${clickableActivities.size.coerceAtLeast(message.tools.size)} step${if (message.tools.size == 1) "" else "s"}"
                }
                Text(label, color = TextMuted, fontSize = 11.5.sp)
                if (message.tools.isNotEmpty() || message.isStreaming) {
                    Icon(
                        imageVector = if (toolsExpanded) Icons.Rounded.ExpandMore else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Toggle steps",
                        tint = TextMuted,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }

        if (showThinking && checklistSteps.isNotEmpty()) {
            AntigravityStepsCard(steps = checklistSteps, compact = tier == MiniSizeTier.COMPACT)
        }

        val focusLabel = when {
            !latestFocus.isNullOrBlank() -> latestFocus
            activeTool != null -> humanizeToolStep(activeTool)
            message.isStreaming -> message.thinkingSummary.ifBlank { "Analyzing & planning steps…" }
            clickableActivities.isNotEmpty() -> "${clickableActivities.size} action${if (clickableActivities.size == 1) "" else "s"}"
            else -> "Activity"
        }
        if (showThinking && (clickableActivities.isNotEmpty() || (message.isStreaming && checklistSteps.isEmpty()))) {
            AntigravityActivityStream(
                focusTitle = focusLabel,
                activities = clickableActivities,
                isStreaming = message.isStreaming,
                elapsedSecs = liveElapsedSecs,
                expanded = toolsExpanded,
                compact = tier == MiniSizeTier.COMPACT,
                onToggleExpanded = { toolsExpanded = !toolsExpanded },
                onImageClick = onImageClick,
                onFileInspect = onFileInspect,
            )
        }

        if (parsed.cleanText.isNotBlank()) {
            val rendered = remember(parsed.cleanText) { renderSimpleMarkdown(parsed.cleanText) }
            Text(
                text = rendered,
                color = TextPrimary,
                fontSize = bodyFontSize,
                lineHeight = bodyLineHeight,
            )
        }

        if (parsed.images.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                parsed.images.forEach { imgSpec ->
                    RemoteChatImageCard(
                        image = imgSpec,
                        bridge = bridge,
                        compact = tier == MiniSizeTier.COMPACT,
                        onImageLoaded = onImageLoaded,
                        onClick = { onImageClick(imgSpec) },
                    )
                }
            }
        }

        message.diffSummary?.takeIf { it.filesChanged > 0 && !message.isStreaming }?.let { diff ->
            InlineDiffPill(diff = diff, onReviewClick = onOpenDiffReview)
        }

        if (!message.isStreaming && tier != MiniSizeTier.COMPACT && (parsed.cleanText.isNotBlank() || parsed.images.isNotEmpty())) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onCopy, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Rounded.ContentCopy, "Copy", tint = TextMuted, modifier = Modifier.size(13.5.dp))
                }
                if (parsed.cleanText.isNotBlank()) {
                    IconButton(onClick = onQuote, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.FormatQuote, "Quote", tint = TextMuted, modifier = Modifier.size(14.5.dp))
                    }
                }
                IconButton(onClick = onSpeak, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, "Speak", tint = TextMuted, modifier = Modifier.size(14.5.dp))
                }
            }
        }
    }
}
