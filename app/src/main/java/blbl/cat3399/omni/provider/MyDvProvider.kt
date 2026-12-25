package blbl.cat3399.omni.provider

import android.content.ComponentCallbacks2
import android.content.Context
import blbl.cat3399.omni.DouyinCookieTtlPolicy
import blbl.cat3399.omni.OmniAuthStatus
import blbl.cat3399.omni.OmniChannel
import blbl.cat3399.omni.OmniComment
import blbl.cat3399.omni.OmniHistoryStore
import blbl.cat3399.omni.OmniMediaItem
import blbl.cat3399.omni.OmniPerformanceProfile
import blbl.cat3399.omni.OmniPlaySession
import blbl.cat3399.omni.OmniPreResolveResult
import blbl.cat3399.omni.OmniQuality
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

/**
 * Pure-Kotlin Douyin client provider ported from `yangyu2004/myDV`.
 * Zero UI dependencies; reuses the shared OkHttpClient on Dispatchers.IO.
 */
class MyDvProvider(
    private val context: Context,
    private val httpClient: OkHttpClient,
) : OmniNativeProvider {

    companion object {
        const val MODE = "douyin"
        private const val PREF_FILE = "mydv_provider_prefs"
        private const val KEY_COOKIES = "cookie_header"
        private const val KEY_WEB_ID = "web_id"
        private const val KEY_SIGNED_IN = "signed_in"
        private const val KEY_ACCOUNT_NAME = "account_name"
        private const val KEY_ACCOUNT_HANDLE = "account_handle"
        private const val KEY_ACCOUNT_AVATAR = "account_avatar"
        private const val KEY_RECOMMEND_REFRESH = "recommend_refresh_idx"

        private const val USER_AGENT =
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val REPORT_USER_AGENT =
            "5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/117.0.0.0 Safari/537.36 Edg/117.0.2045.47"
        private const val ACCEPT_LANGUAGE = "zh-CN,zh;q=0.9,en;q=0.8"
        private const val SEC_CH_UA = "\"Not/A)Brand\";v=\"8\", \"Chromium\";v=\"126\", \"Google Chrome\";v=\"126\""
        private const val SEC_CH_UA_MOBILE = "?0"
        private const val SEC_CH_UA_PLATFORM = "\"macOS\""
        private const val DOUYIN_BASE = "https://www.douyin.com/"
        private const val TTWID_REGISTER_URL = "https://ttwid.bytedance.com/ttwid/union/register/"
        private const val MS_TOKEN_REPORT_URL = "https://mssdk.bytedance.com/web/report"
        private const val TTWID_REGISTRATION_BODY =
            """{"region":"cn","aid":1768,"needFid":false,"service":"www.ixigua.com","migrate_info":{"ticket":"","source":"node"},"cbUrlProtocol":"https","union":true}"""
        private const val MS_TOKEN_PAYLOAD_PREFIX =
            """{"magic":538969122,"version":1,"dataType":8,"strData":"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","tspFromClient":"""

        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val BASE_URL: HttpUrl = DOUYIN_BASE.toHttpUrl()
        private val SAFE_ID_REGEX = Regex("[A-Za-z0-9_-]{1,256}")
        private val COOKIE_NAME_REGEX = Regex("[A-Za-z0-9_!#$%&'*+.^`|~-]+")
        private val PROTECTED_SESSION_COOKIES = setOf("sessionid", "sessionid_ss", "sid_tt", "uid_tt", "uid_tt_ss")
        private val LOGIN_REQUIRED_CODES = setOf(8, 2096, 10008)
        private val VALID_MS_TOKEN_LENGTHS = setOf(120, 128)
        private val ALPHANUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        private val SECURE_RANDOM = SecureRandom()
        private val ABOGUS_ALPHABET = "Dkdpgh2ZmsQB80/MfvV36XI1R45-WUAlEixNLwoqYTOPuzKFjJnry79HbGcaStCe"
        private const val BROWSER_FINGERPRINT = "1536|742|1536|864|0|0|0|0|1536|864|1536|864|1536|742|24|24|MacIntel"

        private const val VIDEO_CACHE_MAX = 48
        private const val VIDEO_CACHE_MAX_LOW = 20
        private const val MAX_ACTIVE_SESSIONS = 16
        private const val MAX_ACTIVE_SESSIONS_LOW = 6
        private const val VIDEO_CACHE_TTL_MS = 10L * 60L * 1000L
        private const val KEY_COOKIE_BOOTSTRAPPED_AT_MS = "cookie_bootstrapped_at_ms"
        private const val MAX_EMPTY_BODY_RETRIES = 3
        private const val EMPTY_BODY_RETRY_DELAY_MS = 60L
        private const val MAX_LANDING_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)
    }

    override val mode: String = MODE

    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
    }

    private val sessionMutex = Mutex()
    private val sessionSeq = AtomicLong(1L)

    @Volatile
    private var cachedCookie: SessionCookie? = null

    @Volatile
    private var bootstrapped: Boolean = false

    @Volatile
    private var lastAuthRefreshMs: Long = 0L

    private val isLowPowerTier: Boolean by lazy {
        runCatching { OmniPerformanceProfile.resolve(context.applicationContext).isLowPowerTier }.getOrDefault(false)
    }
    private val maxVideoCache: Int
        get() = if (isLowPowerTier) VIDEO_CACHE_MAX_LOW else VIDEO_CACHE_MAX
    private val maxActiveSessions: Int
        get() = if (isLowPowerTier) MAX_ACTIVE_SESSIONS_LOW else MAX_ACTIVE_SESSIONS
    private val noRedirectClient: OkHttpClient by lazy {
        httpClient.newBuilder().followRedirects(false).build()
    }

    private val videoCacheLock = Any()
    private val videoCache = object : LinkedHashMap<String, CachedVideo>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedVideo>?): Boolean =
            size > maxVideoCache
    }

    private val activeSessions = LinkedHashMap<String, String>()

    override fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                synchronized(videoCacheLock) { videoCache.clear() }
                synchronized(activeSessions) {
                    val it = activeSessions.entries.iterator()
                    while (it.hasNext() && activeSessions.size > 2) {
                        it.next()
                        it.remove()
                    }
                }
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                val now = System.currentTimeMillis()
                val target = (maxVideoCache / 2).coerceAtLeast(4)
                synchronized(videoCacheLock) {
                    val iter = videoCache.entries.iterator()
                    while (iter.hasNext()) {
                        if (now - iter.next().value.cachedAtMs > VIDEO_CACHE_TTL_MS) {
                            iter.remove()
                        }
                    }
                    val trimIter = videoCache.entries.iterator()
                    while (trimIter.hasNext() && videoCache.size > target) {
                        trimIter.next()
                        trimIter.remove()
                    }
                }
                synchronized(activeSessions) {
                    val it = activeSessions.entries.iterator()
                    while (it.hasNext() && activeSessions.size > 4) {
                        it.next()
                        it.remove()
                    }
                }
            }
        }
    }

    override suspend fun warmup(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            ensureSessionCookie()
            true
        }.getOrDefault(false)
    }

    override suspend fun getChannels(): List<OmniChannel> = listOf(
        OmniChannel(id = "recommend", name = "推薦"),
    )

    override suspend fun getFeed(
        channelId: String,
        cursor: String,
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
        if (channelId.startsWith("author:")) {
            val authorId = channelId.removePrefix("author:").trim()
            return@withContext getAuthorFeed(authorId = authorId, cursor = cursor)
        }
        val cookie = ensureSessionCookie()
        val refreshIndex = cursor.toLongOrNull()?.takeIf { it > 0L }
            ?: nextRecommendRefreshIndex()
        val params = linkedMapOf(
            "tag_id" to "",
            "share_aweme_id" to "",
            "live_insert_type" to "",
            "count" to "20",
            "refresh_index" to refreshIndex.toString(),
            "video_type_select" to "1",
            "aweme_pc_rec_raw_data" to """{"is_client":false,"ff_danmaku_status":1,"danmaku_switch_status":1,"is_auto_play":0,"is_full_screen":0,"is_full_webscreen":0,"is_mute":0,"is_speed":1,"is_visible":1,"related_recommend":1}""",
        )
        val json = executeSignedGet(
            path = "/aweme/v1/web/tab/feed/",
            parameters = params,
            cookie = cookie,
            referer = "https://www.douyin.com/?recommend=1",
        )
        val arr = json.optJSONArray("aweme_list") ?: JSONArray()
        val items = parseAndCacheAwemeList(arr)
        val hasMore = json.optInt("has_more", 1) != 0 || items.isNotEmpty()
        val nextCursor = if (hasMore) (refreshIndex + 1L).toString() else ""
        items to nextCursor
    }

    override suspend fun search(
        query: String,
        cursor: String,
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList<OmniMediaItem>() to ""
        val cookie = ensureSessionCookie()
        val offset = cursor.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val referer = "https://www.douyin.com/search/${encode(clean)}?type=general"
        val params = linkedMapOf(
            "search_channel" to "aweme_general",
            "enable_history" to "0",
            "keyword" to clean,
            "query_correct_type" to "1",
            "offset" to offset.toString(),
            "count" to "15",
            "need_filter_settings" to "0",
            "list_type" to "single",
        )
        val json = executeSignedGet(
            path = "/aweme/v1/web/general/search/single/",
            parameters = params,
            cookie = cookie,
            referer = referer,
        )
        val items = mutableListOf<OmniMediaItem>()
        json.optJSONArray("data")?.let { dataArr ->
            for (i in 0 until dataArr.length()) {
                val entry = dataArr.optJSONObject(i) ?: continue
                val aweme = entry.optJSONObject("aweme_info") ?: continue
                parseAndCacheAweme(aweme)?.let(items::add)
            }
        }
        if (items.isEmpty()) {
            json.optJSONArray("aweme_list")?.let { arr ->
                items.addAll(parseAndCacheAwemeList(arr))
            }
        }
        val hasMore = json.optInt("has_more", 0) != 0
        val nextOffset = json.optLong("cursor", offset + items.size.toLong())
        val nextCursor = if (hasMore && nextOffset > offset) nextOffset.toString() else ""
        items to nextCursor
    }

    override suspend fun getAuthorFeed(
        authorId: String,
        cursor: String,
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
        val secUid = authorId.trim()
        if (secUid.isEmpty() || !SAFE_ID_REGEX.matches(secUid)) {
            throw IOException("無效的抖音作者 ID")
        }
        val cookie = ensureSessionCookie()
        val maxCursor = cursor.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val params = linkedMapOf(
            "sec_user_id" to secUid,
            "count" to "20",
            "max_cursor" to maxCursor.toString(),
            "locate_query" to "false",
            "show_live_replay_strategy" to "1",
            "need_time_list" to if (maxCursor == 0L) "1" else "0",
            "time_list_query" to "0",
            "publish_video_strategy_type" to "2",
        )
        val json = executeSignedGet(
            path = "/aweme/v1/web/aweme/post/",
            parameters = params,
            cookie = cookie,
            referer = "https://www.douyin.com/user/$secUid",
        )
        val arr = json.optJSONArray("aweme_list") ?: JSONArray()
        val items = parseAndCacheAwemeList(arr)
        val hasMore = json.optInt("has_more", 0) != 0
        val next = json.optLong("max_cursor", json.optLong("cursor", 0L))
        val nextCursor = if (hasMore && next > 0L) next.toString() else ""
        items to nextCursor
    }

    override suspend fun preResolve(
        id: String,
        episodeId: String,
        quality: String,
    ): OmniPreResolveResult? = withContext(Dispatchers.IO) {
        if (id.isBlank()) return@withContext null
        runCatching {
            val fromCache = getCachedVideo(id)
            val video = fromCache ?: fetchVideoDetail(id)
            val url = selectBestUrl(video, quality) ?: return@runCatching null
            val cookie = loadCookie()
            OmniPreResolveResult(
                cached = fromCache != null,
                source = MODE,
                id = id,
                episodeId = episodeId,
                streamUrl = url,
                streamType = guessStreamType(url),
                headers = buildPlaybackHeaders(id, cookie),
            )
        }.getOrNull()
    }

    override fun invalidatePlayCache(mediaId: String, episodeId: String) {
        val key = mediaId.trim()
        if (key.isEmpty()) return
        synchronized(videoCacheLock) {
            videoCache.remove(key)
        }
    }

    override suspend fun play(
        mediaId: String,
        episodeId: String,
        quality: String,
        audioTrack: String,
        playlistId: String,
    ): OmniPlaySession = withContext(Dispatchers.IO) {
        val id = mediaId.trim()
        if (id.isEmpty()) throw IOException("缺少抖音影片 ID")
        val cookie = ensureSessionCookie()
        val cached = getCachedVideo(id)
        val video = if (cached != null && cached.urls.isNotEmpty()) {
            cached
        } else {
            fetchVideoDetail(id)
        }
        val selectedUrl = selectBestUrl(video, quality)
            ?: throw IOException("未取得可播放的抖音串流地址")
        val sid = "dy:$id:${sessionSeq.getAndIncrement()}"
        synchronized(activeSessions) {
            if (activeSessions.size > maxActiveSessions) {
                val oldestKey = activeSessions.entries.firstOrNull()?.key
                if (oldestKey != null) activeSessions.remove(oldestKey)
            }
            activeSessions[sid] = id
        }
        val headers = buildPlaybackHeaders(id, cookie)
        val qualities = buildQualityOptions(video, selectedUrl)
        val isVertical = if (video.width > 0 && video.height > 0) video.height >= video.width else true
        OmniPlaySession(
            sessionId = sid,
            streamUrl = selectedUrl,
            streamType = guessStreamType(selectedUrl),
            author = video.author,
            authorId = video.authorId,
            authorAvatar = video.authorAvatar,
            subtitle = video.title,
            headers = headers,
            qualities = qualities,
            isVertical = isVertical,
        )
    }

    override suspend fun closePlay(sessionId: String) {
        if (sessionId.isBlank()) return
        synchronized(activeSessions) {
            activeSessions.remove(sessionId)
        }
    }

    override suspend fun getComments(
        mediaId: String,
        cursor: String,
    ): Pair<List<OmniComment>, String> = withContext(Dispatchers.IO) {
        val id = mediaId.trim()
        if (id.isEmpty() || !SAFE_ID_REGEX.matches(id)) {
            return@withContext emptyList<OmniComment>() to ""
        }
        val cookie = ensureSessionCookie()
        val offset = cursor.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        val params = linkedMapOf(
            "aweme_id" to id,
            "cursor" to offset.toString(),
            "count" to "20",
            "item_type" to "0",
        )
        val json = executeSignedGet(
            path = "/aweme/v1/web/comment/list/",
            parameters = params,
            cookie = cookie,
            referer = "https://www.douyin.com/video/$id",
        )
        val arr = json.optJSONArray("comments") ?: JSONArray()
        val out = buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val text = obj.optString("text", "").trim()
                if (text.isEmpty()) continue
                val user = obj.optJSONObject("user")
                val author = user?.optString("nickname", "").orEmpty().ifBlank { "抖音用戶" }
                val createTime = obj.optLong("create_time", 0L)
                add(
                    OmniComment(
                        id = obj.optString("cid", i.toString()),
                        author = author,
                        content = text,
                        likeCount = obj.optLong("digg_count", 0L),
                        timeText = formatRelativeTime(createTime),
                    ),
                )
            }
        }
        val hasMore = json.optInt("has_more", 0) != 0
        val next = json.optLong("cursor", offset + out.size.toLong())
        val nextCursor = if (hasMore && next > offset) next.toString() else ""
        out to nextCursor
    }

    override suspend fun getAuthStatus(): OmniAuthStatus = withContext(Dispatchers.IO) {
        val cookie = loadCookie()
        val hasSession = hasLoginCookie(cookie)
        if (!hasSession) {
            return@withContext OmniAuthStatus(
                mode = MODE,
                signedIn = false,
                canQr = false,
                canImport = true,
            )
        }
        val now = System.currentTimeMillis()
        var name = prefs.getString(KEY_ACCOUNT_NAME, "").orEmpty()
        var handle = prefs.getString(KEY_ACCOUNT_HANDLE, "").orEmpty()
        var avatar = prefs.getString(KEY_ACCOUNT_AVATAR, "").orEmpty()
        if (name.isBlank() || now - lastAuthRefreshMs > 5L * 60L * 1000L) {
            val profile = runCatching {
                executeSignedGet(
                    path = "/aweme/v1/web/user/profile/self/",
                    parameters = emptyMap(),
                    cookie = cookie,
                    referer = "https://www.douyin.com/user/self",
                )
            }.getOrNull()
            val user = profile?.optJSONObject("user")
            if (user != null) {
                name = user.optString("nickname", name)
                handle = user.optString("unique_id", user.optString("short_id", handle))
                avatar = extractFirstUrl(user.optJSONObject("avatar_thumb"))
                    .ifBlank { extractFirstUrl(user.optJSONObject("avatar_medium")) }
                    .ifBlank { avatar }
                lastAuthRefreshMs = now
                prefs.edit()
                    .putBoolean(KEY_SIGNED_IN, true)
                    .putString(KEY_ACCOUNT_NAME, name)
                    .putString(KEY_ACCOUNT_HANDLE, handle)
                    .putString(KEY_ACCOUNT_AVATAR, avatar)
                    .apply()
            }
        }
        OmniAuthStatus(
            mode = MODE,
            signedIn = true,
            account = name.ifBlank { handle.ifBlank { "抖音帳號" } },
            canQr = false,
            canImport = true,
            accountName = name,
            handle = handle,
            avatarUrl = avatar,
            membershipTier = "FREE",
        )
    }

    override suspend fun importAuthCookies(rawJson: String): OmniAuthStatus = withContext(Dispatchers.IO) {
        val parsed = parseImportedCookies(rawJson)
        if (parsed.isEmpty) {
            throw IOException("未偵測到有效的抖音 Cookie")
        }
        sessionMutex.withLock {
            var merged = loadCookie().mergeFrom(parsed)
            if (merged.getValue("s_v_web_id").isNullOrBlank()) {
                merged = merged.withValue("s_v_web_id", createVerifyFingerprint())
            }
            saveCookie(merged)
            bootstrapped = false
            lastAuthRefreshMs = 0L
        }
        // Best-effort bootstrap so ttwid / msToken / webId are populated.
        runCatching { ensureSessionCookie(forceRefresh = true) }
        val status = getAuthStatus()
        if (!status.signedIn && !hasLoginCookie(loadCookie())) {
            throw IOException("Cookie 缺少 sessionid，請重新登入後再匯入")
        }
        status
    }

    override suspend fun logout(): Boolean = withContext(Dispatchers.IO) {
        sessionMutex.withLock {
            cachedCookie = SessionCookie.EMPTY
            bootstrapped = false
            lastAuthRefreshMs = 0L
            prefs.edit()
                .remove(KEY_COOKIES)
                .remove(KEY_WEB_ID)
                .remove(KEY_SIGNED_IN)
                .remove(KEY_ACCOUNT_NAME)
                .remove(KEY_ACCOUNT_HANDLE)
                .remove(KEY_ACCOUNT_AVATAR)
                .apply()
        }
        synchronized(videoCacheLock) { videoCache.clear() }
        true
    }

    fun recordWatchProgress(
        item: OmniMediaItem,
        positionSec: Int,
        durationSec: Int,
    ) {
        if (item.id.isBlank()) return
        val stamped = item.copy(
            source = MODE,
            progressSec = positionSec.coerceAtLeast(0),
            durationSec = if (durationSec > 0) durationSec else item.durationSec,
            watchedAtMs = System.currentTimeMillis(),
        )
        runCatching { OmniHistoryStore.recordWatch(context, stamped) }
    }

    override suspend fun reportPlayProgress(
        sessionId: String,
        item: OmniMediaItem,
        positionSec: Int,
        durationSec: Int,
        finished: Boolean,
        flush: Boolean,
    ) {
        recordWatchProgress(item = item, positionSec = positionSec, durationSec = durationSec)
    }

    override suspend fun getHistory(limit: Int): List<OmniMediaItem> =
        if (limit <= 0) emptyList() else OmniHistoryStore.listWatch(context, MODE).take(limit)

    override suspend fun clearHistory() {
        OmniHistoryStore.clearWatch(context, MODE)
    }

    private suspend fun fetchVideoDetail(awemeId: String): CachedVideo {
        if (!SAFE_ID_REGEX.matches(awemeId)) {
            throw IOException("無效的抖音影片 ID")
        }
        val cookie = ensureSessionCookie()
        val json = executeSignedGet(
            path = "/aweme/v1/web/aweme/detail/",
            parameters = mapOf("aweme_id" to awemeId),
            cookie = cookie,
            referer = "https://www.douyin.com/video/$awemeId",
        )
        val detail = json.optJSONObject("aweme_detail")
            ?: throw IOException("抖音影片不存在或已失效")
        val cached = extractCachedVideo(detail)
            ?: throw IOException("未取得抖音影片播放位址")
        putCachedVideo(cached)
        return cached
    }

    private fun parseAndCacheAwemeList(arr: JSONArray): List<OmniMediaItem> {
        val out = ArrayList<OmniMediaItem>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseAndCacheAweme(obj)?.let(out::add)
        }
        return out
    }

    private fun parseAndCacheAweme(obj: JSONObject): OmniMediaItem? {
        val id = obj.optString("aweme_id", "").trim()
        if (id.isEmpty()) return null
        val awemeType = obj.optInt("aweme_type", 0)
        // Skip pure image gallery posts that carry no video stream
        if (awemeType == 68) return null
        val cached = extractCachedVideo(obj) ?: return null
        if (cached.urls.isEmpty()) return null
        putCachedVideo(cached)
        val stats = obj.optJSONObject("statistics")
        val likes = stats?.optLong("digg_count", 0L) ?: 0L
        val isVertical = cached.height <= 0 || cached.width <= 0 || cached.height >= cached.width
        return OmniMediaItem(
            source = MODE,
            id = id,
            title = cached.title.ifBlank { "抖音影片" },
            author = cached.author,
            authorId = cached.authorId,
            subtitle = if (likes > 0L) "${formatCount(likes)} 讚" else cached.author,
            badge = if (cached.durationSec > 0) formatDuration(cached.durationSec) else "",
            cover = cached.cover,
            durationSec = cached.durationSec,
            isVertical = isVertical,
            aspect = if (isVertical) "9:16" else "16:9",
        )
    }

    private fun extractCachedVideo(obj: JSONObject): CachedVideo? {
        val id = obj.optString("aweme_id", "").trim()
        if (id.isEmpty()) return null
        val video = obj.optJSONObject("video") ?: return null
        val authorObj = obj.optJSONObject("author")
        val author = authorObj?.optString("nickname", "").orEmpty()
        val authorId = authorObj?.optString("sec_uid", "").orEmpty()
        val authorAvatar = extractFirstUrl(authorObj?.optJSONObject("avatar_thumb"))
        val cover = extractFirstUrl(video.optJSONObject("cover"))
            .ifBlank { extractFirstUrl(video.optJSONObject("origin_cover")) }
            .ifBlank { extractFirstUrl(video.optJSONObject("dynamic_cover")) }
        val durationMs = video.optLong("duration", 0L)
        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt().coerceAtLeast(1) else 0
        val width = video.optInt("width", 0)
        val height = video.optInt("height", 0)

        val candidates = ArrayList<VideoCandidate>()
        // 1. Prefer explicit bit_rate entries
        video.optJSONArray("bit_rate")?.let { brArr ->
            for (i in 0 until brArr.length()) {
                val br = brArr.optJSONObject(i) ?: continue
                val gear = br.optString("gear_name", "")
                val isHevc = br.optInt("is_bytevc1", 0) > 0
                val h264Obj = br.optJSONObject("play_addr_h264")
                val playObj = br.optJSONObject("play_addr")
                extractUrls(h264Obj).forEach { url ->
                    candidates.add(VideoCandidate(url = url, gear = gear, isHevc = false, width = h264Obj?.optInt("width", width) ?: width, height = h264Obj?.optInt("height", height) ?: height))
                }
                extractUrls(playObj).forEach { url ->
                    candidates.add(VideoCandidate(url = url, gear = gear, isHevc = isHevc, width = playObj?.optInt("width", width) ?: width, height = playObj?.optInt("height", height) ?: height))
                }
            }
        }
        // 2. Fallback to top-level play_addr_h264 and play_addr
        video.optJSONObject("play_addr_h264")?.let { h264 ->
            extractUrls(h264).forEach { url ->
                candidates.add(VideoCandidate(url = url, gear = "default", isHevc = false, width = h264.optInt("width", width), height = h264.optInt("height", height)))
            }
        }
        video.optJSONObject("play_addr")?.let { pa ->
            extractUrls(pa).forEach { url ->
                candidates.add(VideoCandidate(url = url, gear = "default", isHevc = false, width = pa.optInt("width", width), height = pa.optInt("height", height)))
            }
        }
        val deduped = LinkedHashMap<String, VideoCandidate>()
        for (c in candidates) {
            val clean = c.url.trim()
            if (clean.isEmpty()) continue
            if (!deduped.containsKey(clean)) {
                deduped[clean] = c.copy(url = clean)
            }
        }
        val ordered = deduped.values.sortedWith(
            compareBy<VideoCandidate>(
                { if (it.isHevc) 1 else 0 },
                { urlPriority(it.url) },
            ),
        )
        return CachedVideo(
            id = id,
            title = obj.optString("desc", "").trim(),
            author = author,
            authorId = authorId,
            authorAvatar = authorAvatar,
            cover = cover,
            durationSec = durationSec,
            width = width,
            height = height,
            urls = ordered,
            cachedAtMs = System.currentTimeMillis(),
        )
    }

    private fun selectBestUrl(video: CachedVideo, quality: String): String? {
        if (video.urls.isEmpty()) return null
        val q = quality.trim().lowercase(Locale.US)
        if (q.isEmpty() || q == "auto") {
            return video.urls.first().url
        }
        val token = when {
            q.contains("1080") -> "1080"
            q.contains("720") -> "720"
            q.contains("540") -> "540"
            q.contains("480") -> "480"
            else -> q
        }
        val matched = video.urls.firstOrNull { it.gear.contains(token, ignoreCase = true) }
        return (matched ?: video.urls.first()).url
    }

    private fun buildQualityOptions(video: CachedVideo, activeUrl: String): List<OmniQuality> {
        val tiers = linkedMapOf<String, String>()
        tiers["auto"] = "自動"
        for (c in video.urls) {
            val g = c.gear.lowercase(Locale.US)
            when {
                g.contains("1080") -> tiers["1080"] = "1080P"
                g.contains("720") -> tiers["720"] = "720P"
                g.contains("540") -> tiers["540"] = "540P"
                g.contains("480") -> tiers["480"] = "480P"
            }
        }
        val activeGear = video.urls.firstOrNull { it.url == activeUrl }?.gear?.lowercase(Locale.US).orEmpty()
        val activeId = when {
            activeGear.contains("1080") -> "1080"
            activeGear.contains("720") -> "720"
            activeGear.contains("540") -> "540"
            activeGear.contains("480") -> "480"
            else -> "auto"
        }
        return tiers.map { (id, label) ->
            OmniQuality(id = id, label = label, active = id == activeId)
        }
    }

    private fun buildPlaybackHeaders(videoId: String, cookie: SessionCookie): Map<String, String> =
        buildMap {
            put("User-Agent", USER_AGENT)
            put("Referer", if (videoId.isNotBlank()) "https://www.douyin.com/video/$videoId" else DOUYIN_BASE)
            if (!cookie.isEmpty) {
                put("Cookie", cookie.toRequestHeader())
            }
        }

    private fun urlPriority(url: String): Int {
        val isHttps = url.startsWith("https://", ignoreCase = true)
        val isDouyinGateway = url.contains("douyin.com", ignoreCase = true) &&
            !url.contains("douyinvod", ignoreCase = true)
        return when {
            isHttps && isDouyinGateway -> 0
            isHttps -> 1
            isDouyinGateway -> 2
            else -> 3
        }
    }

    private fun guessStreamType(url: String): String {
        val lower = url.lowercase(Locale.US)
        return when {
            lower.contains(".m3u8") -> "hls"
            lower.contains(".mpd") -> "dash"
            else -> "mp4"
        }
    }

    private fun getCachedVideo(id: String): CachedVideo? = synchronized(videoCacheLock) {
        val entry = videoCache[id] ?: return null
        if (System.currentTimeMillis() - entry.cachedAtMs > VIDEO_CACHE_TTL_MS) {
            videoCache.remove(id)
            return null
        }
        entry
    }

    private fun putCachedVideo(video: CachedVideo) {
        synchronized(videoCacheLock) {
            videoCache[video.id] = video
        }
    }

    private fun nextRecommendRefreshIndex(): Long {
        val cur = prefs.getLong(KEY_RECOMMEND_REFRESH, 1L).coerceAtLeast(1L)
        prefs.edit().putLong(KEY_RECOMMEND_REFRESH, (cur % 999L) + 1L).apply()
        return cur
    }

    private suspend fun ensureSessionCookie(forceRefresh: Boolean = false): SessionCookie {
        val current = loadCookie()
        val nowMs = System.currentTimeMillis()
        val persistedAtMs = prefs.getLong(KEY_COOKIE_BOOTSTRAPPED_AT_MS, 0L)
        if (!forceRefresh) {
            if (bootstrapped && !current.getValue("ttwid").isNullOrBlank()) {
                return current
            }
            if (DouyinCookieTtlPolicy.isGuestCookieFresh(
                    bootstrappedAtMs = persistedAtMs,
                    nowMs = nowMs,
                    hasTtwid = !current.getValue("ttwid").isNullOrBlank(),
                    hasVerifyFp = !current.getValue("s_v_web_id").isNullOrBlank(),
                    hasMsToken = !current.getValue("msToken").isNullOrBlank(),
                )
            ) {
                bootstrapped = true
                return current
            }
        }
        return sessionMutex.withLock {
            val latest = loadCookie()
            val lockNowMs = System.currentTimeMillis()
            val lockPersistedAtMs = prefs.getLong(KEY_COOKIE_BOOTSTRAPPED_AT_MS, 0L)
            if (!forceRefresh) {
                if (bootstrapped && !latest.getValue("ttwid").isNullOrBlank()) {
                    return latest
                }
                if (DouyinCookieTtlPolicy.isGuestCookieFresh(
                        bootstrappedAtMs = lockPersistedAtMs,
                        nowMs = lockNowMs,
                        hasTtwid = !latest.getValue("ttwid").isNullOrBlank(),
                        hasVerifyFp = !latest.getValue("s_v_web_id").isNullOrBlank(),
                        hasMsToken = !latest.getValue("msToken").isNullOrBlank(),
                    )
                ) {
                    bootstrapped = true
                    return latest
                }
            }
            val next = bootstrapCookie(latest)
            saveCookie(next)
            prefs.edit().putLong(KEY_COOKIE_BOOTSTRAPPED_AT_MS, System.currentTimeMillis()).apply()
            bootstrapped = true
            next
        }
    }

    private suspend fun bootstrapCookie(original: SessionCookie): SessionCookie {
        var cookie = original
        if (cookie.getValue("s_v_web_id").isNullOrBlank()) {
            cookie = cookie.withValue("s_v_web_id", createVerifyFingerprint())
        }
        if (cookie.getValue("ttwid").isNullOrBlank()) {
            registerTtwid()?.let { cookie = cookie.withValue("ttwid", it) }
        }
        val responseCookieNames = mutableSetOf<String>()
        var target: HttpUrl = "https://www.douyin.com/?recommend=1".toHttpUrl()
        runCatching {
            repeat(MAX_LANDING_REDIRECTS + 1) { attempt ->
                val reqBuilder = Request.Builder()
                    .url(target)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", ACCEPT_LANGUAGE)
                    .header("Sec-CH-UA", SEC_CH_UA)
                    .header("Sec-CH-UA-Mobile", SEC_CH_UA_MOBILE)
                    .header("Sec-CH-UA-Platform", SEC_CH_UA_PLATFORM)
                    .header("Sec-Fetch-Dest", "document")
                    .header("Sec-Fetch-Mode", "navigate")
                    .header("Sec-Fetch-Site", if (attempt == 0) "none" else "same-origin")
                    .header("Sec-Fetch-User", "?1")
                    .header("Upgrade-Insecure-Requests", "1")
                if (!cookie.isEmpty) {
                    reqBuilder.header("Cookie", cookie.toRequestHeader())
                }
                val nextUrl: HttpUrl? = noRedirectClient.newCall(reqBuilder.build()).execute().use { resp ->
                    val received = Cookie.parseAll(resp.request.url, resp.headers)
                    val now = System.currentTimeMillis()
                    for (c in received) {
                        if (!c.matches(resp.request.url)) continue
                        if (c.expiresAt <= now) {
                            if (c.name !in PROTECTED_SESSION_COOKIES) {
                                cookie = cookie.withoutValue(c.name)
                                responseCookieNames.add(c.name)
                            }
                        } else if (c.value.isNotBlank()) {
                            cookie = cookie.withValue(c.name, c.value)
                            responseCookieNames.add(c.name)
                        }
                    }
                    if (resp.code in REDIRECT_CODES) {
                        val loc = resp.header("Location") ?: return@use null
                        val resolved = target.resolve(loc)
                        if (resolved != null && resolved.host == target.host) resolved else null
                    } else {
                        if (resp.isSuccessful) {
                            val html = resp.body?.string().orEmpty().take(512 * 1024)
                            cookie = extractIdentifiersFromHtml(cookie, html, responseCookieNames)
                        }
                        null
                    }
                }
                if (nextUrl == null) return@runCatching
                target = nextUrl
            }
        }
        if ("msToken" !in responseCookieNames) {
            val live = fetchLiveMsToken()
            if (live != null) {
                cookie = cookie.withValue("msToken", live)
            } else if (cookie.getValue("msToken").isNullOrBlank()) {
                cookie = cookie.withValue("msToken", generateFallbackMsToken())
            }
        }
        return cookie
    }

    private fun registerTtwid(): String? = runCatching {
        val req = Request.Builder()
            .url(TTWID_REGISTER_URL)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", ACCEPT_LANGUAGE)
            .header("Sec-CH-UA", SEC_CH_UA)
            .header("Sec-CH-UA-Mobile", SEC_CH_UA_MOBILE)
            .header("Sec-CH-UA-Platform", SEC_CH_UA_PLATFORM)
            .header("Sec-Fetch-Dest", "empty")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Site", "cross-site")
            .header("Origin", "https://www.douyin.com")
            .header("Referer", DOUYIN_BASE)
            .post(TTWID_REGISTRATION_BODY.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val url = TTWID_REGISTER_URL.toHttpUrl()
        val now = System.currentTimeMillis()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val fromCookie = Cookie.parseAll(url, resp.headers)
                .firstOrNull { it.name == "ttwid" && it.value.isNotBlank() && it.expiresAt > now }
                ?.value
            if (!fromCookie.isNullOrBlank()) return@use fromCookie
            val raw = resp.body?.string().orEmpty()
            runCatching { JSONObject(raw).optString("ttwid", "").takeIf { it.isNotBlank() } }.getOrNull()
        }
    }.getOrNull()

    private fun fetchLiveMsToken(): String? = runCatching {
        val bodyJson = "$MS_TOKEN_PAYLOAD_PREFIX${System.currentTimeMillis() / 1000L}}"
        val req = Request.Builder()
            .url(MS_TOKEN_REPORT_URL)
            .header("User-Agent", REPORT_USER_AGENT)
            .header("Content-Type", "application/json")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val url = MS_TOKEN_REPORT_URL.toHttpUrl()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            Cookie.parseAll(url, resp.headers)
                .firstOrNull { it.name == "msToken" && it.value.length in VALID_MS_TOKEN_LENGTHS }
                ?.value
        }
    }.getOrNull()

    private fun extractIdentifiersFromHtml(
        cookie: SessionCookie,
        html: String,
        responseCookieNames: Set<String>,
    ): SessionCookie {
        var result = cookie
        for (name in listOf("msToken", "odin_tt")) {
            if (name !in responseCookieNames && result.getValue(name).isNullOrBlank()) {
                findJsonString(html, name)?.let { candidate ->
                    if (candidate.isNotBlank() && ';' !in candidate) {
                        result = runCatching { result.withValue(name, candidate) }.getOrElse { result }
                    }
                }
            }
        }
        if (result.webId == null) {
            val id = findJsonString(html, "user_unique_id")
                ?: findJsonString(html.replace("\\\"", "\""), "user_unique_id")
            if (id != null && id.matches(Regex("[0-9]{1,64}"))) {
                result = result.withWebId(id)
            }
        }
        return result
    }

    private fun findJsonString(html: String, field: String): String? {
        val regex = Regex("\"${Regex.escape(field)}\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.){1,512})\"")
        return regex.find(html)?.groupValues?.getOrNull(1)
    }

    private suspend fun executeSignedGet(
        path: String,
        parameters: Map<String, String>,
        cookie: SessionCookie,
        referer: String,
    ): JSONObject {
        var lastError: Throwable? = null
        for (attempt in 0..MAX_EMPTY_BODY_RETRIES) {
            val req = buildSignedGetRequest(path, parameters, cookie, referer)
            try {
                val result = httpClient.newCall(req).execute().use { resp ->
                    absorbCookies(resp.request.url, resp.headers)
                    if (!resp.isSuccessful) {
                        throw IOException("抖音 API HTTP ${resp.code}")
                    }
                    val raw = resp.body?.string().orEmpty()
                    if (raw.isBlank()) return@use null
                    val json = JSONObject(raw)
                    val statusCode = json.optInt("status_code", 0)
                    if (statusCode in LOGIN_REQUIRED_CODES) {
                        throw IOException("抖音需要登入或風控驗證 (code=$statusCode)")
                    }
                    if (statusCode != 0) {
                        val msg = json.optString("status_msg", "").trim()
                        throw IOException(
                            if (msg.isNotEmpty()) "抖音 API 錯誤: $msg (code=$statusCode)"
                            else "抖音 API 錯誤 (code=$statusCode)",
                        )
                    }
                    json
                }
                if (result != null) return result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt == MAX_EMPTY_BODY_RETRIES) throw e
            }
            if (attempt < MAX_EMPTY_BODY_RETRIES) {
                delay(EMPTY_BODY_RETRY_DELAY_MS)
            }
        }
        throw (lastError ?: IOException("抖音返回空白回應"))
    }

    private fun buildSignedGetRequest(
        path: String,
        parameters: Map<String, String>,
        cookie: SessionCookie,
        referer: String,
    ): Request {
        val common = createCommonParameters()
        mapOf(
            "dy_swidth" to "screen_width",
            "dy_sheight" to "screen_height",
            "device_web_cpu_core" to "cpu_core_num",
            "device_web_memory_size" to "device_memory",
        ).forEach { (cookieKey, paramKey) ->
            cookie.getValue(cookieKey)?.let { common[paramKey] = it }
        }
        cookie.getValue("s_v_web_id")?.let {
            common["verifyFp"] = it
            common["fp"] = it
        }
        cookie.getValue("UIFID")?.let { common["uifid"] = it }
        cookie.webId?.let { common["webid"] = it }
        val msToken = cookie.getValue("msToken").orEmpty()

        val query = LinkedHashMap(common)
        query.putAll(parameters)
        query["msToken"] = msToken
        query["a_bogus"] = signABogus("GET", query)

        val url = BASE_URL.newBuilder()
            .encodedPath(path)
            .encodedQuery(encodeParameters(query))
            .build()
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Referer", referer)
            .header("Accept", "application/json, text/plain, */*")
            .header("Accept-Language", ACCEPT_LANGUAGE)
            .header("Sec-CH-UA", SEC_CH_UA)
            .header("Sec-CH-UA-Mobile", SEC_CH_UA_MOBILE)
            .header("Sec-CH-UA-Platform", SEC_CH_UA_PLATFORM)
            .header("Sec-Fetch-Site", "same-origin")
            .header("Sec-Fetch-Mode", "cors")
            .header("Sec-Fetch-Dest", "empty")
            .header("x-tt-argus", "1")
        if (!cookie.isEmpty) {
            builder.header("Cookie", cookie.toRequestHeader())
        }
        return builder.build()
    }

    private fun absorbCookies(url: HttpUrl, headers: okhttp3.Headers) {
        val received = runCatching { Cookie.parseAll(url, headers).filter { it.matches(url) } }
            .getOrDefault(emptyList())
        if (received.isEmpty()) return
        val now = System.currentTimeMillis()
        var current = loadCookie()
        var changed = false
        for (c in received) {
            if (c.expiresAt <= now) {
                if (c.name !in PROTECTED_SESSION_COOKIES && current.getValue(c.name) != null) {
                    current = current.withoutValue(c.name)
                    changed = true
                }
            } else if (c.value.isNotBlank() && current.getValue(c.name) != c.value) {
                current = runCatching { current.withValue(c.name, c.value) }.getOrElse { current }
                changed = true
            }
        }
        if (changed) {
            saveCookie(current)
        }
    }

    private fun loadCookie(): SessionCookie {
        cachedCookie?.let { return it }
        val header = prefs.getString(KEY_COOKIES, "").orEmpty()
        val webId = prefs.getString(KEY_WEB_ID, null)?.takeIf { it.isNotBlank() }
        val parsed = runCatching { SessionCookie.parse(header, webId) }.getOrDefault(SessionCookie.EMPTY)
        cachedCookie = parsed
        return parsed
    }

    private fun saveCookie(cookie: SessionCookie) {
        cachedCookie = cookie
        prefs.edit()
            .putString(KEY_COOKIES, cookie.toRequestHeader())
            .apply {
                if (cookie.webId != null) putString(KEY_WEB_ID, cookie.webId)
            }
            .apply()
    }

    private fun hasLoginCookie(cookie: SessionCookie): Boolean =
        !cookie.getValue("sessionid").isNullOrBlank() ||
            !cookie.getValue("sessionid_ss").isNullOrBlank() ||
            !cookie.getValue("sid_tt").isNullOrBlank()

    private fun parseImportedCookies(raw: String): SessionCookie {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return SessionCookie.EMPTY
        val map = linkedMapOf<String, String>()
        when {
            trimmed.startsWith("[") -> {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val value = obj.optString("value", "").trim()
                    if (name.matches(COOKIE_NAME_REGEX) && value.isNotEmpty() && ';' !in value) {
                        map[name] = value
                    }
                }
                return SessionCookie.fromMap(map)
            }
            trimmed.startsWith("{") -> {
                val obj = JSONObject(trimmed)
                val cookiesArr = obj.optJSONArray("cookies")
                if (cookiesArr != null) {
                    for (i in 0 until cookiesArr.length()) {
                        val c = cookiesArr.optJSONObject(i) ?: continue
                        val name = c.optString("name", "").trim()
                        val value = c.optString("value", "").trim()
                        if (name.matches(COOKIE_NAME_REGEX) && value.isNotEmpty() && ';' !in value) {
                            map[name] = value
                        }
                    }
                    return SessionCookie.fromMap(map)
                }
                val cookieStr = obj.optString("cookie", "")
                if (cookieStr.isNotBlank()) return SessionCookie.parse(cookieStr)
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next().trim()
                    val v = obj.optString(k, "").trim()
                    if (k.matches(COOKIE_NAME_REGEX) && v.isNotEmpty() && ';' !in v) {
                        map[k] = v
                    }
                }
                return SessionCookie.fromMap(map)
            }
            else -> return SessionCookie.parse(trimmed)
        }
    }

    private fun createCommonParameters(): LinkedHashMap<String, String> = linkedMapOf(
        "device_platform" to "webapp",
        "aid" to "6383",
        "channel" to "channel_pc_web",
        "update_version_code" to "170400",
        "pc_client_type" to "1",
        "version_code" to "190500",
        "version_name" to "19.5.0",
        "cookie_enabled" to "true",
        "screen_width" to "1536",
        "screen_height" to "864",
        "browser_language" to "zh-CN",
        "browser_platform" to "MacIntel",
        "browser_name" to "Chrome",
        "browser_version" to "126.0.0.0",
        "browser_online" to "true",
        "engine_name" to "Blink",
        "engine_version" to "126.0.0.0",
        "os_name" to "Mac OS",
        "os_version" to "10_15_7",
        "cpu_core_num" to "24",
        "device_memory" to "8",
        "platform" to "PC",
        "downlink" to "10",
        "effective_type" to "4g",
        "round_trip_time" to "50",
    )

    private fun encodeParameters(parameters: Map<String, String>): String =
        parameters.entries.joinToString("&") { (k, v) -> "${encode(k)}=${encode(v)}" }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun createVerifyFingerprint(): String =
        "verify_" + UUID.randomUUID().toString().replace('-', '_')

    private fun generateFallbackMsToken(): String = buildString(128) {
        repeat(126) { append(ALPHANUMERIC[SECURE_RANDOM.nextInt(ALPHANUMERIC.length)]) }
        append("==")
    }

    private fun extractFirstUrl(obj: JSONObject?): String = extractUrls(obj).firstOrNull().orEmpty()

    private fun extractUrls(obj: JSONObject?): List<String> {
        val arr = obj?.optJSONArray("url_list") ?: return emptyList()
        return buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val u = arr.optString(i, "").trim()
                if (u.startsWith("http://") || u.startsWith("https://")) add(u)
            }
        }
    }

    private fun formatCount(value: Long): String = when {
        value >= 100_000_000L -> String.format(Locale.US, "%.1f億", value / 100_000_000.0)
        value >= 10_000L -> String.format(Locale.US, "%.1f萬", value / 10_000.0)
        else -> value.toString()
    }

    private fun formatDuration(sec: Int): String {
        val m = sec / 60
        val s = sec % 60
        return String.format(Locale.US, "%d:%02d", m, s)
    }

    private fun formatRelativeTime(epochSec: Long): String {
        if (epochSec <= 0L) return ""
        val diff = (System.currentTimeMillis() / 1000L) - epochSec
        return when {
            diff < 60L -> "剛剛"
            diff < 3600L -> "${diff / 60L} 分鐘前"
            diff < 86_400L -> "${diff / 3600L} 小時前"
            diff < 86_400L * 30L -> "${diff / 86_400L} 天前"
            else -> "${diff / (86_400L * 30L)} 個月前"
        }
    }

    // --- Pure-Kotlin Port of myDV LegacyRequestSigner (a_bogus) ---

    private fun signABogus(method: String, queryParameters: Map<String, String>): String {
        val normalized = LinkedHashMap(queryParameters).apply {
            put("msToken", "")
            remove("a_bogus")
        }
        val queryDigest = sm3DoubleHash(encodeParameters(normalized) + "cus")
        val methodDigest = sm3DoubleHash(method + "cus")
        val prefix = createPrefix(2, 5, 40) + createPrefix(0, 0, 0) + createPrefix(0, 5, 0)
        val startedAt = System.currentTimeMillis()
        val finishedAt = startedAt + Random.nextInt(4, 9)
        fun byteAt(value: Long, shift: Int) = ((value shr shift) and 255).toInt()
        fun ByteArray.u(index: Int) = this[index].toInt() and 255
        val payload = listOf(
            44, byteAt(finishedAt, 24), 0, 0, 0, 0, 24, queryDigest.u(21),
            methodDigest.u(21), 0, 40, byteAt(finishedAt, 16), 0, 0, 0, 1, 0, 239,
            queryDigest.u(22), methodDigest.u(22), 49, byteAt(finishedAt, 8),
            0, 0, 0, 0, byteAt(finishedAt, 0), 0, 0, 14, byteAt(startedAt, 24), byteAt(startedAt, 16),
            0, byteAt(startedAt, 8), byteAt(startedAt, 0), 3, byteAt(finishedAt, 32), 1,
            byteAt(startedAt, 32), 1, BROWSER_FINGERPRINT.length, 0, 0, 0,
        )
        val checksum = payload.fold(0) { acc, v -> acc xor v }
        val message = ByteArray(payload.size + BROWSER_FINGERPRINT.length + 1)
        var pos = 0
        payload.forEach { message[pos++] = it.toByte() }
        BROWSER_FINGERPRINT.forEach { message[pos++] = it.code.toByte() }
        message[pos] = checksum.toByte()
        return encodeABogus(prefix + rc4Encrypt(message))
    }

    private fun createPrefix(secondMask: Int, thirdMask: Int, fourthMask: Int): ByteArray {
        val randomValue = Random.nextInt(10_000)
        val upper = randomValue shr 8
        return byteArrayOf(
            ((randomValue and 170) or 1).toByte(),
            ((randomValue and 85) or secondMask).toByte(),
            ((upper and 170) or thirdMask).toByte(),
            ((upper and 85) or fourthMask).toByte(),
        )
    }

    private fun rc4Encrypt(bytes: ByteArray): ByteArray {
        val state = IntArray(256) { it }
        var j = 0
        for (i in 0..255) {
            j = (j + state[i] + 'y'.code) and 255
            val tmp = state[i]
            state[i] = state[j]
            state[j] = tmp
        }
        var i = 0
        j = 0
        val out = ByteArray(bytes.size)
        for (idx in bytes.indices) {
            i = (i + 1) and 255
            j = (j + state[i]) and 255
            val tmp = state[i]
            state[i] = state[j]
            state[j] = tmp
            out[idx] = (state[(state[i] + state[j]) and 255] xor (bytes[idx].toInt() and 255)).toByte()
        }
        return out
    }

    private fun encodeABogus(bytes: ByteArray): String = buildString {
        var i = 0
        while (i < bytes.size) {
            val rem = bytes.size - i
            val bits = ((bytes[i].toInt() and 255) shl 16) or
                (if (rem > 1) (bytes[i + 1].toInt() and 255) shl 8 else 0) or
                (if (rem > 2) bytes[i + 2].toInt() and 255 else 0)
            append(ABOGUS_ALPHABET[(bits ushr 18) and 63])
            append(ABOGUS_ALPHABET[(bits ushr 12) and 63])
            if (rem > 1) append(ABOGUS_ALPHABET[(bits ushr 6) and 63])
            if (rem > 2) append(ABOGUS_ALPHABET[bits and 63])
            i += 3
        }
        while (length % 4 != 0) append('=')
    }

    private fun sm3DoubleHash(text: String): ByteArray =
        Sm3.hash(Sm3.hash(text.toByteArray(Charsets.UTF_8)))

    /** Pure-Kotlin GM/T 0004-2012 SM3 cryptographic hash (avoids BouncyCastle dependency). */
    internal object Sm3 {
        private val IV = intArrayOf(
            0x7380166f, 0x4914b2b9, 0x172442d7, 0xda8a0600.toInt(),
            0xa96f30bc.toInt(), 0x163138aa, 0xe38dee4d.toInt(), 0xb0fb0e4e.toInt(),
        )

        fun hash(input: ByteArray): ByteArray {
            val bitLen = input.size.toLong() * 8L
            val padLen = ((56 - ((input.size + 1) % 64)) + 64) % 64
            val padded = ByteArray(input.size + 1 + padLen + 8)
            System.arraycopy(input, 0, padded, 0, input.size)
            padded[input.size] = 0x80.toByte()
            for (i in 0 until 8) {
                padded[padded.size - 1 - i] = ((bitLen ushr (i * 8)) and 0xffL).toByte()
            }

            val v = IV.copyOf()
            val w = IntArray(68)
            val w1 = IntArray(64)
            var offset = 0
            while (offset < padded.size) {
                for (j in 0 until 16) {
                    val b = offset + j * 4
                    w[j] = ((padded[b].toInt() and 0xff) shl 24) or
                        ((padded[b + 1].toInt() and 0xff) shl 16) or
                        ((padded[b + 2].toInt() and 0xff) shl 8) or
                        (padded[b + 3].toInt() and 0xff)
                }
                for (j in 16 until 68) {
                    w[j] = p1(w[j - 16] xor w[j - 9] xor rotl(w[j - 3], 15)) xor
                        rotl(w[j - 13], 7) xor w[j - 6]
                }
                for (j in 0 until 64) {
                    w1[j] = w[j] xor w[j + 4]
                }

                var a = v[0]; var b = v[1]; var c = v[2]; var d = v[3]
                var e = v[4]; var f = v[5]; var g = v[6]; var h = v[7]
                for (j in 0 until 64) {
                    val tj = if (j < 16) 0x79cc4519 else 0x7a879d8a
                    val ss1 = rotl(rotl(a, 12) + e + rotl(tj, j and 31), 7)
                    val ss2 = ss1 xor rotl(a, 12)
                    val tt1 = ff(j, a, b, c) + d + ss2 + w1[j]
                    val tt2 = gg(j, e, f, g) + h + ss1 + w[j]
                    d = c
                    c = rotl(b, 9)
                    b = a
                    a = tt1
                    h = g
                    g = rotl(f, 19)
                    f = e
                    e = p0(tt2)
                }
                v[0] = v[0] xor a; v[1] = v[1] xor b; v[2] = v[2] xor c; v[3] = v[3] xor d
                v[4] = v[4] xor e; v[5] = v[5] xor f; v[6] = v[6] xor g; v[7] = v[7] xor h
                offset += 64
            }

            val out = ByteArray(32)
            for (i in 0 until 8) {
                out[i * 4] = (v[i] ushr 24).toByte()
                out[i * 4 + 1] = (v[i] ushr 16).toByte()
                out[i * 4 + 2] = (v[i] ushr 8).toByte()
                out[i * 4 + 3] = v[i].toByte()
            }
            return out
        }

        private fun rotl(x: Int, n: Int): Int = (x shl n) or (x ushr (32 - n))
        private fun p0(x: Int): Int = x xor rotl(x, 9) xor rotl(x, 17)
        private fun p1(x: Int): Int = x xor rotl(x, 15) xor rotl(x, 23)
        private fun ff(j: Int, x: Int, y: Int, z: Int): Int =
            if (j < 16) x xor y xor z else (x and y) or (x and z) or (y and z)
        private fun gg(j: Int, x: Int, y: Int, z: Int): Int =
            if (j < 16) x xor y xor z else (x and y) or (x.inv() and z)
    }

    // --- Internal DTOs ---

    internal data class VideoCandidate(
        val url: String,
        val gear: String,
        val isHevc: Boolean,
        val width: Int,
        val height: Int,
    )

    internal data class CachedVideo(
        val id: String,
        val title: String,
        val author: String,
        val authorId: String,
        val authorAvatar: String,
        val cover: String,
        val durationSec: Int,
        val width: Int,
        val height: Int,
        val urls: List<VideoCandidate>,
        val cachedAtMs: Long,
    )

    internal class SessionCookie private constructor(
        private val values: Map<String, String>,
        val webId: String? = null,
    ) {
        val isEmpty: Boolean get() = values.isEmpty()

        fun getValue(name: String): String? = values[name]
        fun withValue(name: String, value: String): SessionCookie =
            SessionCookie(values + (name to value), webId)
        fun withoutValue(name: String): SessionCookie =
            SessionCookie(values - name, webId)
        fun withWebId(newWebId: String): SessionCookie =
            SessionCookie(values, newWebId)
        fun mergeFrom(other: SessionCookie): SessionCookie =
            SessionCookie(values + other.values, other.webId ?: webId)
        fun toRequestHeader(): String =
            values.entries.joinToString("; ") { "${it.key}=${it.value}" }

        override fun toString(): String = "SessionCookie([REDACTED])"

        companion object {
            val EMPTY = SessionCookie(emptyMap())

            fun fromMap(map: Map<String, String>, webId: String? = null): SessionCookie =
                SessionCookie(map.toMap(), webId)

            fun parse(header: String, webId: String? = null): SessionCookie {
                val trimmed = header.trim().removePrefix("cookie:").removePrefix("Cookie:").trim()
                if (trimmed.isEmpty()) return SessionCookie(emptyMap(), webId)
                val map = linkedMapOf<String, String>()
                trimmed.split(';').forEach { part ->
                    val entry = part.trim()
                    val eq = entry.indexOf('=')
                    if (eq <= 0) return@forEach
                    val name = entry.substring(0, eq).trim()
                    val value = entry.substring(eq + 1).trim()
                    if (name.matches(COOKIE_NAME_REGEX) && value.isNotEmpty()) {
                        map[name] = value
                    }
                }
                return SessionCookie(map, webId)
            }
        }
    }
}
