package blbl.cat3399.omni

import android.content.ComponentCallbacks2
import android.content.Context
import android.os.Build
import blbl.cat3399.BuildConfig
import blbl.cat3399.aerial.ui.AerialPrefs
import blbl.cat3399.aerial.ui.CoreMode
import blbl.cat3399.core.log.AppLog
import dev.margbug.mydouyin.tv.core.CoreBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Sole owner of `System.loadLibrary("mydouyin_core")` in GlassTV.
 *
 * Strictly enforces lazy loading and double-checks [CoreMode.OMNI_CORE] so
 * BILI_ONLY users never load the native library or consume extra memory.
 */
object OmniCoreManager {
    private const val TAG = "OmniCoreManager"
    private const val LIB_NAME = "mydouyin_core"

    private val lock = Any()
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var started: Boolean = false

    @Volatile
    private var cachedConfig: OmniCoreConfig? = null

    fun isLoaded(): Boolean = loaded

    fun getConfig(): OmniCoreConfig? = cachedConfig

    fun ensureStarted(context: Context): OmniCoreConfig? {
        // Double guard: refuse to load or start when not permanently locked to OMNI_CORE.
        if (AerialPrefs.getLockedCoreMode(context) != CoreMode.OMNI_CORE) {
            return null
        }

        cachedConfig?.let { if (started && it.error.isBlank()) return it }

        synchronized(lock) {
            if (AerialPrefs.getLockedCoreMode(context) != CoreMode.OMNI_CORE) {
                return null
            }
            cachedConfig?.let { if (started && it.error.isBlank()) return it }

            if (!loaded) {
                try {
                    System.loadLibrary(LIB_NAME)
                    loaded = true
                } catch (t: Throwable) {
                    AppLog.w(TAG, "Failed to load native core $LIB_NAME", t)
                    return OmniCoreConfig(
                        apiBaseUrl = "",
                        mediaBaseUrl = "",
                        token = "",
                        error = t.message ?: "loadLibrary failed",
                    )
                }
            }

            val appContext = context.applicationContext
            val dataDir = File(appContext.filesDir, "omni_core").apply { mkdirs() }.absolutePath
            val cacheDir = File(appContext.cacheDir, "omni_core").apply { mkdirs() }.absolutePath
            val configJson = JSONObject().apply {
                put("deviceId", getOrCreateDeviceId(appContext))
                put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                put("appVersion", BuildConfig.VERSION_NAME)
                put("systemProxy", "")
                put("enableRemoteWeb", false)
                put("apiPort", 0)
                put("remotePort", 0)
            }.toString()

            return try {
                val raw = CoreBridge.startCore(dataDir, cacheDir, configJson)
                val obj = JSONObject(raw)
                val cfg = OmniCoreConfig(
                    apiBaseUrl = obj.optString("apiBaseUrl", "").trimEnd('/'),
                    mediaBaseUrl = obj.optString("mediaBaseUrl", "").trimEnd('/'),
                    token = obj.optString("token", ""),
                    error = obj.optString("error", ""),
                )
                if (cfg.error.isBlank() && cfg.apiBaseUrl.isNotBlank()) {
                    cachedConfig = cfg
                    started = true
                    // Sync active app language to Go Core hot-reload endpoint on first start.
                    val lang = AerialPrefs.getAppLanguage(appContext)
                    bgScope.launch {
                        runCatching { OmniCoreClient(appContext).setLocaleSilently(lang) }
                    }
                    // WebView bridge is now strictly lazy-started via ensureWebViewBridge()
                    // when switching to YouTube so Douyin/Hongguo consume zero WebView RAM.
                } else {
                    AppLog.w(TAG, "startCore returned error: ${cfg.error}")
                }
                cfg
            } catch (t: Throwable) {
                AppLog.w(TAG, "startCore failed", t)
                OmniCoreConfig(
                    apiBaseUrl = "",
                    mediaBaseUrl = "",
                    token = "",
                    error = t.message ?: "startCore failed",
                )
            }
        }
    }

    /**
     * Lazily starts [OmniWebViewBridge] ONLY when YouTube (or an explicit signing request)
     * actually needs it, avoiding WebView RAM/CPU overhead during Douyin/Hongguo browsing.
     */
    fun ensureWebViewBridge(context: Context) {
        if (AerialPrefs.getLockedCoreMode(context) != CoreMode.OMNI_CORE) return
        val cfg = cachedConfig ?: return
        if (!started || cfg.error.isNotBlank() || cfg.apiBaseUrl.isBlank()) return
        OmniWebViewBridge.start(context.applicationContext, cfg)
    }

    fun releaseWebViewBridge() {
        OmniWebViewBridge.releaseWebView()
    }

    fun trimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            OmniWebViewBridge.releaseWebView()
        }
        if (!loaded) return
        runCatching { CoreBridge.trimMemory(level) }
            .onFailure { AppLog.w(TAG, "trimMemory failed", it) }
    }

    fun stop() {
        OmniWebViewBridge.stop()
        synchronized(lock) {
            if (!loaded || !started) return
            runCatching { CoreBridge.stopCore() }
                .onFailure { AppLog.w(TAG, "stopCore failed", it) }
            started = false
            cachedConfig = null
        }
    }

    private fun getOrCreateDeviceId(context: Context): String {
        val sp = context.getSharedPreferences("omni_core_meta", Context.MODE_PRIVATE)
        val existing = sp.getString("device_id", null)
        if (!existing.isNullOrBlank()) return existing
        val created = UUID.randomUUID().toString()
        sp.edit().putString("device_id", created).apply()
        return created
    }
}
