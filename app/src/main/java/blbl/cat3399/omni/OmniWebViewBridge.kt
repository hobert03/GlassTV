package blbl.cat3399.omni

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import blbl.cat3399.core.log.AppLog
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Local WebSocket bridge serving `WS /api/v1/native/bridge` for the Go core.
 *
 * Strictly created and started ONLY by [OmniCoreManager] after the user has
 * permanently locked CoreMode.OMNI_CORE. Handles `webview.eval` calls (including
 * blank-origin YouTube BotGuard / poToken signing scripts) in an invisible
 * headless [WebView] on the main thread.
 */
object OmniWebViewBridge {
    private const val TAG = "OmniWebViewBridge"
    private const val BLANK_HTML = "<!doctype html><html><head></head><body></body></html>"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val wsClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .pingInterval(20, TimeUnit.SECONDS)
            .build()
    }

    private val lock = Any()

    @Volatile
    private var running: Boolean = false

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var currentConfig: OmniCoreConfig? = null

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var connected: Boolean = false

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var currentUrl: String = ""

    private val reconnectAttempt = AtomicInteger(0)
    private val pendingEvals = ConcurrentHashMap<String, PendingEval>()

    private data class PendingEval(
        val reqId: String,
        val pageUrl: String,
        val timeoutRunnable: Runnable,
    )

    private val reconnectRunnable = Runnable {
        if (running) {
            connectLockedOrRetry()
        }
    }

    fun start(context: Context, config: OmniCoreConfig) {
        if (config.apiBaseUrl.isBlank() || config.token.isBlank()) return
        synchronized(lock) {
            appContext = context.applicationContext
            currentConfig = config
            if (running && webSocket != null) return
            running = true
            reconnectAttempt.set(0)
        }
        connectLockedOrRetry()
    }

    /**
     * Safely destroys only the headless WebView instance to reclaim RAM on memory
     * pressure or when idle away from YouTube. It will be recreated on next eval.
     */
    fun releaseWebView() {
        pendingEvals.values.forEach { mainHandler.removeCallbacks(it.timeoutRunnable) }
        pendingEvals.clear()
        mainHandler.post {
            runCatching {
                webView?.stopLoading()
                webView?.removeJavascriptInterface("__omniBridge")
                webView?.destroy()
            }
            webView = null
            currentUrl = ""
        }
    }

    fun isConnected(): Boolean = connected

    suspend fun awaitConnected(timeoutMs: Long = 3_500L): Boolean {
        if (connected) return true
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!connected && System.currentTimeMillis() < deadline) {
            kotlinx.coroutines.delay(100L)
        }
        return connected
    }

    fun stop() {
        synchronized(lock) {
            running = false
            connected = false
            mainHandler.removeCallbacks(reconnectRunnable)
            webSocket?.close(1000, "stop")
            webSocket = null
            currentConfig = null
        }
        releaseWebView()
    }

    private fun connectLockedOrRetry() {
        val cfg = currentConfig ?: return
        if (!running) return

        val wsBase = cfg.apiBaseUrl
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
            .trimEnd('/')
        val encodedToken = URLEncoder.encode(cfg.token, "UTF-8")
        val url = "$wsBase/api/v1/native/bridge?token=$encodedToken"

        val req = Request.Builder().url(url).build()
        webSocket = wsClient.newWebSocket(
            req,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    connected = true
                    reconnectAttempt.set(0)
                    AppLog.i(TAG, "Bridge connected")
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    handleBridgeMessage(text)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    connected = false
                    scheduleReconnect()
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    connected = false
                    AppLog.w(TAG, "Bridge failure: ${t.message}")
                    scheduleReconnect()
                }
            },
        )
    }

    private fun scheduleReconnect() {
        synchronized(lock) {
            webSocket = null
            if (!running) return
        }
        val attempt = reconnectAttempt.incrementAndGet().coerceAtMost(4)
        val delayMs = attempt * 1500L
        mainHandler.removeCallbacks(reconnectRunnable)
        mainHandler.postDelayed(reconnectRunnable, delayMs)
    }

    private fun handleBridgeMessage(raw: String) {
        val req = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val id = req.optString("id", "")
        val method = req.optString("method", "")
        val params = req.optJSONObject("params") ?: JSONObject()
        if (id.isBlank()) return

        when (method) {
            "webview.eval" -> {
                val url = params.optString("url", "")
                val js = params.optString("js", "")
                val blank = params.optBoolean("blank", false)
                val timeoutMs = params.optLong("timeoutMs", 20_000L).coerceIn(2_000L, 60_000L)
                val seedCookies = params.optJSONArray("seedCookies")
                runWebViewEval(id, url, js, blank, timeoutMs, seedCookies)
            }
            else -> {
                sendReply(id = id, result = null, error = "Unsupported bridge method: $method")
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWebViewOnMain(): WebView? {
        val ctx = appContext ?: return null
        webView?.let { return it }
        return runCatching {
            WebView(ctx).apply {
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    databaseEnabled = true
                    cacheMode = WebSettings.LOAD_DEFAULT
                    mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                    userAgentString =
                        "Mozilla/5.0 (Linux; Android 12) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                }
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                addJavascriptInterface(OmniJsCallback(), "__omniBridge")
                webView = this
            }
        }.onFailure {
            AppLog.w(TAG, "Failed to create headless WebView", it)
        }.getOrNull()
    }

    private fun runWebViewEval(
        reqId: String,
        url: String,
        js: String,
        blank: Boolean,
        timeoutMs: Long,
        seedCookies: JSONArray?,
    ) {
        mainHandler.post {
            val wv = ensureWebViewOnMain()
            if (wv == null) {
                sendReply(reqId, null, "WebView unavailable on this device")
                return@post
            }

            if (seedCookies != null && seedCookies.length() > 0) {
                applySeedCookies(url, seedCookies)
            }

            val timeoutRunnable = Runnable {
                val removed = pendingEvals.remove(reqId) ?: return@Runnable
                sendReply(removed.reqId, null, "WebView eval timeout")
            }
            pendingEvals[reqId] = PendingEval(reqId, url, timeoutRunnable)
            mainHandler.postDelayed(timeoutRunnable, timeoutMs)

            val runScript = {
                val escapedId = JSONObject.quote(reqId)
                val driver = """
                    (function() {
                        try {
                            Promise.resolve($js).then(
                                function(v) {
                                    window.__omniBridge.resolve($escapedId, (v === undefined || v === null) ? "null" : String(v));
                                },
                                function(e) {
                                    window.__omniBridge.reject($escapedId, (e && e.message) ? String(e.message) : String(e));
                                }
                            );
                        } catch (err) {
                            window.__omniBridge.reject($escapedId, (err && err.message) ? String(err.message) : String(err));
                        }
                    })();
                """.trimIndent()
                wv.evaluateJavascript(driver, null)
            }

            if (currentUrl == url && blank) {
                runScript()
                return@post
            }

            var dispatched = false
            wv.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                    if (dispatched) return
                    dispatched = true
                    currentUrl = url
                    runScript()
                }

                override fun onReceivedError(
                    view: WebView?,
                    request: WebResourceRequest?,
                    error: WebResourceError?,
                ) {
                    if (request?.isForMainFrame == true && !dispatched && !blank) {
                        dispatched = true
                        val removed = pendingEvals.remove(reqId)
                        if (removed != null) {
                            mainHandler.removeCallbacks(removed.timeoutRunnable)
                            sendReply(reqId, null, error?.description?.toString() ?: "WebView load error")
                        }
                    }
                }
            }

            if (blank) {
                wv.loadDataWithBaseURL(url, BLANK_HTML, "text/html", "utf-8", null)
            } else {
                wv.loadUrl(url)
            }
        }
    }

    private fun applySeedCookies(url: String, cookies: JSONArray) {
        val cm = CookieManager.getInstance()
        for (i in 0 until cookies.length()) {
            val c = cookies.optJSONObject(i) ?: continue
            val name = c.optString("name", "")
            val value = c.optString("value", "")
            val path = c.optString("path", "/").ifBlank { "/" }
            if (name.isBlank()) continue
            cm.setCookie(url, "$name=$value; Path=$path")
        }
        cm.flush()
    }

    private fun sendReply(id: String, result: JSONObject?, error: String?) {
        val frame = JSONObject().apply {
            put("id", id)
            if (result != null) {
                put("result", result)
            } else {
                put("result", JSONObject.NULL)
            }
            put("error", error.orEmpty())
        }
        runCatching { webSocket?.send(frame.toString()) }
    }

    private class OmniJsCallback {
        @JavascriptInterface
        fun resolve(reqId: String, jsonValue: String) {
            val pending = pendingEvals.remove(reqId) ?: return
            mainHandler.removeCallbacks(pending.timeoutRunnable)
            val cookies = runCatching { CookieManager.getInstance().getCookie(pending.pageUrl).orEmpty() }.getOrDefault("")
            val res = JSONObject().apply {
                put("value", jsonValue)
                put("cookies", cookies)
            }
            sendReply(reqId, res, "")
        }

        @JavascriptInterface
        fun reject(reqId: String, message: String) {
            val pending = pendingEvals.remove(reqId) ?: return
            mainHandler.removeCallbacks(pending.timeoutRunnable)
            sendReply(reqId, null, message.ifBlank { "WebView JS error" })
        }
    }
}
