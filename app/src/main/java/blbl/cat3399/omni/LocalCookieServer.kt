package blbl.cat3399.omni

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Lightweight zero-dependency local HTTP server (`java.net.ServerSocket`)
 * strictly scoped to the Douyin Cookie import dialog lifecycle.
 *
 * - `GET /` serves a clean mobile-friendly UTF-8 HTML form.
 * - `POST /cookie` parses `application/x-www-form-urlencoded` or raw/JSON body,
 *   normalizes to the JSON cookie array expected by Go Core `ImportAuth`,
 *   persists it via [onCookieReceived], and returns an HTML result page.
 */
class LocalCookieServer(
    private val port: Int = DEFAULT_PORT,
) {
    companion object {
        const val DEFAULT_PORT = 1111
        private const val MAX_BODY_BYTES = 512 * 1024

        fun getLocalIpv4Address(): String? = runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
            var fallback: String? = null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (addr.isSiteLocalAddress) return@runCatching ip
                        if (fallback == null) fallback = ip
                    }
                }
            }
            fallback
        }.getOrNull()

        /**
         * Normalizes either a browser-exported JSON cookie array or a raw
         * `name=value; name2=value2` Cookie header string into the JSON array
         * required by `tvcore_go` `POST /api/v1/auth/douyin/import`.
         */
        fun normalizeDouyinCookiesToJson(rawInput: String): String {
            val cleaned = rawInput
                .replace("\r", "")
                .replace("\n", "")
                .trim()
            if (cleaned.isBlank()) return ""

            // Case 1: Already a JSON array exported by Cookie-Editor / DevTools extension
            if (cleaned.startsWith("[")) {
                val valid = runCatching { JSONArray(cleaned) }.getOrNull()
                if (valid != null && valid.length() > 0) {
                    return valid.toString()
                }
            }

            // Case 2: Plain Cookie header string (strip optional "Cookie:" prefix)
            val stripped = cleaned.replaceFirst(Regex("^cookie\\s*:\\s*", RegexOption.IGNORE_CASE), "")
            val arr = JSONArray()
            stripped.split(";").forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val name = part.substring(0, idx).trim()
                    val value = part.substring(idx + 1).trim()
                    if (name.isNotBlank()) {
                        arr.put(
                            JSONObject().apply {
                                put("name", name)
                                put("value", value)
                                put("domain", ".douyin.com")
                                put("path", "/")
                            },
                        )
                    }
                }
            }
            return if (arr.length() > 0) arr.toString() else ""
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var serverSocket: ServerSocket? = null

    private var acceptJob: Job? = null

    fun start(
        onStatus: (String) -> Unit = {},
        onCookieReceived: suspend (normalizedJson: String) -> Result<OmniAuthStatus>,
    ): Result<Unit> {
        stop()
        return runCatching {
            val ss = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress("0.0.0.0", port))
            }
            serverSocket = ss
            acceptJob = scope.launch {
                try {
                    while (isActive && !ss.isClosed) {
                        val client = ss.accept()
                        launch {
                            handleClient(client, onStatus, onCookieReceived)
                        }
                    }
                } catch (_: CancellationException) {
                    // Normal shutdown
                } catch (_: Throwable) {
                    // Socket closed during stop()
                }
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        val ss = serverSocket
        serverSocket = null
        if (ss != null) {
            runCatching { ss.close() }
        }
    }

    private suspend fun handleClient(
        socket: Socket,
        onStatus: (String) -> Unit,
        onCookieReceived: suspend (normalizedJson: String) -> Result<OmniAuthStatus>,
    ) {
        socket.use { s ->
            s.soTimeout = 15_000
            val input = BufferedInputStream(s.getInputStream())
            val output = BufferedOutputStream(s.getOutputStream())

            val requestLine = readLineAscii(input) ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) {
                writeHtml(output, 400, "Bad Request", htmlPage("請求無效", "無法解析 HTTP 請求。", isError = true))
                return
            }
            val method = parts[0].uppercase(Locale.US)
            val path = parts[1].substringBefore('?')

            val headers = mutableMapOf<String, String>()
            while (true) {
                val line = readLineAscii(input) ?: break
                if (line.isEmpty()) break
                val colon = line.indexOf(':')
                if (colon > 0) {
                    val key = line.substring(0, colon).trim().lowercase(Locale.US)
                    val value = line.substring(colon + 1).trim()
                    headers[key] = value
                }
            }

            when {
                method == "GET" && (path == "/" || path == "/index.html") -> {
                    writeHtml(output, 200, "OK", formHtml())
                }
                method == "POST" && path == "/cookie" -> {
                    val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, MAX_BODY_BYTES) ?: 0
                    val contentType = headers["content-type"].orEmpty().lowercase(Locale.US)
                    val bodyBytes = readFixedBytes(input, contentLength)
                    val rawBody = String(bodyBytes, StandardCharsets.UTF_8)

                    val extracted = if (contentType.contains("application/x-www-form-urlencoded")) {
                        extractFormField(rawBody, "cookie")
                    } else {
                        rawBody
                    }.replace("\r", "").replace("\n", "").trim()

                    val normalizedJson = normalizeDouyinCookiesToJson(extracted)
                    if (normalizedJson.isBlank()) {
                        writeHtml(
                            output,
                            400,
                            "Bad Request",
                            htmlPage(
                                "Cookie 內容無效",
                                "未偵測到有效的 Cookie。請確認已貼上完整的 JSON 陣列或 name=value; ... 字串（需包含 sessionid）。",
                                isError = true,
                                showBack = true,
                            ),
                        )
                        return
                    }

                    onStatus("收到 Cookie，正在驗證並儲存...")
                    val result = onCookieReceived(normalizedJson)
                    result.onSuccess {
                        writeHtml(
                            output,
                            200,
                            "OK",
                            htmlPage(
                                "已儲存，可關閉此頁面",
                                "抖音 Cookie 已成功匯入 GlassTV，電視端將自動更新登入狀態。",
                                isError = false,
                            ),
                        )
                    }.onFailure { err ->
                        val msg = err.message?.ifBlank { "驗證失敗" } ?: "驗證失敗"
                        writeHtml(
                            output,
                            400,
                            "Bad Request",
                            htmlPage(
                                "匯入失敗",
                                msg,
                                isError = true,
                                showBack = true,
                            ),
                        )
                    }
                }
                else -> {
                    writeHtml(output, 404, "Not Found", htmlPage("找不到頁面", "請返回 / 重新提交 Cookie。", isError = true, showBack = true))
                }
            }
        }
    }

    private fun extractFormField(body: String, field: String): String {
        val pairs = body.split("&")
        for (pair in pairs) {
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = runCatching { URLDecoder.decode(pair.substring(0, eq), "UTF-8") }.getOrDefault("")
                if (k == field) {
                    return runCatching { URLDecoder.decode(pair.substring(eq + 1), "UTF-8") }.getOrDefault("")
                }
            }
        }
        return ""
    }

    private fun readLineAscii(input: BufferedInputStream): String? {
        val sb = StringBuilder()
        var b = input.read()
        if (b == -1) return null
        while (b != -1) {
            if (b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            b = input.read()
        }
        return sb.toString()
    }

    private fun readFixedBytes(input: BufferedInputStream, length: Int): ByteArray {
        if (length <= 0) return ByteArray(0)
        val out = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(out, offset, length - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == length) out else out.copyOf(offset)
    }

    private fun writeHtml(
        output: BufferedOutputStream,
        statusCode: Int,
        statusText: String,
        html: String,
    ) {
        val body = html.toByteArray(StandardCharsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 ").append(statusCode).append(' ').append(statusText).append("\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ").append(body.size).append("\r\n")
            append("Connection: close\r\n")
            append("\r\n")
        }.toByteArray(StandardCharsets.US_ASCII)
        output.write(header)
        output.write(body)
        output.flush()
    }

    private fun formHtml(): String = """
        <!doctype html>
        <html lang="zh-Hant">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>GlassTV · 匯入抖音 Cookie</title>
          <style>
            body{margin:0;padding:24px 16px;background:#0f1014;color:#f5f5f7;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif}
            .card{max-width:520px;margin:0 auto;background:#1a1b22;border:1px solid rgba(255,255,255,.12);border-radius:18px;padding:20px}
            h1{font-size:20px;margin:0 0 8px}
            p{font-size:14px;line-height:1.6;color:#b8bac4;margin:0 0 14px}
            textarea{width:100%;box-sizing:border-box;min-height:160px;background:#101116;color:#fff;border:1px solid rgba(255,255,255,.2);border-radius:12px;padding:12px;font-size:13px;font-family:monospace;resize:vertical}
            button{width:100%;margin-top:14px;padding:13px;border:none;border-radius:999px;background:#fe2c55;color:#fff;font-size:16px;font-weight:600;cursor:pointer}
          </style>
        </head>
        <body>
          <div class="card">
            <h1>GlassTV · 匯入抖音 Cookie</h1>
            <p>1. 於瀏覽器開啟 <b>douyin.com</b> 並登入帳號。<br>2. 透過 DevTools 或 Cookie 擴充套件複製 Cookie（支援 <b>JSON 陣列</b> 或 <b>name=value; ...</b> 字串，需含 <code>sessionid</code>）。<br>3. 貼入下方並點擊提交。</p>
            <form method="post" action="/cookie">
              <textarea name="cookie" placeholder="貼上抖音 Cookie（JSON 陣列或 name=value; ...）" required></textarea>
              <button type="submit">提交儲存</button>
            </form>
          </div>
        </body>
        </html>
    """.trimIndent()

    private fun htmlPage(
        title: String,
        message: String,
        isError: Boolean,
        showBack: Boolean = false,
    ): String {
        val accent = if (isError) "#ff5252" else "#34c759"
        val backLink = if (showBack) {
            """<p style="margin-top:16px"><a href="/" style="color:#fff;text-decoration:underline">返回重新輸入</a></p>"""
        } else {
            ""
        }
        return """
            <!doctype html>
            <html lang="zh-Hant">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <title>$title</title>
              <style>
                body{margin:0;padding:32px 16px;background:#0f1014;color:#f5f5f7;font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif}
                .card{max-width:460px;margin:0 auto;background:#1a1b22;border:1px solid rgba(255,255,255,.12);border-radius:18px;padding:24px;text-align:center}
                h1{font-size:20px;color:$accent;margin:0 0 10px}
                p{font-size:14px;line-height:1.6;color:#c7c9d2;margin:0}
              </style>
            </head>
            <body>
              <div class="card">
                <h1>${escapeHtml(title)}</h1>
                <p>${escapeHtml(message)}</p>
                $backLink
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
