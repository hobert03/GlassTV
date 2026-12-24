package blbl.cat3399

import android.app.Application
import android.os.Build
import blbl.cat3399.aerial.glass.ImageCacheCleaner
import blbl.cat3399.aerial.ui.AerialPrefs
import blbl.cat3399.core.device.DeviceProfileEngine
import blbl.cat3399.core.emote.ReplyEmotePanelRepository
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.log.CrashTracker
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.net.WebCookieMaintainer
import blbl.cat3399.omni.OmniCoreClient
import blbl.cat3399.omni.OmniCoreManager
import blbl.cat3399.player.hdr.HdrCompatEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

class BlblApp : Application() {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val postFirstFrameStarted = AtomicBoolean(false)

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppLog.init(this)
        CrashTracker.install(this)
        AppLog.i(
            "Startup",
            "app=${BuildConfig.VERSION_NAME} api=${Build.VERSION.SDK_INT} device=${Build.MANUFACTURER} ${Build.MODEL} abi=${Build.SUPPORTED_ABIS.firstOrNull().orEmpty()}",
        )
        AppLog.i("BlblApp", "onCreate")
        // Keep onCreate strictly lightweight: no blocking disk scans, no WebView, no OmniCoreManager start.
        BiliClient.init(this)
        // Safety fallback in case a non-main Activity is launched directly.
        appScope.launch {
            delay(4_000L)
            triggerPostFirstFrameInit()
        }
    }

    /**
     * Runs non-critical hardware probes, cookie maintenance, emote warmup, and the
     * 3-second delayed 200 MB image cache check off the main thread once the first frame renders.
     */
    fun triggerPostFirstFrameInit() {
        if (!postFirstFrameStarted.compareAndSet(false, true)) return
        appScope.launch {
            runCatching { DeviceProfileEngine.init(this@BlblApp) }
                .onFailure { AppLog.w("BlblApp", "DeviceProfile init failed", it) }
            runCatching { AerialPrefs.applyFirstRunDeviceDefaultsIfNeeded(this@BlblApp) }
                .onFailure { AppLog.w("BlblApp", "First-run defaults failed", it) }
        }
        appScope.launch {
            runCatching { HdrCompatEngine.probeOnce(this@BlblApp) }
                .onFailure { AppLog.w("BlblApp", "HDR probe failed", it) }
        }
        appScope.launch {
            runCatching { WebCookieMaintainer.ensureDailyMaintenance() }
                .onFailure { AppLog.w("BlblApp", "daily maintenance failed", it) }
        }
        appScope.launch {
            runCatching { ReplyEmotePanelRepository.warmup(this@BlblApp) }
                .onFailure { AppLog.w("BlblApp", "reply emote warmup failed", it) }
        }
        // Check 200 MB image_cache cap ~3s after cold start on Dispatchers.IO.
        ImageCacheCleaner.checkAndCleanIfNeededAsync(this, delayMs = 3_000L)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        OmniCoreClient.trimMemory(level)
        if (OmniCoreManager.isLoaded()) {
            OmniCoreManager.trimMemory(level)
        }
    }

    companion object {
        @JvmStatic
        lateinit var instance: BlblApp
            private set

        fun onFirstFrameDrawn() {
            if (::instance.isInitialized) {
                instance.triggerPostFirstFrameInit()
            }
        }

        fun launchIo(block: suspend CoroutineScope.() -> Unit) {
            instance.appScope.launch(block = block)
        }
    }
}
