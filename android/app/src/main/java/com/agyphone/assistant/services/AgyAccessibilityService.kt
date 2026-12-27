package com.agyphone.assistant.services

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

data class UiNodeSnapshot(
    val id: Int,
    val text: String,
    val desc: String,
    val resId: String,
    val className: String,
    val bounds: Rect,
    val clickable: Boolean,
    val editable: Boolean,
    val scrollable: Boolean,
    val packageName: String,
)

class AgyAccessibilityService : AccessibilityService() {

    private val nodeCache = ConcurrentHashMap<Int, UiNodeSnapshot>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
        Log.i(TAG, "AgyAccessibilityService connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // On-demand traversal via getScreenTree() keeps CPU & battery overhead near zero
    }

    override fun onInterrupt() {
        Log.w(TAG, "AgyAccessibilityService interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance === this) {
            instance = null
        }
        _isConnected.value = false
        nodeCache.clear()
    }

    fun getCachedNode(nodeId: Int): UiNodeSnapshot? = nodeCache[nodeId]

    fun getScreenSize(): Pair<Int, Int> {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
    }

    fun getScreenTree(includeInvisible: Boolean = false): List<UiNodeSnapshot> {
        nodeCache.clear()
        val result = mutableListOf<UiNodeSnapshot>()
        val counter = AtomicInteger(0)

        val root = rootInActiveWindow
        if (root != null) {
            traverseNode(root, includeInvisible, counter, result)
        } else {
            for (window in windows) {
                val winRoot = window.root ?: continue
                traverseNode(winRoot, includeInvisible, counter, result)
            }
        }
        return result
    }

    private fun traverseNode(
        node: AccessibilityNodeInfo,
        includeInvisible: Boolean,
        counter: AtomicInteger,
        out: MutableList<UiNodeSnapshot>,
    ) {
        if (out.size >= MAX_TREE_NODES) return
        val visible = node.isVisibleToUser
        if (!includeInvisible && !visible) return

        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val resId = node.viewIdResourceName?.substringAfter(":id/", node.viewIdResourceName ?: "").orEmpty()
        val className = node.className?.toString()?.substringAfterLast('.').orEmpty()
        val clickable = node.isClickable
        val editable = node.isEditable
        val scrollable = node.isScrollable

        val bounds = Rect()
        node.getBoundsInScreen(bounds)

        val meaningful = text.isNotEmpty() ||
            desc.isNotEmpty() ||
            resId.isNotEmpty() ||
            clickable ||
            editable ||
            scrollable

        if (meaningful && bounds.width() > 0 && bounds.height() > 0) {
            val id = counter.incrementAndGet()
            val snapshot = UiNodeSnapshot(
                id = id,
                text = text,
                desc = desc,
                resId = resId,
                className = className,
                bounds = bounds,
                clickable = clickable,
                editable = editable,
                scrollable = scrollable,
                packageName = node.packageName?.toString().orEmpty(),
            )
            nodeCache[id] = snapshot
            out.add(snapshot)
        }

        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            traverseNode(child, includeInvisible, counter, out)
        }
    }

    suspend fun performTap(x: Float, y: Float, durationMs: Long = 60L): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(20L, 500L))
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun performLongPress(x: Float, y: Float, durationMs: Long = 700L): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(300L, 4000L))
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    suspend fun performSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long = 300L,
    ): Boolean {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs.coerceIn(50L, 3000L))
        return dispatchGestureSuspend(GestureDescription.Builder().addStroke(stroke).build())
    }

    private suspend fun dispatchGestureSuspend(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { cont ->
            val dispatched = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                null,
            )
            if (!dispatched && cont.isActive) {
                cont.resume(false)
            }
        }

    fun performTypeText(text: String, nodeId: Int? = null, clearFirst: Boolean = false): Result<String> {
        val root = rootInActiveWindow
            ?: return Result.failure(IllegalStateException("No active window root available"))

        val targetNode: AccessibilityNodeInfo? = if (nodeId != null) {
            val cached = nodeCache[nodeId]
                ?: return Result.failure(IllegalArgumentException("Unknown nodeId $nodeId. Call get_screen_tree first."))
            findLiveNodeMatching(root, cached)
                ?: return Result.failure(IllegalStateException("Node $nodeId is no longer on screen"))
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: findFirstEditableNode(root)
                ?: return Result.failure(IllegalStateException("No focused or editable input field found"))
        }

        val node = targetNode ?: return Result.failure(IllegalStateException("Target node unavailable"))
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)

        if (clearFirst) {
            val clearArgs = Bundle().apply {
                putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "")
            }
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, clearArgs)
        }

        val setArgs = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, setArgs)
        return if (ok) {
            Result.success("Typed ${text.length} characters")
        } else {
            Result.failure(IllegalStateException("ACTION_SET_TEXT was rejected by target field"))
        }
    }

    private fun findLiveNodeMatching(
        node: AccessibilityNodeInfo,
        target: UiNodeSnapshot,
    ): AccessibilityNodeInfo? {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        val resShort = node.viewIdResourceName?.substringAfter(":id/", node.viewIdResourceName ?: "").orEmpty()
        val classShort = node.className?.toString()?.substringAfterLast('.').orEmpty()
        if (rect == target.bounds && classShort == target.className &&
            (target.resId.isEmpty() || resShort == target.resId)
        ) {
            return node
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findLiveNodeMatching(child, target)
            if (found != null) return found
        }
        return null
    }

    private fun findFirstEditableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isVisibleToUser) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            val found = findFirstEditableNode(child)
            if (found != null) return found
        }
        return null
    }

    fun performNamedGlobalAction(action: String): Boolean {
        val code = when (action.lowercase()) {
            "home" -> GLOBAL_ACTION_HOME
            "back" -> GLOBAL_ACTION_BACK
            "recents" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            "power_dialog" -> GLOBAL_ACTION_POWER_DIALOG
            "lock_screen" -> GLOBAL_ACTION_LOCK_SCREEN
            else -> return false
        }
        return performGlobalAction(code)
    }

    suspend fun captureScreenshotBitmap(): Result<Bitmap> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("capture_screenshot requires Android 11+ (API 30+)"))
        }
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        val buffer = screenshot.hardwareBuffer
                        try {
                            val hwBitmap = Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                            val swBitmap = hwBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                            hwBitmap?.recycle()
                            if (swBitmap != null) {
                                if (cont.isActive) cont.resume(Result.success(swBitmap))
                            } else {
                                if (cont.isActive) {
                                    cont.resume(Result.failure(IllegalStateException("Failed to decode screenshot bitmap")))
                                }
                            }
                        } catch (e: Exception) {
                            if (cont.isActive) cont.resume(Result.failure(e))
                        } finally {
                            buffer.close()
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        if (cont.isActive) {
                            cont.resume(
                                Result.failure(
                                    IllegalStateException("takeScreenshot failed with errorCode=$errorCode"),
                                ),
                            )
                        }
                    }
                },
            )
        }
    }

    companion object {
        private const val TAG = "AgyAccessibilityService"
        private const val MAX_TREE_NODES = 250

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        @Volatile
        var instance: AgyAccessibilityService? = null
            private set
    }
}
