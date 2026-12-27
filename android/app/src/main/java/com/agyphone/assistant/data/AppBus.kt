package com.agyphone.assistant.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object AppBus {
    private val _activeAutomationTool = MutableStateFlow<String?>(null)
    val activeAutomationTool: StateFlow<String?> = _activeAutomationTool.asStateFlow()

    private val _hideOverlayForCapture = MutableStateFlow(false)
    val hideOverlayForCapture: StateFlow<Boolean> = _hideOverlayForCapture.asStateFlow()

    // Exposed as MutableSharedFlow (a subtype of SharedFlow) so callers can both collect and tryEmit
    val tapEvents: MutableSharedFlow<TapEvent> = MutableSharedFlow(extraBufferCapacity = 32)

    val stopRequested: MutableSharedFlow<Unit> = MutableSharedFlow(extraBufferCapacity = 8)

    val openOverlayEvents: MutableSharedFlow<Boolean> = MutableSharedFlow(extraBufferCapacity = 8)

    private val overlayHideMutex = Mutex()

    fun setActiveAutomationTool(toolName: String?) {
        _activeAutomationTool.value = toolName
    }

    fun emitTap(x: Float, y: Float) {
        tapEvents.tryEmit(TapEvent(x = x, y = y))
    }

    fun requestStop() {
        stopRequested.tryEmit(Unit)
    }

    fun requestOpenOverlay(expand: Boolean) {
        openOverlayEvents.tryEmit(expand)
    }

    suspend fun <T> withOverlayHidden(delayMs: Long = 120L, block: suspend () -> T): T {
        return overlayHideMutex.withLock {
            _hideOverlayForCapture.value = true
            try {
                if (delayMs > 0L) delay(delayMs)
                block()
            } finally {
                _hideOverlayForCapture.value = false
            }
        }
    }
}
