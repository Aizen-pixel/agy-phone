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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.agyphone.assistant.data.VoiceLoopState
import com.agyphone.assistant.ui.theme.AgyPhoneTheme
import com.agyphone.assistant.ui.theme.AmoledBlack
import com.agyphone.assistant.ui.theme.ElectricCyan
import com.agyphone.assistant.ui.theme.ElectricCyanContainer
import com.agyphone.assistant.ui.theme.EmergencyRed
import com.agyphone.assistant.ui.theme.StatusAmber
import com.agyphone.assistant.ui.theme.StatusGreen
import com.agyphone.assistant.ui.theme.SurfaceBorder
import com.agyphone.assistant.ui.theme.SurfaceDark
import com.agyphone.assistant.ui.theme.SurfaceElevated
import com.agyphone.assistant.ui.theme.TextMuted
import com.agyphone.assistant.ui.theme.TextPrimary
import com.agyphone.assistant.ui.theme.TextSecondary
import com.agyphone.assistant.ui.theme.VividViolet
import com.agyphone.assistant.ui.theme.VividVioletContainer
import com.agyphone.assistant.voice.VoiceLoopManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class OverlayMode {
    ORB,
    EXPANDED,
    AUTOMATION_PILL
}

/**
 * Custom lifecycle + saved-state + ViewModelStore owner so Jetpack Compose
 * renders reliably inside a WindowManager overlay view.
 */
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

        if (intent?.getBooleanExtra(EXTRA_EXPAND, false) == true) {
            _isExpanded.value = true
            updateWindowParamsForMode(OverlayMode.EXPANDED)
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

    private fun createOverlayNotificationChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            OVERLAY_CHANNEL_ID,
            "Agy Mobile Floating Overlay",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps the Agy Mobile floating orb and quick-chat overlay active"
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
            .setContentTitle("Agy Mobile Overlay")
            .setContentText("Floating assistant orb is active")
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
                        onDragDelta = { dx, dy ->
                            dragCompactOverlay(dx, dy)
                        },
                        onOpenFullApp = {
                            _isExpanded.value = false
                            updateWindowParamsForMode(OverlayMode.ORB)
                            val launch = Intent(this@FloatingOverlayService, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            }
                            startActivity(launch)
                        }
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
                    // Auto-collapse into draggable Automation Status Pill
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
        val dm = resources.displayMetrics
        when (mode) {
            OverlayMode.ORB, OverlayMode.AUTOMATION_PILL -> {
                overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                overlayParams.gravity = Gravity.TOP or Gravity.START
                overlayParams.x = savedCompactX
                overlayParams.y = savedCompactY
                overlayParams.width = WindowManager.LayoutParams.WRAP_CONTENT
            }

            OverlayMode.EXPANDED -> {
                overlayParams.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                overlayParams.gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
                overlayParams.x = 0
                overlayParams.y = (48 * dm.density).roundToInt()
                overlayParams.width = WindowManager.LayoutParams.WRAP_CONTENT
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
    onDragDelta: (Int, Int) -> Unit,
    onOpenFullApp: () -> Unit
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
            onDrag = onDragDelta
        )

        OverlayMode.AUTOMATION_PILL -> AutomationStatusPill(
            toolName = activeAutomationTool ?: "Automating...",
            onStop = {
                AppBus.stopRequested.tryEmit(Unit)
                AppContainer.bridgeClient.stopCurrentTurn()
                VoiceLoopManager.stopAll()
            },
            onDrag = onDragDelta
        )

        OverlayMode.EXPANDED -> ExpandedQuickPanel(
            onCollapse = { onExpandChange(false) },
            onOpenFullApp = onOpenFullApp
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
        targetValue = if (isActive) 1.12f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbScale"
    )

    val ringBrush = Brush.linearGradient(
        colors = listOf(ElectricCyan, VividViolet)
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .padding(6.dp)
            .size(58.dp)
            .scale(pulse)
            .clip(CircleShape)
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF1F2534), Color(0xFF10131A))
                )
            )
            .border(width = 1.2.dp, brush = ringBrush, shape = CircleShape)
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
                imageVector = if (voiceState == VoiceLoopState.LISTENING) Icons.Default.Mic else Icons.Default.GraphicEq,
                contentDescription = "Open Agy Mobile Overlay",
                tint = ElectricCyan,
                modifier = Modifier.size(26.dp)
            )
        } else {
            Image(
                painter = painterResource(R.drawable.ic_antigravity_mark),
                contentDescription = "Open Agy Mobile Overlay",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(30.dp)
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
        color = Color(0xF00D1017),
        border = BorderStroke(1.5.dp, ElectricCyan.copy(alpha = 0.7f)),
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
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = ElectricCyan,
                strokeWidth = 2.dp
            )
            Text(
                text = toolName,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp)
            )
            Button(
                onClick = onStop,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmergencyRed,
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = "Emergency Stop",
                    modifier = Modifier.size(15.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "STOP",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ExpandedQuickPanel(
    onCollapse: () -> Unit,
    onOpenFullApp: () -> Unit
) {
    val bridge = AppContainer.bridgeClient
    val connectionState by bridge.connectionState.collectAsState()
    val messages by bridge.messages.collectAsState()
    val isBusy by bridge.isBusy.collectAsState()
    val voiceState by VoiceLoopManager.state.collectAsState()
    val handsFree by VoiceLoopManager.handsFreeEnabled.collectAsState()
    val amplitude by VoiceLoopManager.amplitude.collectAsState()

    var inputText by remember { mutableStateOf("") }
    val recentMessages = remember(messages) { messages.takeLast(12) }
    val listState = rememberLazyListState()

    LaunchedEffect(recentMessages.size, recentMessages.lastOrNull()?.text?.length) {
        if (recentMessages.isNotEmpty()) {
            listState.scrollToItem(recentMessages.lastIndex)
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFA080A0F),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(ElectricCyan.copy(alpha = 0.55f), VividViolet.copy(alpha = 0.55f))
            )
        ),
        shadowElevation = 16.dp,
        modifier = Modifier
            .width(344.dp)
            .padding(8.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Header row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                val dotColor = when (connectionState) {
                    ConnectionState.CONNECTED -> StatusGreen
                    ConnectionState.CONNECTING -> StatusAmber
                    ConnectionState.DISCONNECTED -> EmergencyRed
                }
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Agy Mobile",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(Modifier.width(8.dp))
                if (voiceState != VoiceLoopState.IDLE) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ElectricCyanContainer
                    ) {
                        Text(
                            text = voiceState.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(
                    onClick = onOpenFullApp,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = "Open full app",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Collapse overlay",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Recent messages list
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 250.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AmoledBlack)
                    .border(1.dp, SurfaceBorder, RoundedCornerShape(14.dp))
                    .padding(8.dp)
            ) {
                if (recentMessages.isEmpty()) {
                    Text(
                        text = "Tap the mic or type a command to control your phone with Agy.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(12.dp)
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(recentMessages, key = { it.id }) { msg ->
                            OverlayMessageBubble(msg)
                        }
                    }
                }
            }

            // Live voice waveform bar
            if (voiceState != VoiceLoopState.IDLE || handsFree) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceDark)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    val label = when (voiceState) {
                        VoiceLoopState.LISTENING -> "Listening..."
                        VoiceLoopState.TRANSCRIBING -> "Transcribing..."
                        VoiceLoopState.THINKING -> "Thinking..."
                        VoiceLoopState.SPEAKING -> "Speaking (tap mic to interrupt)"
                        VoiceLoopState.IDLE -> "Hands-free ready"
                    }
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricCyan,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    // Mini amplitude bars
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val factors = listOf(0.5f, 0.9f, 1.0f, 0.7f, 0.4f)
                        factors.forEach { f ->
                            val barHeight = (4f + 14f * (amplitude * f).coerceIn(0f, 1f)).dp
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(barHeight)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(ElectricCyan)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Text input + Voice / Send / Steer / Stop row
            val submitAction = {
                val trimmed = inputText.trim()
                if (trimmed.isNotEmpty()) {
                    if (isBusy) {
                        bridge.steer(trimmed, voiceMode = false)
                    } else {
                        bridge.sendMessage(trimmed, voiceMode = false)
                    }
                    inputText = ""
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = if (isBusy) "Steer Agy..." else "Ask Agy...",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = TextPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submitAction() }),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = SurfaceBorder,
                        focusedContainerColor = SurfaceDark,
                        unfocusedContainerColor = SurfaceDark,
                        cursorColor = ElectricCyan
                    ),
                    modifier = Modifier.weight(1f)
                )

                // Push-to-talk / interrupt mic button
                val micActive = voiceState == VoiceLoopState.LISTENING
                IconButton(
                    onClick = { VoiceLoopManager.onMicButtonTap() },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (micActive) ElectricCyan else SurfaceElevated)
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice input",
                        tint = if (micActive) AmoledBlack else ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Hands-free toggle
                IconButton(
                    onClick = { VoiceLoopManager.toggleHandsFree() },
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (handsFree) VividViolet else SurfaceElevated)
                ) {
                    Icon(
                        imageVector = Icons.Default.HeadsetMic,
                        contentDescription = "Hands-free loop",
                        tint = if (handsFree) Color.White else VividViolet,
                        modifier = Modifier.size(19.dp)
                    )
                }

                if (isBusy && inputText.isBlank()) {
                    IconButton(
                        onClick = {
                            AppBus.stopRequested.tryEmit(Unit)
                            bridge.stopCurrentTurn()
                            VoiceLoopManager.stopAll()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(EmergencyRed)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = submitAction,
                        enabled = inputText.isNotBlank(),
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (inputText.isNotBlank()) {
                                    if (isBusy) VividViolet else ElectricCyan
                                } else {
                                    SurfaceElevated
                                }
                            )
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = if (isBusy) "Steer" else "Send",
                            tint = if (inputText.isNotBlank()) {
                                if (isBusy) Color.White else AmoledBlack
                            } else {
                                TextMuted
                            },
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OverlayMessageBubble(message: ChatMessage) {
    val isUser = message.role == "user"
    Column(
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = if (isUser) VividVioletContainer else SurfaceElevated,
            border = if (message.isStreaming) {
                BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
            } else {
                null
            },
            modifier = Modifier.widthIn(max = 270.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                if (message.tools.isNotEmpty()) {
                    Text(
                        text = message.tools.joinToString(" · ") { "${it.name} [${it.state}]" },
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(3.dp))
                }
                Text(
                    text = message.text.ifBlank { if (message.isStreaming) "..." else "" },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary
                )
            }
        }
    }
}
