package com.agyphone.assistant.browser

import android.annotation.SuppressLint
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Base64
import android.view.View
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File

data class BrowserConsoleEntry(
    val level: String,
    val message: String,
    val source: String,
    val timestamp: Long = System.currentTimeMillis(),
)

data class BrowserPageSnapshot(
    val url: String,
    val title: String,
    val elementsJson: String,
    val textExcerpt: String,
)

class InAppBrowserController(private val appContext: Context) {

    private val contextWrapper = MutableContextWrapper(appContext.applicationContext)

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var createdWithUiContext = false

    private val _currentUrl = MutableStateFlow("about:blank")
    val currentUrl: StateFlow<String> = _currentUrl.asStateFlow()

    private val _pageTitle = MutableStateFlow("Built-in Browser")
    val pageTitle: StateFlow<String> = _pageTitle.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _userControlActive = MutableStateFlow(false)
    val userControlActive: StateFlow<Boolean> = _userControlActive.asStateFlow()

    private val _isAgentDriving = MutableStateFlow(false)
    val isAgentDriving: StateFlow<Boolean> = _isAgentDriving.asStateFlow()

    private val _consoleLogs = MutableStateFlow<List<BrowserConsoleEntry>>(emptyList())
    val consoleLogs: StateFlow<List<BrowserConsoleEntry>> = _consoleLogs.asStateFlow()

    private val _sheetRequested = MutableStateFlow(false)
    val sheetRequested: StateFlow<Boolean> = _sheetRequested.asStateFlow()

    @Volatile
    private var pendingLoadDeferred: CompletableDeferred<Unit>? = null

    fun setUserControl(enabled: Boolean) {
        _userControlActive.value = enabled
    }

    fun requestOpenSheet() {
        _sheetRequested.value = true
    }

    fun consumeOpenSheetRequest() {
        _sheetRequested.value = false
    }

    fun clearConsoleLogs() {
        _consoleLogs.value = emptyList()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun obtainWebView(hostContext: Context? = null): WebView {
        val isUiContext = hostContext != null
        val existing = webView
        if (existing != null && (!isUiContext || createdWithUiContext)) {
            if (isUiContext) {
                contextWrapper.baseContext = hostContext
            }
            (existing.parent as? ViewGroup)?.removeView(existing)
            existing.onResume()
            existing.requestLayout()
            return existing
        }
        val previousUrl = existing?.url?.takeIf { it.isNotBlank() && it != "about:blank" }
            ?: _currentUrl.value.takeIf { it.isNotBlank() && it != "about:blank" }
        if (existing != null) {
            (existing.parent as? ViewGroup)?.removeView(existing)
            runCatching { existing.destroy() }
            webView = null
        }
        if (hostContext != null) {
            contextWrapper.baseContext = hostContext
        }
        createdWithUiContext = isUiContext
        val creationCtx: Context = hostContext ?: contextWrapper
        val wv = WebView(creationCtx).apply {
            setBackgroundColor(android.graphics.Color.WHITE)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.userAgentString = settings.userAgentString.replace("; wv", "")
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    return false
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    _isLoading.value = true
                    if (!url.isNullOrBlank()) _currentUrl.value = url
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    _isLoading.value = false
                    if (!url.isNullOrBlank()) _currentUrl.value = url
                    view?.title?.takeIf { it.isNotBlank() }?.let { _pageTitle.value = it }
                    pendingLoadDeferred?.complete(Unit)
                    pendingLoadDeferred = null
                }
            }

            webChromeClient = object : WebChromeClient() {
                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (!title.isNullOrBlank()) _pageTitle.value = title
                }

                override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                    if (consoleMessage != null) {
                        val entry = BrowserConsoleEntry(
                            level = consoleMessage.messageLevel().name,
                            message = consoleMessage.message().orEmpty().take(500),
                            source = "${consoleMessage.sourceId().orEmpty().substringAfterLast('/')}:${consoleMessage.lineNumber()}",
                        )
                        _consoleLogs.update { list -> (list + entry).takeLast(100) }
                    }
                    return true
                }
            }
        }
        if (!isUiContext) {
            // Give an offscreen layout size so DOM/screenshots work when invoked headlessly via MCP
            wv.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            )
            wv.layout(0, 0, 1080, 1920)
        }
        webView = wv
        if (!previousUrl.isNullOrBlank()) {
            wv.loadUrl(previousUrl)
        }
        return wv
    }

    fun detachFromParent() {
        val wv = webView ?: return
        (wv.parent as? ViewGroup)?.removeView(wv)
        contextWrapper.baseContext = appContext.applicationContext
    }

    fun navigateUser(rawUrl: String) {
        val normalized = normalizeUrl(rawUrl)
        val wv = obtainWebView()
        _currentUrl.value = normalized
        wv.loadUrl(normalized)
    }

    fun goBack() {
        webView?.let { if (it.canGoBack()) it.goBack() }
    }

    fun goForward() {
        webView?.let { if (it.canGoForward()) it.goForward() }
    }

    fun reload() {
        webView?.reload()
    }

    suspend fun openUrl(rawUrl: String, showSheet: Boolean = false): BrowserPageSnapshot =
        withContext(Dispatchers.Main) {
            _isAgentDriving.value = true
            try {
                if (showSheet) _sheetRequested.value = true
                val normalized = normalizeUrl(rawUrl)
                val wv = obtainWebView()
                val deferred = CompletableDeferred<Unit>()
                pendingLoadDeferred = deferred
                _currentUrl.value = normalized
                wv.loadUrl(normalized)
                withTimeoutOrNull(18_000L) { deferred.await() }
                getPageStateOnMain(wv)
            } finally {
                _isAgentDriving.value = false
            }
        }

    suspend fun getPageState(): BrowserPageSnapshot = withContext(Dispatchers.Main) {
        val wv = obtainWebView()
        getPageStateOnMain(wv)
    }

    suspend fun clickElement(selectorOrId: String): String = withContext(Dispatchers.Main) {
        if (_userControlActive.value) {
            return@withContext "Paused: user currently has Take Control active in Built-in Browser."
        }
        _isAgentDriving.value = true
        try {
            val wv = obtainWebView()
            val quoted = JSONObject.quote(selectorOrId)
            val js = """
                (function() {
                  var q = $quoted;
                  var el = document.querySelector('[data-agy-id="' + q + '"]') || document.querySelector(q);
                  if (!el) return JSON.stringify({ok:false, error:'Element not found: ' + q});
                  el.scrollIntoView({block:'center', inline:'center'});
                  el.click();
                  return JSON.stringify({ok:true, tag:el.tagName, text:(el.innerText||el.value||'').trim().slice(0,120)});
                })();
            """.trimIndent()
            evalJsOnMain(wv, js)
        } finally {
            _isAgentDriving.value = false
        }
    }

    suspend fun typeInto(selectorOrId: String, text: String, submit: Boolean = false): String =
        withContext(Dispatchers.Main) {
            if (_userControlActive.value) {
                return@withContext "Paused: user currently has Take Control active in Built-in Browser."
            }
            _isAgentDriving.value = true
            try {
                val wv = obtainWebView()
                val qSel = JSONObject.quote(selectorOrId)
                val qTxt = JSONObject.quote(text)
                val js = """
                    (function() {
                      var q = $qSel;
                      var el = document.querySelector('[data-agy-id="' + q + '"]') || document.querySelector(q);
                      if (!el) return JSON.stringify({ok:false, error:'Input not found: ' + q});
                      el.focus();
                      var proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
                      var desc = Object.getOwnPropertyDescriptor(proto, 'value');
                      if (desc && desc.set) { desc.set.call(el, $qTxt); } else { el.value = $qTxt; }
                      el.dispatchEvent(new Event('input', {bubbles:true}));
                      el.dispatchEvent(new Event('change', {bubbles:true}));
                      if (${if (submit) "true" else "false"}) {
                        if (el.form && el.form.requestSubmit) { el.form.requestSubmit(); }
                        else { el.dispatchEvent(new KeyboardEvent('keydown', {key:'Enter', bubbles:true})); }
                      }
                      return JSON.stringify({ok:true, value:String(el.value||'').slice(0,120)});
                    })();
                """.trimIndent()
                evalJsOnMain(wv, js)
            } finally {
                _isAgentDriving.value = false
            }
        }

    suspend fun evalJs(script: String): String = withContext(Dispatchers.Main) {
        val wv = obtainWebView()
        evalJsOnMain(wv, script)
    }

    suspend fun captureScreenshot(): Pair<String, File> = withContext(Dispatchers.Main) {
        val wv = obtainWebView()
        val width = wv.width.takeIf { it > 0 } ?: 1080
        val height = wv.height.takeIf { it > 0 } ?: 1920
        if (wv.width == 0 || wv.height == 0) {
            wv.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            wv.layout(0, 0, width, height)
        }
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        wv.draw(canvas)
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 90, baos)
        bmp.recycle()
        val pngBytes = baos.toByteArray()
        val outFile = File(appContext.filesDir, "browser_shot_${System.currentTimeMillis()}.png")
        outFile.writeBytes(pngBytes)
        val b64 = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
        b64 to outFile
    }

    private suspend fun getPageStateOnMain(wv: WebView): BrowserPageSnapshot {
        val js = """
            (function() {
              var nodes = Array.from(document.querySelectorAll('a,button,input,textarea,select,[role="button"]'));
              var items = [];
              var idx = 1;
              for (var i = 0; i < nodes.length && items.length < 60; i++) {
                var n = nodes[i];
                var r = n.getBoundingClientRect();
                if (r.width < 4 || r.height < 4) continue;
                var aid = 'e' + (idx++);
                n.setAttribute('data-agy-id', aid);
                items.push({
                  id: aid,
                  tag: n.tagName.toLowerCase(),
                  type: n.getAttribute('type') || '',
                  text: (n.innerText || n.getAttribute('aria-label') || n.getAttribute('placeholder') || n.value || '').trim().slice(0, 90),
                  href: n.getAttribute('href') || ''
                });
              }
              return JSON.stringify({
                url: location.href,
                title: document.title || '',
                elements: items,
                text: (document.body ? document.body.innerText : '').replace(/\s+/g, ' ').trim().slice(0, 3500)
              });
            })();
        """.trimIndent()
        val raw = evalJsOnMain(wv, js)
        return try {
            val unwrapped = unwrapJsStringResult(raw)
            val obj = JSONObject(unwrapped)
            val url = obj.optString("url", wv.url ?: _currentUrl.value)
            val title = obj.optString("title", wv.title ?: "")
            _currentUrl.value = url
            if (title.isNotBlank()) _pageTitle.value = title
            BrowserPageSnapshot(
                url = url,
                title = title,
                elementsJson = obj.optJSONArray("elements")?.toString() ?: "[]",
                textExcerpt = obj.optString("text", ""),
            )
        } catch (_: Exception) {
            BrowserPageSnapshot(
                url = wv.url ?: _currentUrl.value,
                title = wv.title ?: "",
                elementsJson = "[]",
                textExcerpt = raw.take(1000),
            )
        }
    }

    private suspend fun evalJsOnMain(wv: WebView, script: String): String {
        val done = CompletableDeferred<String>()
        wv.evaluateJavascript(script) { value ->
            done.complete(value ?: "null")
        }
        return withTimeoutOrNull(12_000L) { done.await() } ?: "timeout"
    }

    private fun unwrapJsStringResult(raw: String): String {
        val t = raw.trim()
        return if (t.startsWith("\"") && t.endsWith("\"")) {
            JSONObject("{\"v\":$t}").optString("v", t)
        } else {
            t
        }
    }

    private fun normalizeUrl(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return "https://www.google.com"
        if (t.startsWith("http://", ignoreCase = true) ||
            t.startsWith("https://", ignoreCase = true) ||
            t.startsWith("about:", ignoreCase = true)
        ) {
            return t
        }
        return if (t.startsWith("localhost", ignoreCase = true) || t.startsWith("127.0.0.1")) {
            "http://$t"
        } else {
            "https://$t"
        }
    }
}
