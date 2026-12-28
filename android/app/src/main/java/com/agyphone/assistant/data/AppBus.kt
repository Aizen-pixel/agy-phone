package com.agyphone.assistant.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

object AppBus {
    private val _activeAutomationTool = MutableStateFlow<String?>(null)
    val activeAutomationTool: StateFlow<String?> = _activeAutomationTool.asStateFlow()

    private val _hideOverlayForCapture = MutableStateFlow(false)
    val hideOverlayForCapture: StateFlow<Boolean> = _hideOverlayForCapture.asStateFlow()

    private val _pendingUserQuestion = MutableStateFlow<PendingUserQuestion?>(null)
    val pendingUserQuestion: StateFlow<PendingUserQuestion?> = _pendingUserQuestion.asStateFlow()

    private val _inlineArtifacts = MutableStateFlow<List<InlineArtifactCardData>>(emptyList())
    val inlineArtifacts: StateFlow<List<InlineArtifactCardData>> = _inlineArtifacts.asStateFlow()

    // Exposed as MutableSharedFlow (a subtype of SharedFlow) so callers can both collect and tryEmit
    val tapEvents: MutableSharedFlow<TapEvent> = MutableSharedFlow(extraBufferCapacity = 32)

    val stopRequested: MutableSharedFlow<Unit> = MutableSharedFlow(extraBufferCapacity = 8)

    val openOverlayEvents: MutableSharedFlow<Boolean> = MutableSharedFlow(extraBufferCapacity = 8)

    val openPanelEvents: MutableSharedFlow<String> = MutableSharedFlow(extraBufferCapacity = 8)

    private val overlayHideMutex = Mutex()

    @Volatile
    private var activeQuestionDeferred: CompletableDeferred<String>? = null

    fun setActiveAutomationTool(toolName: String?) {
        _activeAutomationTool.value = toolName
    }

    fun emitTap(x: Float, y: Float) {
        tapEvents.tryEmit(TapEvent(x = x, y = y))
    }

    fun requestStop() {
        cancelUserQuestion("Cancelled by user stop.")
        stopRequested.tryEmit(Unit)
    }

    fun requestOpenOverlay(expand: Boolean) {
        openOverlayEvents.tryEmit(expand)
    }

    fun requestOpenPanel(panelId: String) {
        openPanelEvents.tryEmit(panelId)
    }

    suspend fun awaitUserQuestion(questions: List<PendingQuestionItem>): String {
        activeQuestionDeferred?.complete("Superseded by a newer question.")
        val deferred = CompletableDeferred<String>()
        activeQuestionDeferred = deferred
        val id = UUID.randomUUID().toString().take(8)
        _pendingUserQuestion.value = PendingUserQuestion(id = id, questions = questions)
        val result = withTimeoutOrNull(300_000L) { deferred.await() }
            ?: "User did not respond within 5 minutes."
        if (_pendingUserQuestion.value?.id == id) {
            _pendingUserQuestion.value = null
        }
        if (activeQuestionDeferred === deferred) {
            activeQuestionDeferred = null
        }
        return result
    }

    fun submitUserQuestionAnswer(answerText: String) {
        val deferred = activeQuestionDeferred
        _pendingUserQuestion.value = null
        activeQuestionDeferred = null
        deferred?.complete(answerText)
    }

    fun cancelUserQuestion(reason: String = "User dismissed question.") {
        val deferred = activeQuestionDeferred
        _pendingUserQuestion.value = null
        activeQuestionDeferred = null
        deferred?.complete(reason)
    }

    fun publishInlineArtifact(card: InlineArtifactCardData) {
        _inlineArtifacts.update { list -> (list + card).takeLast(12) }
    }

    fun dismissInlineArtifact(id: String) {
        _inlineArtifacts.update { list -> list.filterNot { it.id == id } }
    }

    fun clearInlineArtifacts() {
        _inlineArtifacts.value = emptyList()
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
