package blbl.cat3399.omni

import android.content.Context
import blbl.cat3399.aerial.ui.AerialPrefs
import blbl.cat3399.omni.provider.GuoDuoProvider
import blbl.cat3399.omni.provider.MyDvProvider
import blbl.cat3399.omni.provider.OmniPlatformProvider
import blbl.cat3399.omni.provider.YouTubeGoCoreProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Thin facade over [OmniProviderRegistry] dispatching platform requests to native Kotlin
 * providers (Douyin / Hongguo) or the Go Core adapter (YouTube) with zero duplicated routing logic.
 */
class OmniCoreClient(
    private val context: Context,
    private val httpClient: OkHttpClient = SHARED_HTTP_CLIENT,
) {
    companion object {
        /**
         * Forwards system memory trim signals only to already-initialized providers via
         * [OmniProviderRegistry]. Never lazily instantiates a provider or touches Go Core.
         */
        fun trimMemory(level: Int) {
            OmniProviderRegistry.trimMemory(level)
        }

        // Single shared OkHttpClient & connection pool across all screens and switches.
        // Generous readTimeout (45s) avoids clipping cold moejs / WebView signing over 127.0.0.1.
        val SHARED_HTTP_CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
                .retryOnConnectionFailure(true)
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(45, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .build()
        }
    }

    private fun provider(mode: String): OmniPlatformProvider =
        OmniProviderRegistry.resolve(context, mode, httpClient)

    private fun youTubeProvider(): YouTubeGoCoreProvider =
        OmniProviderRegistry.youTube(context, httpClient)

    suspend fun health(): Boolean = youTubeProvider().health()

    suspend fun setLocaleSilently(localeTag: String): Boolean =
        youTubeProvider().setLocaleSilently(localeTag)

    suspend fun getChannels(mode: String): List<OmniChannel> = withContext(Dispatchers.IO) {
        val langTag = AerialPrefs.getAppLanguage(context)
        OmniChannelLocalizer.localizeAll(provider(mode).getChannels(), langTag)
    }

    suspend fun getFeed(
        mode: String,
        channelId: String = "",
        cursor: String = "",
    ): Pair<List<OmniMediaItem>, String> = provider(mode).getFeed(channelId = channelId, cursor = cursor)

    suspend fun search(
        mode: String,
        query: String,
        cursor: String = "",
    ): Pair<List<OmniMediaItem>, String> = provider(mode).search(query = query, cursor = cursor)

    suspend fun play(
        mode: String,
        mediaId: String,
        episodeId: String = "",
        quality: String = "",
        audioTrack: String = "",
        playlistId: String = "",
    ): OmniPlaySession = provider(mode).play(
        mediaId = mediaId,
        episodeId = episodeId,
        quality = quality,
        audioTrack = audioTrack,
        playlistId = playlistId,
    )

    suspend fun closePlay(sessionId: String) {
        OmniProviderRegistry.resolveBySessionId(context, sessionId, httpClient)?.closePlay(sessionId)
    }

    suspend fun getComments(
        mode: String,
        mediaId: String,
        cursor: String = "",
    ): Pair<List<OmniComment>, String> = provider(mode).getComments(mediaId = mediaId, cursor = cursor)

    suspend fun getAuthStatus(): Map<String, OmniAuthStatus> = withContext(Dispatchers.IO) {
        val out = linkedMapOf<String, OmniAuthStatus>()
        if (OmniCoreManager.isLoaded()) {
            out.putAll(youTubeProvider().getAuthStatusMap())
        }
        runCatching { OmniProviderRegistry.guoDuo(context, httpClient).getAuthStatus() }
            .getOrNull()?.let { out[GuoDuoProvider.MODE] = it }
        runCatching { OmniProviderRegistry.myDv(context, httpClient).getAuthStatus() }
            .getOrNull()?.let { out[MyDvProvider.MODE] = it }
        out
    }

    suspend fun warmup(targets: List<String> = listOf("douyin", "hongguo")): Boolean = withContext(Dispatchers.IO) {
        val normalized = targets.map { OmniProviderRegistry.normalizeMode(it) }.distinct()
        val nativeModes = normalized.filter { it == GuoDuoProvider.MODE || it == MyDvProvider.MODE }
        val otherModes = normalized.filterNot { it == GuoDuoProvider.MODE || it == MyDvProvider.MODE }

        val nativeResults = nativeModes.map { mode ->
            runCatching { provider(mode).warmup() }.getOrDefault(false)
        }
        val otherOk = if (otherModes.isNotEmpty() && OmniCoreManager.isLoaded()) {
            youTubeProvider().warmupTargets(otherModes)
        } else {
            false
        }

        when {
            nativeModes.isNotEmpty() && otherModes.isEmpty() -> nativeResults.all { it }
            nativeModes.isEmpty() -> otherOk
            else -> nativeResults.any { it } || otherOk
        }
    }

    suspend fun preResolve(
        source: String,
        id: String,
        episodeId: String = "",
        quality: String = "",
    ): OmniPreResolveResult? = provider(source).preResolve(id = id, episodeId = episodeId, quality = quality)

    fun invalidatePlayCache(source: String, mediaId: String, episodeId: String = "") {
        runCatching { provider(source).invalidatePlayCache(mediaId = mediaId, episodeId = episodeId) }
    }

    suspend fun getYouTubeLibrary(
        section: String,
        cursor: String = "",
    ): OmniLibraryPage = youTubeProvider().getYouTubeLibrary(section = section, cursor = cursor)

    suspend fun reportYouTubeWatchtime(
        videoId: String,
        positionSec: Double,
        durationSec: Double,
        playing: Boolean,
        finished: Boolean = false,
    ): Boolean = youTubeProvider().reportYouTubeWatchtime(
        videoId = videoId,
        positionSec = positionSec,
        durationSec = durationSec,
        playing = playing,
        finished = finished,
    )

    suspend fun startQrLogin(mode: String): OmniQrSession = provider(mode).startQrLogin()

    suspend fun pollQrLogin(mode: String, sessionId: String): OmniQrPollResult =
        provider(mode).pollQrLogin(sessionId = sessionId)

    suspend fun importAuthCookies(mode: String, rawJson: String): OmniAuthStatus =
        provider(mode).importAuthCookies(rawJson)

    suspend fun logout(mode: String): Boolean = provider(mode).logout()

    suspend fun getAuthorFeed(
        mode: String,
        authorId: String,
        cursor: String = "",
    ): Pair<List<OmniMediaItem>, String> {
        if (authorId.isBlank()) throw IOException("缺少頻道 ID")
        return provider(mode).getAuthorFeed(authorId = authorId, cursor = cursor)
    }

    suspend fun getHubHistory(limit: Int = 60): List<OmniMediaItem> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        val merged = mutableListOf<OmniMediaItem>()
        runCatching { merged.addAll(OmniHistoryStore.listWatch(context, MyDvProvider.MODE)) }
        runCatching { merged.addAll(OmniProviderRegistry.guoDuo(context, httpClient).getHistory(limit)) }
        if (AerialPrefs.isYouTubeEnabled(context) && OmniCoreManager.isLoaded()) {
            runCatching { merged.addAll(youTubeProvider().getHistory(limit)) }
        }
        merged
            .sortedByDescending { it.watchedAtMs }
            .distinctBy { it.stableKey() }
            .take(limit)
    }

    suspend fun deleteHubHistory(mode: String = "") = withContext(Dispatchers.IO) {
        val normalized = OmniProviderRegistry.normalizeMode(mode)
        if (normalized.isNotBlank()) {
            provider(normalized).clearHistory()
            return@withContext
        }
        val enabled = AerialPrefs.getEnabledPlatforms(context)
        if (AerialPrefs.PLATFORM_DOUYIN in enabled) {
            OmniHistoryStore.clearWatch(context, MyDvProvider.MODE)
        }
        if (AerialPrefs.PLATFORM_HONGGUO in enabled) {
            OmniProviderRegistry.guoDuo(context, httpClient).clearHistory()
        }
        if (AerialPrefs.PLATFORM_YOUTUBE in enabled && OmniCoreManager.isLoaded()) {
            youTubeProvider().clearHistory()
        }
    }

    suspend fun reportPlayProgress(
        sessionId: String,
        item: OmniMediaItem,
        positionSec: Int,
        durationSec: Int,
        finished: Boolean = false,
        flush: Boolean = false,
    ) {
        val targetProvider = when {
            sessionId.startsWith("hg:") -> OmniProviderRegistry.guoDuo(context, httpClient)
            sessionId.startsWith("dy:") -> OmniProviderRegistry.myDv(context, httpClient)
            item.source.isNotBlank() -> provider(item.source)
            else -> return
        }
        targetProvider.reportPlayProgress(
            sessionId = sessionId,
            item = item,
            positionSec = positionSec,
            durationSec = durationSec,
            finished = finished,
            flush = flush,
        )
    }

    suspend fun getHongguoTrack(tab: String = "favorites"): List<OmniMediaItem> =
        OmniProviderRegistry.guoDuo(context, httpClient).getHongguoTrack(tab = tab)
}
