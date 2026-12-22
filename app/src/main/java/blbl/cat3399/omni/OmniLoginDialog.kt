package blbl.cat3399.omni

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassPillButton
import blbl.cat3399.aerial.glass.GlassType
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private enum class OmniLoginTab {
    QR,
}

@Composable
fun OmniLoginDialog(
    mode: String,
    modeLabel: String,
    onDismiss: () -> Unit,
    onSuccess: (OmniAuthStatus) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember(context) { OmniCoreClient(context) }
    val openedAtMs = remember { SystemClock.uptimeMillis() }
    val closeFocus = remember { FocusRequester() }

    // Douyin uses the zero-dependency local HTTP Cookie server on port 1111 (no QR flow).
    if (mode == "douyin") {
        val cookieServer = remember { LocalCookieServer(LocalCookieServer.DEFAULT_PORT) }
        val lanIp = remember { LocalCookieServer.getLocalIpv4Address() }
        val serverUrl = remember(lanIp) {
            if (lanIp.isNullOrBlank()) "http://<電視IP>:${LocalCookieServer.DEFAULT_PORT}"
            else "http://$lanIp:${LocalCookieServer.DEFAULT_PORT}"
        }
        var statusText by remember { mutableStateOf("等待提交 Cookie…") }
        var errorMsg by remember { mutableStateOf<String?>(null) }
        var serverRunning by remember { mutableStateOf(false) }
        var succeeded by remember { mutableStateOf(false) }

        fun startCookieServer() {
            errorMsg = null
            statusText = "正在啟動本地匯入服務..."
            val res = cookieServer.start(
                onStatus = { msg -> statusText = msg },
                onCookieReceived = { normalizedJson ->
                    val cfg = withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
                    if (cfg == null || cfg.error.isNotBlank()) {
                        val errText = cfg?.error?.ifBlank { "聚合核心未就緒" } ?: "聚合核心未啟用"
                        errorMsg = errText
                        return@start Result.failure(IllegalStateException(errText))
                    }
                    runCatching { client.importAuthCookies(mode, normalizedJson) }
                        .onSuccess { auth ->
                            errorMsg = null
                            statusText = "Cookie 已儲存，登入成功！"
                            succeeded = true
                            scope.launch {
                                delay(900L)
                                cookieServer.stop()
                                onSuccess(auth)
                            }
                        }
                        .onFailure { err ->
                            val msg = err.message?.ifBlank { "Cookie 驗證失敗" } ?: "Cookie 驗證失敗"
                            errorMsg = msg
                            statusText = "等待重新提交 Cookie…"
                        }
                },
            )
            res.onSuccess {
                serverRunning = true
                errorMsg = null
                statusText = "等待提交 Cookie…"
            }.onFailure { err ->
                serverRunning = false
                errorMsg = "無法啟動 ${LocalCookieServer.DEFAULT_PORT} 端口（可能已被佔用）：${err.message}"
                statusText = "服務啟動失敗"
            }
        }

        LaunchedEffect(Unit) {
            startCookieServer()
            runCatching { closeFocus.requestFocus() }
        }

        DisposableEffect(Unit) {
            onDispose {
                cookieServer.stop()
            }
        }

        Dialog(
            onDismissRequest = {
                cookieServer.stop()
                onDismiss()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB8000000))
                    .onPreviewKeyEvent { ev ->
                        val isBack = ev.key == Key.Back || ev.key == Key.Escape || ev.key == Key.ButtonB
                        if (isBack && ev.type == KeyEventType.KeyDown) {
                            if (ev.nativeKeyEvent.downTime >= openedAtMs && ev.nativeKeyEvent.repeatCount == 0) {
                                cookieServer.stop()
                                onDismiss()
                            }
                            true
                        } else {
                            false
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(min = 520.dp, max = 760.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xF018181D))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                        .padding(28.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BasicText("抖音網頁匯入 Cookie", style = GlassType.Title.copy(color = Color.White))
                        GlassPillButton(
                            text = "取消",
                            onClick = {
                                cookieServer.stop()
                                onDismiss()
                            },
                            modifier = Modifier.focusRequester(closeFocus),
                        )
                    }

                    BasicText(
                        text = "請使用手機或電腦（與電視同一 Wi-Fi / 區網）瀏覽器開啟：",
                        style = GlassType.Body.copy(color = Color.White.copy(alpha = 0.78f)),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.10f))
                            .border(1.dp, GlassPalette.Accent.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                            .padding(vertical = 22.dp, horizontal = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = serverUrl,
                            style = GlassType.LargeTitle.copy(
                                color = Color.White,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.W700,
                                letterSpacing = 1.sp,
                            ),
                        )
                    }

                    BasicText(
                        text = when {
                            succeeded -> statusText
                            errorMsg != null -> errorMsg.orEmpty()
                            else -> statusText
                        },
                        style = GlassType.Body.copy(
                            color = when {
                                succeeded -> Color(0xFF34C759)
                                errorMsg != null -> GlassPalette.Red
                                else -> Color.White.copy(alpha = 0.88f)
                            },
                        ),
                    )

                    if (!serverRunning && !succeeded) {
                        GlassPillButton(
                            text = "重試啟動 ${LocalCookieServer.DEFAULT_PORT} 端口",
                            selected = true,
                            accentColor = GlassPalette.Accent,
                            onClick = { startCookieServer() },
                        )
                    }

                    BasicText(
                        text = "支援貼上 JSON Cookie 陣列或 name=value; ... 字串（需含 sessionid）。關閉視窗後自動釋放端口。",
                        style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.52f)),
                    )
                }
            }
        }
        return
    }

    // YouTube & Hongguo QR Login flow (unchanged)
    val supportsCookieFallback = false
    var activeTab by remember(mode) { mutableStateOf(OmniLoginTab.QR) }
    var session by remember(mode) { mutableStateOf<OmniQrSession?>(null) }
    var statusText by remember(mode) { mutableStateOf("正在啟動 $modeLabel 登入...") }
    var errorMsg by remember(mode) { mutableStateOf<String?>(null) }
    var remainingSec by remember(mode) { mutableIntStateOf(0) }
    var pollTick by remember(mode) { mutableLongStateOf(0L) }
    var startingQr by remember(mode) { mutableStateOf(false) }
    var qrBitmap by remember(mode) { mutableStateOf<Bitmap?>(null) }
    var qrDecoding by remember(mode) { mutableStateOf(false) }
    var qrDecodeError by remember(mode) { mutableStateOf<String?>(null) }

    fun startQr() {
        if (startingQr) return
        session = null
        qrBitmap = null
        qrDecoding = false
        qrDecodeError = null
        errorMsg = null
        startingQr = true
        statusText = "正在產生登入二維碼..."
        scope.launch {
            try {
                val cfg = withTimeout(10_000L) {
                    withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
                }
                if (cfg == null || cfg.error.isNotBlank()) {
                    errorMsg = cfg?.error?.ifBlank { "聚合核心未就緒" } ?: "聚合核心未啟用"
                    return@launch
                }
                if (mode == "youtube") {
                    OmniCoreManager.ensureWebViewBridge(context)
                }
                val qr = withTimeout(10_000L) {
                    client.startQrLogin(mode)
                }
                val target = qr.qrUrl.ifBlank { qr.verificationUrl }
                if (qr.sessionId.isBlank() && target.isBlank()) {
                    errorMsg = "伺服器未回傳有效登入二維碼，請重試"
                    return@launch
                }
                session = qr
                remainingSec = qr.expiresInSec
                statusText = qr.hint.ifBlank { "請使用手機掃描二維碼確認登入" }
                pollTick++
            } catch (_: TimeoutCancellationException) {
                errorMsg = "取得二維碼超時（10 秒），請檢查網路後重試"
            } catch (err: Throwable) {
                errorMsg = err.message?.ifBlank { "無法發起掃碼登入" } ?: "無法發起掃碼登入"
            } finally {
                startingQr = false
            }
        }
    }

    LaunchedEffect(mode, activeTab) {
        if (activeTab == OmniLoginTab.QR) {
            startQr()
        }
    }

    // Countdown timer
    LaunchedEffect(session?.sessionId) {
        if (session == null) return@LaunchedEffect
        while (remainingSec > 0) {
            delay(1000L)
            remainingSec -= 1
        }
        if (errorMsg == null && session != null && activeTab == OmniLoginTab.QR) {
            errorMsg = "二維碼已過期，請點擊「重試」重新產生"
        }
    }

    // Polling loop with error tolerance & timeout protection
    LaunchedEffect(session?.sessionId, activeTab, pollTick) {
        val cur = session ?: return@LaunchedEffect
        if (activeTab != OmniLoginTab.QR || cur.sessionId.isBlank()) return@LaunchedEffect
        var waitMs = cur.pollIntervalSec * 1000L
        var consecutiveErrors = 0
        val waitingQrStartedAtMs = SystemClock.uptimeMillis()
        while (true) {
            delay(waitMs)
            val res = try {
                withTimeout(10_000L) {
                    client.pollQrLogin(mode, cur.sessionId)
                }
            } catch (_: Throwable) {
                consecutiveErrors++
                if (consecutiveErrors >= 5) {
                    errorMsg = "輪詢登入狀態失敗（連線逾時或異常），請點擊「重試」"
                    return@LaunchedEffect
                }
                continue
            }
            consecutiveErrors = 0
            if (res.slowDown) waitMs = (waitMs + 2000L).coerceAtMost(10_000L)
            if (res.qrUrl.isNotBlank() && res.qrUrl != session?.qrUrl) {
                session = (session ?: cur).copy(qrUrl = res.qrUrl)
                statusText = "請使用手機掃描二維碼確認登入"
            }
            val hasQrNow = (session?.qrUrl.orEmpty().isNotBlank() || session?.verificationUrl.orEmpty().isNotBlank())
            if (!hasQrNow && res.status == "waiting" && SystemClock.uptimeMillis() - waitingQrStartedAtMs >= 10_000L) {
                errorMsg = if (supportsCookieFallback) {
                    "取得二維碼超時（10 秒），請點擊「重試」或改用「網頁登入」／「Cookie 匯入」"
                } else {
                    "取得二維碼超時（10 秒），請點擊「重試」"
                }
                return@LaunchedEffect
            }
            when (res.status) {
                "confirmed" -> {
                    onSuccess(
                        OmniAuthStatus(
                            mode = mode,
                            signedIn = true,
                            account = res.account,
                            canQr = true,
                            canImport = supportsCookieFallback,
                        ),
                    )
                    return@LaunchedEffect
                }
                "scanned" -> statusText = "已掃碼，請在手機上點擊確認登入"
                "expired" -> {
                    errorMsg = res.message.ifBlank { "二維碼已過期，請點擊重試" }
                    return@LaunchedEffect
                }
                "failed" -> {
                    errorMsg = res.message.ifBlank { "登入失敗，請重試" }
                    return@LaunchedEffect
                }
            }
        }
    }

    val qrTarget = session?.let { it.qrUrl.ifBlank { it.verificationUrl } }.orEmpty()
    LaunchedEffect(qrTarget) {
        if (qrTarget.isBlank()) {
            qrBitmap = null
            qrDecoding = false
            qrDecodeError = null
            return@LaunchedEffect
        }
        qrDecoding = true
        qrDecodeError = null
        val decoded = withContext(Dispatchers.Default) {
            decodeOrGenerateQrBitmap(qrTarget, 320)
        }
        qrBitmap = decoded
        qrDecoding = false
        if (decoded == null) {
            qrDecodeError = "二維碼圖片解析失敗"
            if (errorMsg == null) {
                errorMsg = "二維碼圖片解析失敗，請點擊「重試」"
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xB8000000))
                .onPreviewKeyEvent { ev ->
                    val isBack = ev.key == Key.Back || ev.key == Key.Escape || ev.key == Key.ButtonB
                    if (isBack && ev.type == KeyEventType.KeyDown) {
                        if (ev.nativeKeyEvent.downTime >= openedAtMs && ev.nativeKeyEvent.repeatCount == 0) {
                            onDismiss()
                        }
                        true
                    } else {
                        false
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(min = 520.dp, max = 760.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xF018181D))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(24.dp))
                    .padding(28.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText("$modeLabel 帳號登入", style = GlassType.Title.copy(color = Color.White))
                    GlassPillButton(
                        text = "關閉",
                        onClick = onDismiss,
                        modifier = Modifier.focusRequester(closeFocus),
                    )
                }

                if (activeTab == OmniLoginTab.QR) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(216.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val bmp = qrBitmap
                            when {
                                bmp != null -> {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Login QR Code",
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                errorMsg != null || qrDecodeError != null -> {
                                    BasicText(
                                        text = qrDecodeError ?: "無法載入二維碼",
                                        style = GlassType.Caption.copy(color = Color(0xFFB3261E)),
                                    )
                                }
                                startingQr || qrDecoding -> {
                                    BasicText("載入中...", style = GlassType.Caption.copy(color = Color.Black))
                                }
                                else -> {
                                    BasicText("等待產生...", style = GlassType.Caption.copy(color = Color.DarkGray))
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            val userCode = session?.userCode.orEmpty()
                            if (userCode.isNotBlank()) {
                                BasicText(
                                    text = "驗證碼",
                                    style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.65f)),
                                )
                                BasicText(
                                    text = userCode,
                                    style = GlassType.LargeTitle.copy(
                                        color = Color.White,
                                        fontSize = 32.sp,
                                        fontWeight = FontWeight.W700,
                                        letterSpacing = 2.sp,
                                    ),
                                )
                            }
                            val verUrl = session?.verificationUrl.orEmpty()
                            if (verUrl.isNotBlank()) {
                                BasicText(
                                    text = verUrl,
                                    style = GlassType.Caption.copy(color = GlassPalette.Accent),
                                )
                            }
                            BasicText(
                                text = errorMsg ?: statusText,
                                style = GlassType.Body.copy(
                                    color = if (errorMsg != null) GlassPalette.Red else Color.White.copy(alpha = 0.88f),
                                ),
                            )
                            if (remainingSec > 0 && errorMsg == null) {
                                BasicText(
                                    text = "有效時間：${remainingSec}s",
                                    style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.55f)),
                                )
                            }
                            GlassPillButton(
                                text = if (errorMsg != null) "重試" else "重新整理二維碼",
                                selected = errorMsg != null,
                                accentColor = GlassPalette.Accent,
                                onClick = { startQr() },
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun decodeOrGenerateQrBitmap(content: String, sizePx: Int): Bitmap? {
    val trimmed = content.trim()
    if (trimmed.isBlank()) return null

    // 1. Handle data URL (e.g. Hongguo Go Core returns "data:image/png;base64,...")
    if (trimmed.startsWith("data:", ignoreCase = true)) {
        val commaIdx = trimmed.indexOf(',')
        if (commaIdx > 0 && trimmed.substring(0, commaIdx).contains("base64", ignoreCase = true)) {
            val b64 = trimmed.substring(commaIdx + 1).trim()
            return runCatching {
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                if (bytes.isEmpty()) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    }

    // 2. Fallback: generate QR bitmap from plain URL / text using ZXing
    return generateQrBitmap(trimmed, sizePx)
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap? =
    runCatching {
        val matrix = MultiFormatWriter().encode(
            content,
            BarcodeFormat.QR_CODE,
            sizePx,
            sizePx,
            mapOf(EncodeHintType.MARGIN to 1),
        )
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val row = y * sizePx
            for (x in 0 until sizePx) {
                pixels[row + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
            }
        }
        Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        }
    }.getOrNull()
