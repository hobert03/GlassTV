package blbl.cat3399.omni

import android.content.Context
import blbl.cat3399.omni.provider.GuoDuoProvider
import blbl.cat3399.omni.provider.MyDvProvider
import blbl.cat3399.omni.provider.OmniPlatformProvider
import blbl.cat3399.omni.provider.YouTubeGoCoreProvider
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Central lazy registry for Omni platform providers (native Kotlin providers and Go Core adapters).
 *
 * Guarantees strict on-demand isolation:
 * - Providers are instantiated only when their platform is explicitly accessed.
 * - [trimMemory] forwards memory pressure ONLY to already-initialized providers and never wakes
 *   unstarted providers or Go Core.
 */
object OmniProviderRegistry {
    private val providers = ConcurrentHashMap<String, OmniPlatformProvider>()

    fun normalizeMode(mode: String): String = mode.trim().lowercase(Locale.US)

    fun resolve(
        context: Context,
        mode: String,
        httpClient: OkHttpClient = OmniCoreClient.SHARED_HTTP_CLIENT,
    ): OmniPlatformProvider {
        val key = normalizeMode(mode).ifBlank { YouTubeGoCoreProvider.MODE }
        providers[key]?.let { return it }
        val appCtx = context.applicationContext
        return providers.computeIfAbsent(key) { resolvedKey ->
            when (resolvedKey) {
                GuoDuoProvider.MODE -> GuoDuoProvider(appCtx, httpClient)
                MyDvProvider.MODE -> MyDvProvider(appCtx, httpClient)
                YouTubeGoCoreProvider.MODE -> YouTubeGoCoreProvider(appCtx, httpClient, YouTubeGoCoreProvider.MODE)
                else -> YouTubeGoCoreProvider(appCtx, httpClient, resolvedKey)
            }
        }
    }

    fun resolveBySessionId(
        context: Context,
        sessionId: String,
        httpClient: OkHttpClient = OmniCoreClient.SHARED_HTTP_CLIENT,
    ): OmniPlatformProvider? {
        if (sessionId.isBlank()) return null
        return when {
            sessionId.startsWith("hg:") -> resolve(context, GuoDuoProvider.MODE, httpClient)
            sessionId.startsWith("dy:") -> resolve(context, MyDvProvider.MODE, httpClient)
            else -> resolve(context, YouTubeGoCoreProvider.MODE, httpClient)
        }
    }

    fun guoDuo(
        context: Context,
        httpClient: OkHttpClient = OmniCoreClient.SHARED_HTTP_CLIENT,
    ): GuoDuoProvider = resolve(context, GuoDuoProvider.MODE, httpClient) as GuoDuoProvider

    fun myDv(
        context: Context,
        httpClient: OkHttpClient = OmniCoreClient.SHARED_HTTP_CLIENT,
    ): MyDvProvider = resolve(context, MyDvProvider.MODE, httpClient) as MyDvProvider

    fun youTube(
        context: Context,
        httpClient: OkHttpClient = OmniCoreClient.SHARED_HTTP_CLIENT,
    ): YouTubeGoCoreProvider = resolve(context, YouTubeGoCoreProvider.MODE, httpClient) as YouTubeGoCoreProvider

    fun isInitialized(mode: String): Boolean = providers.containsKey(normalizeMode(mode))

    /**
     * Forwards system memory trim signals ONLY to already-initialized providers.
     * Never lazily instantiates a provider or wakes Go Core.
     */
    fun trimMemory(level: Int) {
        var trimmedGoCore = false
        for (provider in providers.values) {
            if (provider is YouTubeGoCoreProvider) {
                trimmedGoCore = true
            }
            runCatching { provider.trimMemory(level) }
        }
        if (!trimmedGoCore && OmniCoreManager.isLoaded()) {
            OmniCoreManager.trimMemory(level)
        }
    }
}
