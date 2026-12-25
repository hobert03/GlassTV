package blbl.cat3399.omni.provider

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.SharedPreferences
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import blbl.cat3399.omni.OmniAuthStatus
import blbl.cat3399.omni.OmniChannel
import blbl.cat3399.omni.OmniComment
import blbl.cat3399.omni.OmniMediaItem
import blbl.cat3399.omni.OmniPerformanceProfile
import blbl.cat3399.omni.OmniPlaySession
import blbl.cat3399.omni.OmniPreResolveResult
import blbl.cat3399.omni.OmniQuality
import blbl.cat3399.omni.OmniQrPollResult
import blbl.cat3399.omni.OmniQrSession
import ink.pengfei.lvguo.core.CoreBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.util.Collections
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class GuoDuoProvider(
    private val context: Context,
    private val httpClient: OkHttpClient,
) : OmniNativeProvider {

    override val mode: String = MODE

    data class CoreUpdateStatus(
        val coreVersion: String = "",
        val loadedFromHot: Boolean = false,
        val updateMode: String = "default",
        val customUrl: String = "",
        val latestVersion: String = "",
        val stagedVersion: String = "",
        val restartRequired: Boolean = false,
        val lastError: String = "",
    )

    companion object {
        const val MODE = "hongguo"

        private const val TAG = "GuoDuoProvider"
        private const val PREF_NAME = "lvguo"
        private const val EXPECTED_ABI_VERSION = 1

        private const val PREF_UPDATE_MODE = "core_update_mode"
        private const val PREF_UPDATE_URL = "core_update_custom_url"
        private const val PREF_LOGGED_IN = "acct_logged_in"
        private const val PREF_PROFILE = "acct_profile"
        private const val PREF_EXPIRED = "acct_expired"
        private const val PREF_QUALITY = "quality"
        private const val PREF_QUALITY_PROFILE = "quality_default_profile"
        private const val PREF_DECODE_RUNG = "decode_rung"
        private const val PREF_DECODE_1080 = "decode_1080"
        private const val PREF_DECODE_1080_AT = "decode_1080_at"
        private const val PREF_LAST_CORE_CHECK = "core_last_update_check_ms"

        private const val CH_RECOMMEND = "16"
        private const val BOARD_RECOMMEND = "ranklist_hot_sc"
        private const val BOARD_HOT = "ranklist_hot_play_sc"
        private const val BOARD_NEW = "ranklist_new_rank_sc"

        private const val PREFIX_BOARD = "board:"
        private const val PREFIX_ZONE = "zone:"
        private const val PREFIX_SOURCE = "source:"
        private const val SOURCE_XIFAN = "xifan"
        private const val SOURCE_HEMA = "hema"

        private const val XIFAN_BASE = "https://xifan-api-cn.youlishipin.com"
        private const val HEMA_BASE = "https://www.kuaikaw.cn"

        private const val PLAY_CACHE_TTL_MS = 60_000L
        private const val GENRE_CACHE_TTL_MS = 300_000L
        private const val UPDATE_CHECK_INTERVAL_MS = 3_600_000L
        private const val FAIL_1080_TTL_MS = 30L * 60L * 1000L
        private const val MAX_RESPONSE_BYTES = 8 * 1024 * 1024
        private const val MAX_DETAIL_CACHE = 128
        private const val MAX_DETAIL_CACHE_LOW = 48
        private const val MAX_PLAY_CACHE = 64
        private const val MAX_PLAY_CACHE_LOW = 24
        private const val MAX_OTHER_PLAY_MAP = 512
        private const val MAX_OTHER_PLAY_MAP_LOW = 128
        private const val MAX_ACTIVE_SESSIONS = 32
        private const val MAX_ACTIVE_SESSIONS_LOW = 8

        private const val CORE_HOT_DIR = "core_hot"
        private const val CORE_LIB_FILE = "liblvguo_core.so"
        private const val CORE_VERSION_FILE = "version.txt"
        private const val CORE_ATTEMPT_FILE = ".attempt"
        private const val CORE_LIB_NAME = "lvguo_core"

        private const val BROWSER_UA =
            "Mozilla/5.0 (Linux; Android 10; TV) AppleWebKit/537.36 Chrome/120 Safari/537.36"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val NEXT_DATA_PATTERN: Pattern = Pattern.compile(
            "<script[^>]*id=[\"']__NEXT_DATA__[\"'][^>]*>([\\s\\S]*?)</script>",
            Pattern.CASE_INSENSITIVE,
        )
        private val HEX_32_REGEX = Regex("^[a-fA-F0-9]{32}$")
        private val DIGITS_ONLY_REGEX = Regex("^\\d{1,30}$")
        private val QUALITY_NUMBER_REGEX = Regex("(\\d{3,4})")
        private val HTML_TAG_REGEX = Regex("<[^>]*>")
        private val LINE_BREAK_REGEX = Regex("[\\r\\n]+")
    }

    private val appContext: Context = context.applicationContext
    private val isLowPowerTier: Boolean by lazy {
        runCatching { OmniPerformanceProfile.resolve(appContext).isLowPowerTier }.getOrDefault(false)
    }
    private val maxDetailCache: Int
        get() = if (isLowPowerTier) MAX_DETAIL_CACHE_LOW else MAX_DETAIL_CACHE
    private val maxPlayCache: Int
        get() = if (isLowPowerTier) MAX_PLAY_CACHE_LOW else MAX_PLAY_CACHE
    private val maxOtherPlayMap: Int
        get() = if (isLowPowerTier) MAX_OTHER_PLAY_MAP_LOW else MAX_OTHER_PLAY_MAP
    private val maxActiveSessions: Int
        get() = if (isLowPowerTier) MAX_ACTIVE_SESSIONS_LOW else MAX_ACTIVE_SESSIONS
    private val prefs: SharedPreferences = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
    private val noRedirectClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }
    private val failFastClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }
    private val updateExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "guoduo-core-update").apply { isDaemon = true }
    }

    private val coreLock = Any()
    @Volatile private var coreLoaded = false
    @Volatile private var coreLoadedFromHot = false
    @Volatile private var coreInitialized = false
    @Volatile private var coreVersion = ""
    @Volatile private var coreTarget = ""
    @Volatile private var mediaBaseUrl = ""
    @Volatile private var lastCoreError = ""

    @Volatile private var latestUpdateStatus = CoreUpdateStatus()

    @Volatile private var signedIn = false
    @Volatile private var cachedUid = ""
    @Volatile private var cachedAccountName = ""
    @Volatile private var cachedAvatar = ""
    @Volatile private var cachedVip = false

    @Volatile private var cachedChannels: List<OmniChannel> = emptyList()
    private val feedStateMap = ConcurrentHashMap<String, Pair<String, String>>()
    private val detailCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, DetailData>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, DetailData>?): Boolean =
                size > maxDetailCache
        },
    )
    private val playCache = Collections.synchronizedMap(
        object : LinkedHashMap<String, CachedGears>(32, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedGears>?): Boolean =
                size > maxPlayCache
        },
    )
    private val freshPlayVids: MutableSet<String> = Collections.synchronizedSet(HashSet())
    private val otherGenreCache = ConcurrentHashMap<String, Pair<Long, List<OtherGenre>>>()
    private val otherPlayMap = Collections.synchronizedMap(
        object : LinkedHashMap<String, OtherPlayEntry>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OtherPlayEntry>?): Boolean =
                size > maxOtherPlayMap
        },
    )
    private val activeSessions = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean =
                size > maxActiveSessions
        },
    )

    override fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
                level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND -> {
                detailCache.clear()
                playCache.clear()
                freshPlayVids.clear()
                otherPlayMap.clear()
                otherGenreCache.clear()
                feedStateMap.clear()
                trimLinkedMap(activeSessions, 2)
            }
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> {
                trimLinkedMap(detailCache, (maxDetailCache / 2).coerceAtLeast(16))
                trimLinkedMap(playCache, (maxPlayCache / 2).coerceAtLeast(8))
                trimLinkedMap(otherPlayMap, (maxOtherPlayMap / 2).coerceAtLeast(32))
                otherGenreCache.clear()
                freshPlayVids.clear()
                trimLinkedMap(activeSessions, 4)
            }
        }
    }

    private fun <K, V> trimLinkedMap(map: MutableMap<K, V>, targetSize: Int) {
        synchronized(map) {
            if (map.size <= targetSize) return
            val it = map.entries.iterator()
            while (it.hasNext() && map.size > targetSize) {
                it.next()
                it.remove()
            }
        }
    }

    init {
        signedIn = prefs.getBoolean(PREF_LOGGED_IN, false)
        restoreProfileFromPrefs()
        ensureDefaultQualityProfile()
    }

    override suspend fun warmup(): Boolean = withContext(Dispatchers.IO) {
        val ready = ensureCoreInitialized()
        if (ready) {
            refreshAuthInternal()
            maybeCheckCoreUpdateAsync()
        }
        ready
    }

    override suspend fun getChannels(): List<OmniChannel> = withContext(Dispatchers.IO) {
        cachedChannels.takeIf { it.isNotEmpty() }?.let { return@withContext it }

        val result = ArrayList<OmniChannel>()
        val seen = HashSet<String>()

        fun addChannel(id: String, name: String) {
            if (id.isNotBlank() && name.isNotBlank() && seen.add(id)) {
                result.add(OmniChannel(id = id, name = name))
            }
        }

        if (ensureCoreInitialized()) {
            val home = callCoreQuiet("home", null)
            val arr = home?.optJSONArray("channels")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    addChannel(obj.optString("id"), obj.optString("label"))
                }
            }
        }

        if (result.isEmpty()) {
            addChannel(CH_RECOMMEND, "推薦")
        }

        addChannel("$PREFIX_BOARD$BOARD_RECOMMEND", "推薦榜")
        addChannel("$PREFIX_BOARD$BOARD_HOT", "熱播榜")
        addChannel("$PREFIX_BOARD$BOARD_NEW", "新劇榜")
        addChannel("$PREFIX_SOURCE$SOURCE_XIFAN", "西飯短劇")
        addChannel("$PREFIX_SOURCE$SOURCE_HEMA", "河馬短劇")

        cachedChannels = result
        result
    }

    override suspend fun getFeed(
        channelId: String,
        cursor: String,
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
        val target = channelId.trim().ifEmpty { CH_RECOMMEND }
        val state = decodeCursor(cursor)

        when {
            target.startsWith(PREFIX_SOURCE) -> {
                val spec = target.removePrefix(PREFIX_SOURCE)
                val parts = spec.split(":", limit = 2)
                val src = parts[0]
                val genre = parts.getOrNull(1).orEmpty()
                val page = state.page.coerceAtLeast(1)
                val res = otherSourceBrowse(src, genre, page)
                val nextCursor = if (res.more) encodeCursor(CursorState(page = res.nextPage)) else ""
                res.items to nextCursor
            }

            target.startsWith(PREFIX_BOARD) -> {
                ensureCoreReadyOrThrow()
                val board = target.removePrefix(PREFIX_BOARD).ifEmpty { BOARD_RECOMMEND }
                val res = callCore(
                    "rank",
                    JSONObject()
                        .put("board", board)
                        .put("offset", state.offset.coerceAtLeast(0))
                        .put("session", state.session),
                )
                val items = parseSeriesItems(res.optJSONArray("items"))
                val more = res.optBoolean("more", false)
                val nextOffset = res.optInt("next", state.offset + items.size)
                val nextSession = res.optString("session", state.session)
                val nextCursor = if (more && items.isNotEmpty()) {
                    encodeCursor(CursorState(offset = nextOffset, session = nextSession))
                } else {
                    ""
                }
                items to nextCursor
            }

            target.startsWith(PREFIX_ZONE) -> {
                ensureCoreReadyOrThrow()
                val parts = target.removePrefix(PREFIX_ZONE).split(":", limit = 2)
                val zone = parts[0].ifEmpty { "all" }
                val board = parts.getOrNull(1).orEmpty()
                val res = if (zone == "all") {
                    callCore(
                        "rank",
                        JSONObject()
                            .put("board", board.ifEmpty { BOARD_RECOMMEND })
                            .put("offset", state.offset.coerceAtLeast(0))
                            .put("session", state.session),
                    )
                } else {
                    callCore(
                        "category.list",
                        JSONObject()
                            .put("type", zone)
                            .put("board", board)
                            .put("selected", JSONObject())
                            .put("offset", state.offset.coerceAtLeast(0))
                            .put("session", state.session),
                    )
                }
                val items = parseSeriesItems(res.optJSONArray("items"))
                val more = res.optBoolean("more", false)
                val nextOffset = res.optInt("next", state.offset + items.size)
                val nextSession = res.optString("session", state.session)
                val nextCursor = if (more && items.isNotEmpty()) {
                    encodeCursor(CursorState(offset = nextOffset, session = nextSession))
                } else {
                    ""
                }
                items to nextCursor
            }

            else -> {
                ensureCoreReadyOrThrow()
                val isFirst = cursor.isBlank()
                val fallbackState = if (isFirst) null else feedStateMap[target]
                val cell = if (isFirst) "" else state.cell.ifEmpty { fallbackState?.first.orEmpty() }
                val session = if (isFirst) "" else state.session.ifEmpty { fallbackState?.second.orEmpty() }
                val offset = if (isFirst) 0 else state.offset.coerceAtLeast(0)

                val res = callCore(
                    "foryou",
                    JSONObject()
                        .put("channel", target)
                        .put("offset", offset)
                        .put("cell", cell)
                        .put("session", session),
                )
                val pageObj = res.optJSONObject("page") ?: res
                val items = parseSeriesItems(pageObj.optJSONArray("items"))
                val nextOffset = pageObj.optInt("next", items.size)
                val more = pageObj.optBoolean("more", false)
                val nextCell = res.optString("cell", cell)
                val nextSession = res.optString("session", pageObj.optString("session", session))
                    .ifEmpty { session }

                feedStateMap[target] = nextCell to nextSession

                val nextCursor = if (more && items.isNotEmpty()) {
                    encodeCursor(CursorState(offset = nextOffset, cell = nextCell, session = nextSession))
                } else {
                    ""
                }
                items to nextCursor
            }
        }
    }

    override suspend fun search(
        query: String,
        cursor: String,
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
        val raw = query.trim()
        if (raw.isEmpty()) return@withContext emptyList<OmniMediaItem>() to ""

        val page = decodeCursor(cursor).page.coerceAtLeast(1)

        if (raw.startsWith("$SOURCE_XIFAN:")) {
            val kw = raw.removePrefix("$SOURCE_XIFAN:").trim()
            if (kw.isEmpty()) return@withContext emptyList<OmniMediaItem>() to ""
            val res = otherSourceSearch(SOURCE_XIFAN, kw, page)
            return@withContext res.items to if (res.more) res.nextPage.toString() else ""
        }
        if (raw.startsWith("$SOURCE_HEMA:")) {
            val kw = raw.removePrefix("$SOURCE_HEMA:").trim()
            if (kw.isEmpty()) return@withContext emptyList<OmniMediaItem>() to ""
            val res = otherSourceSearch(SOURCE_HEMA, kw, page)
            return@withContext res.items to if (res.more) res.nextPage.toString() else ""
        }

        ensureCoreReadyOrThrow()
        val data = callCore(
            "search",
            JSONObject()
                .put("q", raw)
                .put("page", page),
        )
        val items = parseSeriesItems(data.optJSONArray("items"))
        val more = data.optBoolean("more", false)
        val curPage = data.optInt("page", page)
        val nextCursor = if (more && items.isNotEmpty()) (curPage + 1).toString() else ""
        items to nextCursor
    }

    override suspend fun getAuthorFeed(
        authorId: String,
        cursor: String,
    ): Pair<List<OmniMediaItem>, String> {
        val key = authorId.trim()
        if (key.isEmpty()) return emptyList<OmniMediaItem>() to ""
        return search(query = key, cursor = cursor)
    }

    override suspend fun preResolve(
        id: String,
        episodeId: String,
        quality: String,
    ): OmniPreResolveResult? = withContext(Dispatchers.IO) {
        if (id.isBlank() && episodeId.isBlank()) return@withContext null
        try {
            val targetSeriesId = resolveSeriesId(id, episodeId)
            val isOther = isOtherSource(targetSeriesId) || isOtherSource(episodeId)
            if (!isOther && !ensureCoreInitialized()) return@withContext null

            val detail = fetchDetail(targetSeriesId, bypassMem = false)
            val resolvedVid = resolveEpisodeVid(detail, episodeId) ?: return@withContext null
            val wasCached = isPlayCached(resolvedVid)
            val playResult = fetchPlayGears(resolvedVid, isOther)
            if (playResult.gears.isEmpty()) return@withContext null

            val picked = pickGear(playResult.gears, quality) ?: return@withContext null
            val headers = buildPlaybackHeaders(
                seriesId = targetSeriesId,
                streamUrl = picked.mainUrl,
                coreHeaders = playResult.headers,
            )

            OmniPreResolveResult(
                cached = wasCached,
                source = MODE,
                id = targetSeriesId,
                episodeId = resolvedVid,
                streamUrl = picked.mainUrl,
                streamType = "mp4",
                audioUrl = "",
                headers = headers,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "preResolve failed id=$id ep=$episodeId: ${t.message}")
            null
        }
    }

    override fun invalidatePlayCache(mediaId: String, episodeId: String) {
        val vid = episodeId.trim().ifBlank { mediaId.trim() }
        if (vid.isNotEmpty()) {
            playCache.remove(vid)
            freshPlayVids.add(vid)
        }
        if (mediaId.isNotBlank() && mediaId != vid) {
            playCache.remove(mediaId.trim())
            freshPlayVids.add(mediaId.trim())
        }
    }

    override suspend fun play(
        mediaId: String,
        episodeId: String,
        quality: String,
        audioTrack: String,
        playlistId: String,
    ): OmniPlaySession = withContext(Dispatchers.IO) {
        val targetSeriesId = resolveSeriesId(mediaId, episodeId)
        if (targetSeriesId.isBlank()) throw IOException("劇集 ID 不可為空")

        val isOther = isOtherSource(targetSeriesId) || isOtherSource(episodeId)
        if (!isOther) ensureCoreReadyOrThrow()

        val detail = fetchDetail(targetSeriesId, bypassMem = false)
        val resolvedVid = resolveEpisodeVid(detail, episodeId)
            ?: throw IOException("此集沒有可播放的地址")

        val playResult = fetchPlayGears(resolvedVid, isOther)
        if (playResult.gears.isEmpty()) throw IOException("未取得播放地址")

        val usable = filterCompatibleGears(playResult.gears).ifEmpty { playResult.gears }
        val picked = pickGear(usable, quality)
            ?: throw IOException("沒有此裝置可播放的清晰度")
        if (picked.mainUrl.isBlank()) throw IOException("播放地址為空")

        val currentIdx = detail.episodes.indexOfFirst { it.vid == resolvedVid }.coerceAtLeast(0)
        val currentEp = detail.episodes.getOrNull(currentIdx)

        val episodeItems = detail.episodes.mapIndexed { idx, ep ->
            toEpisodeMediaItem(
                seriesId = targetSeriesId,
                detail = detail,
                ep = ep,
                fallbackIndex = idx + 1,
            )
        }
        val nextCard = episodeItems.getOrNull(currentIdx + 1)

        val qualityOptions = usable
            .mapNotNull { g -> g.definition.takeIf { it.isNotBlank() }?.let { it to g } }
            .distinctBy { it.first }
            .sortedByDescending { parseQualityNumber(it.first) }
            .map { (def, _) ->
                OmniQuality(
                    id = def,
                    label = def.uppercase(Locale.US),
                    active = def == picked.definition,
                )
            }

        val headers = buildPlaybackHeaders(
            seriesId = targetSeriesId,
            streamUrl = picked.mainUrl,
            coreHeaders = playResult.headers,
        )

        val sessionId = "hg:${UUID.randomUUID()}"
        activeSessions[sessionId] = resolvedVid

        val authorText = when {
            detail.actors.isNotEmpty() -> detail.actors.take(3).joinToString(" / ")
            isOther -> otherSourceLabel(otherSourceOf(targetSeriesId))
            else -> "紅果短劇"
        }
        val subtitleText = buildList {
            currentEp?.let { ep ->
                val epLabel = if (ep.index > 0) "第${ep.index}集" else "第${currentIdx + 1}集"
                add(if (ep.title.isNotBlank()) "$epLabel · ${ep.title}" else epLabel)
            }
            if (detail.heatText.isNotBlank()) add(detail.heatText)
            if (detail.rating.isNotBlank()) add("${detail.rating}分")
            if (detail.episodeCount > 0) add("全${detail.episodeCount}集")
        }.joinToString(" · ")

        OmniPlaySession(
            sessionId = sessionId,
            streamUrl = picked.mainUrl,
            streamType = "mp4",
            audioUrl = "",
            author = authorText,
            authorId = targetSeriesId,
            authorAvatar = compatibleImageUrl(detail.cover),
            subtitle = subtitleText,
            headers = headers,
            episodes = episodeItems,
            qualities = qualityOptions,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            related = emptyList(),
            playlist = null,
            isVertical = true,
            nextCard = nextCard,
        )
    }

    override suspend fun closePlay(sessionId: String) {
        activeSessions.remove(sessionId)
    }

    override suspend fun getComments(
        mediaId: String,
        cursor: String,
    ): Pair<List<OmniComment>, String> = withContext(Dispatchers.IO) {
        if (mediaId.isBlank() || isOtherSource(mediaId)) {
            return@withContext emptyList<OmniComment>() to ""
        }
        if (!ensureCoreInitialized()) return@withContext emptyList<OmniComment>() to ""

        val safeCursor = if (cursor == "0") "" else cursor
        val (seriesId, vid) = if (mediaId.contains('|')) {
            val p = mediaId.split('|', limit = 2)
            p[0] to p[1]
        } else {
            val firstVid = try {
                fetchDetail(mediaId, bypassMem = false).episodes.firstOrNull()?.vid.orEmpty()
            } catch (_: Throwable) {
                ""
            }
            mediaId to firstVid
        }

        val res = callCore(
            "comments",
            JSONObject()
                .put("id", seriesId)
                .put("vid", vid)
                .put("cursor", safeCursor),
        )
        val arr = res.optJSONArray("items")
        val out = ArrayList<OmniComment>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                val text = it.optString("text").ifBlank { it.optString("content") }.trim()
                if (text.isEmpty()) continue
                val cid = it.optString("id").ifBlank { "${seriesId}_${safeCursor}_$i" }
                val score = it.optString("score").trim()
                out.add(
                    OmniComment(
                        id = cid,
                        author = it.optString("user", "觀眾").ifBlank { "觀眾" },
                        content = text,
                        likeCount = it.optLong("likes", 0L),
                        timeText = if (score.isNotEmpty()) "${score}分" else "",
                    ),
                )
            }
        }
        val hasMore = res.optBoolean("has_more", false)
        val nextCursor = if (hasMore) res.optString("cursor", "") else ""
        out to nextCursor
    }

    override suspend fun getAuthStatus(): OmniAuthStatus = withContext(Dispatchers.IO) {
        if (ensureCoreInitialized()) {
            refreshAuthInternal()
        }
        OmniAuthStatus(
            mode = MODE,
            signedIn = signedIn,
            account = cachedUid.ifBlank { cachedAccountName },
            canQr = true,
            canImport = false,
            accountName = cachedAccountName,
            handle = cachedUid,
            avatarUrl = compatibleImageUrl(cachedAvatar),
            membershipTier = if (cachedVip) "VIP" else "FREE",
        )
    }

    override suspend fun logout(): Boolean = withContext(Dispatchers.IO) {
        if (ensureCoreInitialized()) {
            callCoreQuiet("logout", null)
        }
        synchronized(this@GuoDuoProvider) {
            signedIn = false
            cachedUid = ""
            cachedAccountName = ""
            cachedAvatar = ""
            cachedVip = false
        }
        prefs.edit()
            .putBoolean(PREF_LOGGED_IN, false)
            .putBoolean(PREF_EXPIRED, false)
            .remove(PREF_PROFILE)
            .apply()
        true
    }

    override suspend fun getHongguoTrack(tab: String): List<OmniMediaItem> = withContext(Dispatchers.IO) {
        ensureCoreReadyOrThrow()
        val normalized = tab.trim().lowercase(Locale.US)
        val data = when (normalized) {
            "history", "hist", "recent" ->
                callCore("history.list", JSONObject().put("limit", 120))

            "reservations", "reserve", "reservations_online" ->
                callCore("reservations.list", JSONObject().put("online", true))

            "reservations_offline" ->
                callCore("reservations.list", JSONObject().put("online", false))

            else -> {
                if (!signedIn) {
                    refreshAuthInternal()
                    if (!signedIn) return@withContext emptyList()
                }
                callCore("favorites.list", null)
            }
        }
        parseTrackItems(data.optJSONArray("items"))
    }

    override suspend fun startQrLogin(): OmniQrSession = withContext(Dispatchers.IO) {
        ensureCoreReadyOrThrow()
        val data = callCore("login.qr.start", null)
        val token = data.optString("token")
        if (token.isBlank()) throw IOException("核心未回傳掃碼 session token")

        val rawQr = data.optString("qr").trim()
        val qrUrl = when {
            rawQr.isEmpty() -> ""
            rawQr.startsWith("data:") || rawQr.startsWith("http://") || rawQr.startsWith("https://") -> rawQr
            else -> "data:image/png;base64,$rawQr"
        }
        val expiresAt = data.optLong("expiresAt", System.currentTimeMillis() + 120_000L)
        val expiresInSec = ((expiresAt - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(10)

        OmniQrSession(
            sessionId = token,
            qrUrl = qrUrl,
            userCode = "",
            verificationUrl = "",
            expiresInSec = expiresInSec,
            pollIntervalSec = 2,
            hint = "請使用紅果短劇 App 掃碼登入",
        )
    }

    override suspend fun pollQrLogin(sessionId: String): OmniQrPollResult = withContext(Dispatchers.IO) {
        if (sessionId.isBlank()) {
            return@withContext OmniQrPollResult(status = "expired", message = "無效的掃碼工作階段")
        }
        ensureCoreReadyOrThrow()
        val data = callCore("login.qr.poll", JSONObject().put("token", sessionId))
        val st = data.optString("state", "waiting").lowercase(Locale.US)
        when (st) {
            "confirmed" -> {
                signedIn = true
                prefs.edit()
                    .putBoolean(PREF_LOGGED_IN, true)
                    .putBoolean(PREF_EXPIRED, false)
                    .apply()
                refreshAuthInternal()
                OmniQrPollResult(
                    status = "confirmed",
                    account = cachedAccountName.ifBlank { cachedUid },
                    message = "登入成功",
                )
            }

            "scanned" -> OmniQrPollResult(status = "scanned", message = "已掃碼，請在手機確認")
            "expired" -> OmniQrPollResult(status = "expired", message = "二維碼已過期，請重新產生")
            "canceled", "cancelled" -> OmniQrPollResult(status = "canceled", message = "已取消登入")
            else -> OmniQrPollResult(status = "waiting", message = "等待掃碼中")
        }
    }

    fun getCoreUpdateStatus(): CoreUpdateStatus {
        val st = callCoreQuiet("core.update.status", null)
        if (st != null) applyUpdateStatus(st)
        return latestUpdateStatus
    }

    suspend fun checkCoreUpdate(autoDownload: Boolean = true): CoreUpdateStatus =
        withContext(Dispatchers.IO) {
            if (!ensureCoreInitialized()) {
                return@withContext latestUpdateStatus.copy(lastError = lastCoreError)
            }
            val st = callCore(
                "core.update.check",
                JSONObject().put("autoDownload", autoDownload),
            )
            applyUpdateStatus(st)
            latestUpdateStatus
        }

    suspend fun setCoreUpdateChannel(mode: String, customUrl: String = ""): CoreUpdateStatus =
        withContext(Dispatchers.IO) {
            prefs.edit().apply {
                if (mode.isBlank()) remove(PREF_UPDATE_MODE) else putString(PREF_UPDATE_MODE, mode)
                if (customUrl.isBlank()) remove(PREF_UPDATE_URL) else putString(PREF_UPDATE_URL, customUrl)
            }.apply()

            if (ensureCoreInitialized()) {
                val payload = JSONObject().put("mode", mode)
                if (customUrl.isNotBlank()) payload.put("customUrl", customUrl)
                val st = callCore("core.update.channel", payload)
                applyUpdateStatus(st)
            }
            latestUpdateStatus
        }

    suspend fun rollbackCoreUpdate(): CoreUpdateStatus = withContext(Dispatchers.IO) {
        if (ensureCoreInitialized()) {
            val st = callCoreQuiet("core.update.rollback", null)
            if (st != null) applyUpdateStatus(st)
        }
        latestUpdateStatus
    }

    fun invalidatePlay(vid: String) {
        if (vid.isNotBlank()) {
            playCache.remove(vid)
            freshPlayVids.add(vid)
        }
    }

    suspend fun setFavorite(mediaId: String, add: Boolean): Boolean = withContext(Dispatchers.IO) {
        if (mediaId.isBlank() || isOtherSource(mediaId)) return@withContext false
        ensureCoreReadyOrThrow()
        callCore("favorite.set", JSONObject().put("seriesId", mediaId).put("add", add))
        true
    }

    suspend fun reportProgress(
        mediaId: String,
        episodeId: String,
        episodeIndex: Int,
        positionMs: Long,
        title: String = "",
        cover: String = "",
        episodeCount: Int = 0,
    ): Boolean = withContext(Dispatchers.IO) {
        if (mediaId.isBlank() || isOtherSource(mediaId)) return@withContext false
        if (!ensureCoreInitialized()) return@withContext false
        val payload = JSONObject()
            .put("seriesId", mediaId)
            .put("vid", episodeId)
            .put("index", episodeIndex.coerceAtLeast(0))
            .put("positionMs", positionMs.coerceAtLeast(0L))
            .put("episodeCount", episodeCount.coerceAtLeast(0))
        if (title.isNotBlank()) payload.put("title", title)
        if (cover.isNotBlank()) payload.put("cover", cover)
        callCoreQuiet("progress.report", payload) != null
    }

    suspend fun deleteHistory(mediaId: String): Boolean = withContext(Dispatchers.IO) {
        if (mediaId.isBlank() || isOtherSource(mediaId)) return@withContext false
        ensureCoreReadyOrThrow()
        callCore("history.delete", JSONObject().put("seriesId", mediaId))
        true
    }

    override suspend fun reportPlayProgress(
        sessionId: String,
        item: OmniMediaItem,
        positionSec: Int,
        durationSec: Int,
        finished: Boolean,
        flush: Boolean,
    ) {
        val seriesId = item.authorId.ifBlank { item.id }
        if (seriesId.isBlank()) return
        val episodeId = if (item.authorId.isNotBlank()) item.id else ""
        val epIndex = Regex("(\\d+)").find(item.badge)
            ?.groupValues?.getOrNull(1)?.toIntOrNull()?.minus(1)?.coerceAtLeast(0) ?: 0
        reportProgress(
            mediaId = seriesId,
            episodeId = episodeId,
            episodeIndex = epIndex,
            positionMs = positionSec.coerceAtLeast(0) * 1000L,
            title = item.title,
            cover = item.cover,
        )
    }

    override suspend fun getHistory(limit: Int): List<OmniMediaItem> =
        if (limit <= 0) emptyList() else getHongguoTrack("history").take(limit)

    override suspend fun clearHistory() {
        blbl.cat3399.omni.OmniHistoryStore.clearWatch(appContext, MODE)
        runCatching {
            val items = getHongguoTrack("history")
            items.forEach { item ->
                val seriesId = item.authorId.ifBlank { item.id }
                if (seriesId.isNotBlank()) {
                    runCatching { deleteHistory(seriesId) }
                }
            }
        }
    }

    private fun coreHotDir(): File = File(appContext.filesDir, CORE_HOT_DIR)
    private fun coreHotFile(): File = File(coreHotDir(), CORE_LIB_FILE)
    private fun coreHotVersionFile(): File = File(coreHotDir(), CORE_VERSION_FILE)
    private fun coreAttemptFile(): File = File(coreHotDir(), CORE_ATTEMPT_FILE)

    private fun ensureCoreReadyOrThrow() {
        if (!ensureCoreInitialized()) {
            throw IOException(lastCoreError.ifBlank { "紅果取源核心尚未就緒" })
        }
    }

    private fun ensureCoreInitialized(): Boolean {
        if (coreInitialized) return true
        synchronized(coreLock) {
            if (coreInitialized) return true
            return try {
                ensureCoreLoadedLocked()

                val abi = try {
                    CoreBridge.nativeAbiVersion()
                } catch (err: Throwable) {
                    if (coreLoadedFromHot) invalidateHotLocked()
                    throw IllegalStateException("Core ABI 讀取失敗: ${err.message}", err)
                }
                if (abi != EXPECTED_ABI_VERSION) {
                    if (coreLoadedFromHot) invalidateHotLocked()
                    Log.w(TAG, "Core ABI 不匹配: got=$abi expected=$EXPECTED_ABI_VERSION")
                }

                val cfg = JSONObject().apply {
                    put("dataDir", appContext.filesDir.absolutePath)
                    put("hostKind", "android-tv")
                    put("lowMemory", true)
                    val mode = prefs.getString(PREF_UPDATE_MODE, "").orEmpty()
                    val customUrl = prefs.getString(PREF_UPDATE_URL, "").orEmpty()
                    if (mode.isNotEmpty()) put("updateMode", mode)
                    if (customUrl.isNotEmpty()) put("customUpdateUrl", customUrl)
                }

                val raw = CoreBridge.nativeInit(cfg.toString())
                val resp = JSONObject(raw.orEmpty().ifEmpty { "{}" })
                if (!resp.optBoolean("ok", false)) {
                    lastCoreError = resp.optString("error", "Core 初始化失敗")
                    Log.e(TAG, lastCoreError)
                    return false
                }

                val data = resp.optJSONObject("data")
                if (data != null) {
                    coreVersion = data.optString("version", "")
                    coreTarget = data.optString("target", "")
                    mediaBaseUrl = data.optString("mediaBaseUrl", "")
                }

                if (mediaBaseUrl.isEmpty()) {
                    lastCoreError = "取源核心未啟動本地媒體服務"
                    Log.e(TAG, lastCoreError)
                    return false
                }

                safeDelete(coreAttemptFile())
                coreInitialized = true
                lastCoreError = ""
                latestUpdateStatus = latestUpdateStatus.copy(
                    coreVersion = coreVersion,
                    loadedFromHot = coreLoadedFromHot,
                )
                Log.i(TAG, "Core 就緒 version=$coreVersion target=$coreTarget hot=$coreLoadedFromHot")
                true
            } catch (t: Throwable) {
                lastCoreError = "取源核心載入失敗：${t.message ?: t.javaClass.simpleName}"
                Log.e(TAG, lastCoreError, t)
                false
            }
        }
    }

    private fun ensureCoreLoadedLocked() {
        if (coreLoaded) return

        val hot = coreHotFile()
        val attempt = coreAttemptFile()
        val verFile = coreHotVersionFile()

        if (!hot.isFile) {
            safeDelete(verFile)
        } else if (hot.length() <= 16 * 1024L) {
            Log.w(TAG, "熱更檔案不完整，清理並載入內建基線")
            invalidateHotLocked()
        } else {
            val baseVer = readBaselineVersion()
            val hotVer = readTextSmall(verFile)
            val isNewer = hotVer.isNotEmpty() && (baseVer.isEmpty() || isVersionNewer(hotVer, baseVer))
            if (!isNewer) {
                Log.w(TAG, "熱更版本無效或未高於基線 (hot=$hotVer base=$baseVer)，清理並回退基線")
                invalidateHotLocked()
            } else {
                val count = readTextSmall(attempt).toIntOrNull() ?: 0
                if (count >= 2) {
                    Log.w(TAG, "熱更連續啟動失敗 $count 次，清理並回退基線")
                    invalidateHotLocked()
                } else {
                    writeTextAtomic(attempt, (count + 1).toString())
                    try {
                        System.load(hot.absolutePath)
                        coreLoadedFromHot = true
                        coreLoaded = true
                        Log.i(TAG, "載入熱更核心 $hotVer > $baseVer: ${hot.absolutePath}")
                        return
                    } catch (err: Throwable) {
                        Log.w(TAG, "熱更加載失敗: ${err.message}，清理並回退基線")
                        invalidateHotLocked()
                    }
                }
            }
        }

        System.loadLibrary(CORE_LIB_NAME)
        coreLoadedFromHot = false
        coreLoaded = true
        Log.i(TAG, "載入內建基線 lib$CORE_LIB_NAME.so")
    }

    private fun invalidateHotLocked() {
        safeDelete(coreHotFile())
        safeDelete(coreAttemptFile())
        safeDelete(coreHotVersionFile())
    }

    private fun maybeCheckCoreUpdateAsync() {
        val now = System.currentTimeMillis()
        val last = prefs.getLong(PREF_LAST_CORE_CHECK, 0L)
        if (now - last in 0..UPDATE_CHECK_INTERVAL_MS) return
        prefs.edit().putLong(PREF_LAST_CORE_CHECK, now).apply()

        updateExecutor.execute {
            try {
                val st = callCoreQuiet("core.update.status", null)
                if (st != null) applyUpdateStatus(st)
                if (latestUpdateStatus.updateMode == "disabled") return@execute

                val check = callCoreQuiet("core.update.check", JSONObject().put("autoDownload", true))
                if (check != null) applyUpdateStatus(check)

                val refreshed = callCoreQuiet("core.update.status", null)
                if (refreshed != null) applyUpdateStatus(refreshed)
            } catch (t: Throwable) {
                Log.w(TAG, "背景檢查 Core 熱更新失敗: ${t.message}")
            }
        }
    }

    private fun applyUpdateStatus(st: JSONObject) {
        val staged = st.optString("stagedVersion", "").trim()
        if (staged.isNotEmpty() && coreHotFile().isFile) {
            writeTextAtomic(coreHotVersionFile(), staged)
        }
        latestUpdateStatus = CoreUpdateStatus(
            coreVersion = coreVersion.ifEmpty {
                try {
                    if (coreInitialized) CoreBridge.nativeVersion().orEmpty() else ""
                } catch (_: Throwable) {
                    ""
                }
            },
            loadedFromHot = coreLoadedFromHot,
            updateMode = st.optString("mode", "default"),
            customUrl = st.optString("customUrl", ""),
            latestVersion = st.optString("latestVersion", ""),
            stagedVersion = staged,
            restartRequired = st.optBoolean("restartRequired", false),
            lastError = st.optString("lastError", ""),
        )
    }

    private fun callCore(action: String, params: JSONObject?): JSONObject {
        if (!coreInitialized) throw IOException("核心尚未初始化")
        val raw = CoreBridge.nativeCall(action, params?.toString() ?: "{}")
            ?: throw IOException("核心返回空回應")
        if (raw.isEmpty()) throw IOException("核心返回空回應")
        val obj = try {
            JSONObject(raw)
        } catch (e: Exception) {
            throw IOException("核心回應解析失敗: ${e.message}", e)
        }
        if (!obj.optBoolean("ok", false)) {
            throw IOException(obj.optString("error", "核心呼叫失敗 ($action)"))
        }
        return obj.optJSONObject("data") ?: JSONObject()
    }

    private fun callCoreQuiet(action: String, params: JSONObject?): JSONObject? = try {
        callCore(action, params)
    } catch (t: Throwable) {
        Log.w(TAG, "action=$action failed: ${t.message}")
        null
    }

    private fun fetchDetail(seriesId: String, bypassMem: Boolean): DetailData {
        if (!bypassMem) {
            detailCache[seriesId]?.takeIf { it.episodes.isNotEmpty() }?.let { return it }
        }
        if (isOtherSource(seriesId)) {
            val detail = otherSourceDetail(seriesId)
            detailCache[seriesId] = detail
            return detail
        }
        val resp = callCore("detail", JSONObject().put("id", seriesId).put("lite", false))
        val o = resp.optJSONObject("detail") ?: throw IOException("詳情資料為空")

        val actors = ArrayList<String>()
        val castArr = o.optJSONArray("cast")
        if (castArr != null) {
            for (i in 0 until castArr.length()) {
                val name = castArr.optJSONObject(i)?.optString("name")?.trim().orEmpty()
                if (name.isNotEmpty()) actors.add(name)
            }
        }
        if (actors.isEmpty()) {
            val actArr = o.optJSONArray("actors")
            if (actArr != null) {
                for (i in 0 until actArr.length()) {
                    val name = actArr.optString(i).trim()
                    if (name.isNotEmpty() && !name.endsWith("出品")) actors.add(name)
                }
            }
        }

        val episodes = ArrayList<EpisodeData>()
        val epArr = o.optJSONArray("episodes")
        if (epArr != null) {
            for (i in 0 until epArr.length()) {
                val eo = epArr.optJSONObject(i) ?: continue
                val vid = eo.optString("vid")
                if (vid.isEmpty()) continue
                episodes.add(
                    EpisodeData(
                        index = eo.optInt("index", i + 1),
                        title = eo.optString("title"),
                        vid = vid,
                        durationSec = eo.optInt("duration"),
                        cover = eo.optString("cover"),
                    ),
                )
            }
        }

        val detail = DetailData(
            title = o.optString("title"),
            cover = o.optString("cover"),
            intro = o.optString("intro"),
            episodeCount = o.optInt("count").takeIf { it > 0 } ?: episodes.size,
            rating = o.optString("rating"),
            heatText = o.optString("heat"),
            hotTag = o.optString("tag"),
            actors = actors,
            episodes = episodes,
        )
        detailCache[seriesId] = detail
        return detail
    }

    private fun isPlayCached(vid: String): Boolean {
        val hit = playCache[vid] ?: return false
        return SystemClock.elapsedRealtime() - hit.cachedAtMs < PLAY_CACHE_TTL_MS
    }

    private fun fetchPlayGears(vid: String, isOther: Boolean): PlayResultData {
        val forceFresh = freshPlayVids.remove(vid)
        if (!forceFresh) {
            val hit = playCache[vid]
            if (hit != null && SystemClock.elapsedRealtime() - hit.cachedAtMs < PLAY_CACHE_TTL_MS) {
                return hit.data
            }
            if (hit != null) playCache.remove(vid)
        }

        val data = if (isOther) {
            otherSourcePlay(vid)
        } else {
            val req = JSONObject().put("vid", vid)
            if (forceFresh) req.put("fresh", true)
            val res = callCore("play", req)
            val gears = ArrayList<GearData>()
            val arr = res.optJSONArray("gears")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val def = o.optString("definition", "720p")
                    gears.add(
                        GearData(
                            definition = def,
                            codec = o.optString("codec", "h264"),
                            width = o.optInt("width"),
                            height = o.optInt("height"),
                            fps = o.optDouble("fps", 0.0).toFloat(),
                            size = o.optLong("size"),
                            mainUrl = buildCoreMediaUrl(vid, def),
                        ),
                    )
                }
            }
            if (gears.isEmpty()) {
                val fallbackUrl = res.optString("mediaUrl")
                if (fallbackUrl.isNotEmpty()) {
                    gears.add(
                        GearData(
                            definition = res.optString("definition", "720p"),
                            codec = "h264",
                            width = res.optInt("width", 720),
                            height = res.optInt("height", 1280),
                            fps = 0f,
                            size = 0L,
                            mainUrl = fallbackUrl,
                        ),
                    )
                }
            }
            val coreHeaders = parseHeadersObject(res.optJSONObject("headers"))
            PlayResultData(gears = gears, headers = coreHeaders)
        }

        if (data.gears.isNotEmpty()) {
            playCache[vid] = CachedGears(data, SystemClock.elapsedRealtime())
        }
        return data
    }

    private fun buildCoreMediaUrl(vid: String, definition: String): String {
        val base = mediaBaseUrl.trimEnd('/')
        if (base.isEmpty()) return ""
        val q = urlEncode(definition.ifBlank { "720p" })
        return "$base/media/$vid.mp4?q=$q"
    }

    private fun buildPlaybackHeaders(
        seriesId: String,
        streamUrl: String,
        coreHeaders: Map<String, String>,
    ): Map<String, String> {
        val headers = LinkedHashMap<String, String>()
        headers.putAll(coreHeaders)

        val src = otherSourceOf(seriesId)
        val hasUa = headers.keys.any { it.equals("User-Agent", ignoreCase = true) }
        val hasReferer = headers.keys.any { it.equals("Referer", ignoreCase = true) }
        val hasCookie = headers.keys.any { it.equals("Cookie", ignoreCase = true) }

        when (src) {
            SOURCE_HEMA -> {
                if (!hasUa) headers["User-Agent"] = BROWSER_UA
                if (!hasReferer) headers["Referer"] = "$HEMA_BASE/"
                headers.putIfAbsentCompat("Origin", HEMA_BASE)
                headers.putIfAbsentCompat("pname", "www.kuaikaw.cn")
            }

            SOURCE_XIFAN -> {
                if (!hasUa) headers["User-Agent"] = BROWSER_UA
                if (!hasReferer) headers["Referer"] = "$XIFAN_BASE/"
            }

            else -> {
                if (!hasUa) headers["User-Agent"] = buildRedFruitUserAgent(includeTtNet = true)
                if (!hasReferer) {
                    val refBase = mediaBaseUrl.takeIf { it.isNotBlank() && streamUrl.startsWith(it) }
                        ?: "https://p3-novel.byteimg.com"
                    headers["Referer"] = "${refBase.trimEnd('/')}/"
                }
                if (!hasCookie && signedIn) {
                    headers["Cookie"] = "managed-by-core=1"
                }
            }
        }
        return headers
    }

    private fun resolveSeriesId(mediaId: String, episodeId: String): String {
        val m = mediaId.trim()
        if (m.isNotEmpty()) return m
        val ep = episodeId.trim()
        if (isOtherSource(ep)) {
            val cut = ep.lastIndexOf(':')
            if (cut > 0) return ep.substring(0, cut)
        }
        return ep
    }

    private fun resolveEpisodeVid(detail: DetailData, episodeId: String): String? {
        val ep = episodeId.trim()
        if (ep.isNotEmpty()) {
            detail.episodes.firstOrNull { it.vid == ep }?.let { return it.vid }
            val idx = ep.toIntOrNull()
            if (idx != null && idx in 1..detail.episodes.size && !isOtherSource(ep)) {
                return detail.episodes[idx - 1].vid
            }
            return ep
        }
        return detail.episodes.firstOrNull()?.vid
    }

    private fun ensureDefaultQualityProfile() {
        if (prefs.getString(PREF_QUALITY_PROFILE, "") != "1080p-default-v2") {
            prefs.edit()
                .putString(PREF_QUALITY, "1080p")
                .putString(PREF_QUALITY_PROFILE, "1080p-default-v2")
                .apply()
        }
        if (!prefs.contains(PREF_DECODE_RUNG)) {
            prefs.edit().putInt(PREF_DECODE_RUNG, 0).apply()
        }
    }

    private fun maxShortSide(): Int {
        if (prefs.getInt(PREF_DECODE_1080, 0) >= 0) return 1080
        val failedAt = prefs.getLong(PREF_DECODE_1080_AT, 0L)
        if (System.currentTimeMillis() - failedAt > FAIL_1080_TTL_MS) {
            prefs.edit().putInt(PREF_DECODE_1080, 0).remove(PREF_DECODE_1080_AT).apply()
            return 1080
        }
        return 720
    }

    private fun filterCompatibleGears(gears: List<GearData>): List<GearData> {
        val supported = gears.filter { !it.isProprietary() && it.mainUrl.isNotBlank() }
        if (supported.isEmpty()) return emptyList()

        val h264 = supported.filter { it.isH264() }
        if (h264.isNotEmpty()) return h264

        val codecs = try {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        } catch (_: Throwable) {
            return smallestGearList(supported)
        }

        val hwHevc = ArrayList<MediaCodecInfo>()
        for (codec in codecs) {
            if (codec.isEncoder) continue
            val hasHevc = codec.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_HEVC, ignoreCase = true) }
            if (hasHevc && isHardwareCodec(codec)) hwHevc.add(codec)
        }
        if (hwHevc.isEmpty()) return smallestGearList(supported)

        val matched = supported.filter { g ->
            if (g.isH265() || g.codec.isBlank()) {
                supportsHevcSize(hwHevc, g.width, g.height, g.fps)
            } else {
                true
            }
        }
        return matched.ifEmpty { smallestGearList(supported) }
    }

    private fun smallestGearList(gears: List<GearData>): List<GearData> {
        val smallest = gears.minWithOrNull(
            compareBy<GearData> { val s = it.shortSide(); if (s > 0) s else Int.MAX_VALUE }
                .thenBy { it.codecRank() },
        )
        return if (smallest != null) listOf(smallest) else emptyList()
    }

    private fun isHardwareCodec(codec: MediaCodecInfo): Boolean {
        val name = codec.name.lowercase(Locale.US)
        val swByName = name.startsWith("omx.google.") ||
            name.startsWith("c2.android.") ||
            name.startsWith("omx.ffmpeg.") ||
            name.startsWith("c2.ffmpeg.") ||
            name.contains(".sw.") ||
            name.endsWith(".sw")
        if (swByName) return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                !codec.isSoftwareOnly && codec.isHardwareAccelerated
            } catch (_: RuntimeException) {
                true
            }
        } else {
            true
        }
    }

    private fun supportsHevcSize(
        decoders: List<MediaCodecInfo>,
        width: Int,
        height: Int,
        fps: Float,
    ): Boolean {
        if (width <= 0 || height <= 0) return true
        for (codec in decoders) {
            try {
                val video = codec.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_HEVC).videoCapabilities
                    ?: continue
                val ok = if (fps > 0f) {
                    video.areSizeAndRateSupported(width, height, fps.toDouble())
                } else {
                    video.isSizeSupported(width, height)
                }
                if (ok) return true
            } catch (_: Throwable) {
            }
        }
        return false
    }

    private fun pickGear(gears: List<GearData>, requestedQuality: String): GearData? {
        if (gears.isEmpty()) return null
        val cap = maxShortSide()
        val allowed = gears.filter { it.shortSide() <= cap }.ifEmpty { gears }
        val prefer = requestedQuality.trim()
            .takeIf { it.isNotEmpty() && !it.equals("auto", ignoreCase = true) }
            ?: prefs.getString(PREF_QUALITY, "1080p").orEmpty()
                .takeIf { it.isNotEmpty() && !it.equals("auto", ignoreCase = true) }
            ?: ""

        if (prefer.isNotEmpty()) {
            val exact = allowed
                .filter { it.definition.equals(prefer, ignoreCase = true) }
                .minByOrNull { it.codecRank() }
            if (exact != null) return exact
        }

        return allowed.maxWithOrNull(
            compareBy<GearData> { it.shortSide() }
                .thenByDescending { -it.codecRank() },
        )
    }

    private fun isOtherSource(id: String?): Boolean =
        id != null && (id.startsWith("$SOURCE_XIFAN:") || id.startsWith("$SOURCE_HEMA:"))

    private fun otherSourceOf(id: String?): String = when {
        id == null -> ""
        id.startsWith("$SOURCE_XIFAN:") -> SOURCE_XIFAN
        id.startsWith("$SOURCE_HEMA:") -> SOURCE_HEMA
        else -> ""
    }

    private fun otherSourceLabel(source: String): String = when (source) {
        SOURCE_XIFAN -> "西飯"
        SOURCE_HEMA -> "河馬"
        else -> "紅果"
    }

    private fun otherSourceGenres(source: String): List<OtherGenre> {
        val hit = otherGenreCache[source]
        if (hit != null && hit.first > System.currentTimeMillis()) return hit.second

        val out = ArrayList<OtherGenre>()
        val seen = LinkedHashSet<String>()
        if (source == SOURCE_XIFAN) {
            val r = xifanGet("/xifan/drama/portalPage", "reqType=duanjuCategory")
            for (c in xifanContents(r)) {
                val v = c.optJSONObject("categoryItemVo") ?: continue
                val subs = v.optJSONArray("subCategories")
                val list = ArrayList<JSONObject>()
                if (subs != null) {
                    for (i in 0 until subs.length()) subs.optJSONObject(i)?.let { list.add(it) }
                } else {
                    list.add(v)
                }
                for (s in list) {
                    val id = s.optInt("categoryId")
                    val label = s.optString("oppoCategory").trim()
                    if (id <= 0 || label.isEmpty() || !seen.add(label)) continue
                    out.add(OtherGenre("$id-$label", label, id, s.optInt("version", 1).coerceAtLeast(1)))
                }
            }
        } else {
            val d = hemaNextData(httpGet("$HEMA_BASE/browse", isHema = true))
            val list = d.optJSONArray("typeThreeList")
            if (list != null) {
                for (i in 0 until list.length()) {
                    val x = list.optJSONObject(i) ?: continue
                    val ids = x.optJSONArray("typeThreeIds") ?: continue
                    val label = x.optString("name").trim()
                    if (ids.length() == 0 || label.isEmpty()) continue
                    val slug = (0 until ids.length()).joinToString("-") { ids.optString(it) }
                    if (slug == "0" || !seen.add(slug)) continue
                    out.add(OtherGenre(slug, label, 0, 0))
                }
            }
        }
        if (out.isEmpty()) throw IOException("${otherSourceLabel(source)}未返回題材")
        otherGenreCache[source] = (System.currentTimeMillis() + GENRE_CACHE_TTL_MS) to out
        return out
    }

    private fun otherSourceBrowse(source: String, genre: String, page: Int): OtherPage {
        val pg = page.coerceAtLeast(1)
        val items = ArrayList<OmniMediaItem>()
        val more: Boolean
        if (source == SOURCE_XIFAN) {
            val gs = otherSourceGenres(source)
            val g = gs.firstOrNull {
                if (genre.isNotEmpty()) it.slug == genre else it.label == "都市"
            } ?: gs.first()
            val r = xifanGet(
                "/xifan/drama/portalPage",
                "reqType=aggregationPage&offset=${(pg - 1) * 30}&categoryId=${g.id}" +
                    "&categoryNames=${urlEncode(g.label)}&categoryVersion=${g.version}",
            )
            for (c in xifanContents(r)) {
                parseXifanSeries(c.optJSONObject("duanjuVo"))?.let { items.add(it) }
            }
            more = r.optBoolean("hasMore") && items.isNotEmpty()
        } else {
            val slug = genre.ifEmpty { "0" }
            val path = if (slug == "0" && pg == 1) "/browse" else "/browse/$slug" + if (pg > 1) "/$pg" else ""
            val html = httpGet("$HEMA_BASE$path", isHema = true)
            val d = hemaNextData(html)
            val books = d.optJSONArray("bookList")
            if (books != null) {
                for (i in 0 until books.length()) {
                    parseHemaSeries(books.optJSONObject(i))?.let { items.add(it) }
                }
            }
            more = items.isNotEmpty() && html.contains("href=\"/browse/$slug/${pg + 1}\"")
        }
        return OtherPage(items = items, more = more, nextPage = pg + 1)
    }

    private fun otherSourceSearch(source: String, keyword: String, page: Int): OtherPage {
        val pg = page.coerceAtLeast(1)
        val items = ArrayList<OmniMediaItem>()
        val more: Boolean
        if (source == SOURCE_XIFAN) {
            val r = xifanGet("/xifan/search/getSearchList", "keyword=${urlEncode(keyword)}&pageIndex=$pg")
            for (c in xifanContents(r)) {
                parseXifanSeries(c.optJSONObject("duanjuVo"))?.let { items.add(it) }
            }
            more = r.optBoolean("hasMore") && items.isNotEmpty()
        } else {
            val body = JSONObject()
                .put("sourceType", 1)
                .put("keyword", keyword)
                .put("index", pg)
            val r = JSONObject(hemaPost("$HEMA_BASE/seo/video/6007", body.toString()))
            val d = r.optJSONObject("data")
            val books = d?.optJSONArray("bookList")
            if (books != null) {
                for (i in 0 until books.length()) {
                    parseHemaSeries(books.optJSONObject(i))?.let { items.add(it) }
                }
            }
            more = d != null && d.optInt("isMore") == 1 && items.isNotEmpty()
        }
        return OtherPage(items = items, more = more, nextPage = pg + 1)
    }

    private fun otherSourceDetail(seriesId: String): DetailData {
        val episodes = ArrayList<EpisodeData>()
        if (seriesId.startsWith("$SOURCE_XIFAN:")) {
            val p = seriesId.split(":")
            if (p.size != 3) throw IOException("西飯劇集編號無效")
            val r = xifanGet(
                "/xifan/drama/getDuanjuInfo",
                "source=${urlEncode(p[1])}&duanjuId=${urlEncode(p[2])}",
            )
            val epArr = r.optJSONArray("episodeList")
            if (epArr != null) {
                for (i in 0 until epArr.length()) {
                    val e = epArr.optJSONObject(i) ?: continue
                    if (!e.optBoolean("unlock")) continue
                    val vid = "$seriesId:${e.optString("episodeId")}"
                    val playUrl = httpsOnly(e.optString("playUrl"))
                    if (playUrl.isEmpty()) continue
                    episodes.add(
                        EpisodeData(
                            index = e.optInt("index", i + 1),
                            title = stripHtml(e.optString("title")),
                            vid = vid,
                            durationSec = e.optDouble("videoDuration", 0.0).toInt(),
                            cover = httpsOnly(e.optString("coverImageUrl")),
                        ),
                    )
                    otherPlayMap[vid] = OtherPlayEntry(
                        url = playUrl,
                        width = e.optInt("videoWidth"),
                        height = e.optInt("videoHeight"),
                        size = e.optLong("videoSize"),
                    )
                }
            }
            return DetailData(
                title = stripHtml(r.optString("title")).ifEmpty { "未命名短劇" },
                cover = httpsOnly(r.optString("coverImageUrl")),
                intro = stripHtml(r.optString("desc")),
                episodeCount = episodes.size,
                rating = "",
                heatText = r.optString("playViewText"),
                hotTag = "西飯",
                actors = emptyList(),
                episodes = episodes,
            )
        } else if (seriesId.startsWith("$SOURCE_HEMA:")) {
            val book = seriesId.removePrefix("$SOURCE_HEMA:")
            val r = hemaNextData(httpGet("$HEMA_BASE/drama/$book", isHema = true))
            val info = r.optJSONObject("bookInfoVo")
                ?: throw IOException("河馬返回的劇集資料異常")
            if (book != info.optString("bookId")) throw IOException("河馬返回的劇集與請求不一致")
            val ch = r.optJSONArray("chapterList")
            if (ch != null) {
                for (i in 0 until ch.length()) {
                    val e = ch.optJSONObject(i) ?: continue
                    if (e.optString("isCharge") != "0") continue
                    val v = e.optJSONObject("chapterVideoVo") ?: continue
                    val url = httpsOnly(v.optString("mp4720p")).ifEmpty { httpsOnly(v.optString("mp4")) }
                    if (url.isEmpty()) continue
                    val vid = "$seriesId:${e.optString("chapterId")}"
                    episodes.add(
                        EpisodeData(
                            index = e.optInt("chapterIndex", i + 1),
                            title = stripHtml(e.optString("chapterName")),
                            vid = vid,
                            durationSec = 0,
                            cover = "",
                        ),
                    )
                    otherPlayMap[vid] = OtherPlayEntry(url = url, width = 720, height = 1280, size = 0L)
                }
            }
            return DetailData(
                title = stripHtml(info.optString("bookName")).ifEmpty { "未命名短劇" },
                cover = httpsOnly(info.optString("coverWap")),
                intro = stripHtml(info.optString("introduction")),
                episodeCount = episodes.size,
                rating = "",
                heatText = "",
                hotTag = "河馬",
                actors = emptyList(),
                episodes = episodes,
            )
        }
        throw IllegalArgumentException("不支援的備援片源: $seriesId")
    }

    private fun otherSourcePlay(vid: String): PlayResultData {
        var hit = otherPlayMap[vid]
        if (hit == null) {
            val cut = vid.lastIndexOf(':')
            if (cut > 0) {
                otherSourceDetail(vid.substring(0, cut))
                hit = otherPlayMap[vid]
            }
        }
        if (hit == null || hit.url.isEmpty()) {
            throw IOException("此集需要在官方 App 解鎖")
        }
        val finalUrl = if (hit.url.contains("youlishipin.com")) resolveRedirects(hit.url) else hit.url
        val w = if (hit.width > 0 && hit.height > 0) hit.width else 720
        val h = if (hit.width > 0 && hit.height > 0) hit.height else 1280
        return PlayResultData(
            gears = listOf(
                GearData(
                    definition = "720p",
                    codec = "h264",
                    width = w,
                    height = h,
                    fps = 0f,
                    size = hit.size,
                    mainUrl = finalUrl,
                ),
            ),
            headers = emptyMap(),
        )
    }

    private fun xifanGet(path: String, query: String): JSONObject {
        val j = JSONObject(
            httpGet("$XIFAN_BASE$path?$query&version=2001001&androidVersionCode=28", isHema = false),
        )
        if (j.optInt("ret", -1) != 0 || j.optJSONObject("result") == null) {
            throw IOException("西飯來源暫不可用")
        }
        return j.getJSONObject("result")
    }

    private fun xifanContents(r: JSONObject): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        val els = r.optJSONArray("elements") ?: return out
        for (i in 0 until els.length()) {
            val cs = els.optJSONObject(i)?.optJSONArray("contents") ?: continue
            for (k in 0 until cs.length()) {
                cs.optJSONObject(k)?.let { out.add(it) }
            }
        }
        return out
    }

    private fun hemaNextData(html: String): JSONObject {
        val m = NEXT_DATA_PATTERN.matcher(html)
        if (!m.find()) throw IOException("河馬目錄資料異常")
        val json = m.group(1) ?: throw IOException("河馬目錄資料為空")
        return JSONObject(json).getJSONObject("props").getJSONObject("pageProps")
    }

    private fun httpGet(url: String, isHema: Boolean): String {
        val builder = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", BROWSER_UA)
            .header("Accept", if (isHema) "text/html" else "application/json")
        if (isHema) {
            builder.header("pname", "www.kuaikaw.cn")
            builder.header("Referer", "$HEMA_BASE/")
        }
        noRedirectClient.newCall(builder.build()).execute().use { resp ->
            if (resp.code != 200) throw IOException("HTTP ${resp.code}")
            return readBoundedBody(resp.body?.byteStream())
        }
    }

    private fun hemaPost(url: String, jsonBody: String): String {
        val req = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("User-Agent", "Mozilla/5.0")
            .header("pname", "www.kuaikaw.cn")
            .header("Origin", HEMA_BASE)
            .header("Referer", "$HEMA_BASE/")
            .build()
        failFastClient.newCall(req).execute().use { resp ->
            if (resp.code != 200) throw IOException("HTTP ${resp.code}")
            return readBoundedBody(resp.body?.byteStream())
        }
    }

    private fun resolveRedirects(url: String): String {
        var cur = url
        for (i in 0 until 5) {
            val req = Request.Builder()
                .url(cur)
                .head()
                .header("User-Agent", "Mozilla/5.0")
                .build()
            val location = noRedirectClient.newCall(req).execute().use { resp ->
                if (resp.code / 100 != 3) return cur
                resp.header("Location")
            }
            if (location.isNullOrEmpty()) return cur
            cur = URL(URL(cur), location).toString()
        }
        return cur
    }

    private fun readBoundedBody(input: java.io.InputStream?): String {
        input ?: throw IOException("回應內容為空")
        input.use { s ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            var total = 0
            while (true) {
                val n = s.read(buf)
                if (n <= 0) break
                total += n
                if (total > MAX_RESPONSE_BYTES) throw IOException("回應過大")
                out.write(buf, 0, n)
            }
            return out.toString("UTF-8")
        }
    }

    private fun parseXifanSeries(v: JSONObject?): OmniMediaItem? {
        if (v == null) return null
        val src = v.optString("source")
        val id = v.optString("duanjuId")
        val title = stripHtml(v.optString("title"))
        if (src.isEmpty() || id.isEmpty() || title.isEmpty()) return null
        val totalEp = v.optInt("total")
        val cats = v.optJSONArray("categories")
        val catList = ArrayList<String>()
        if (cats != null) {
            for (i in 0 until cats.length()) {
                if (catList.size >= 4) break
                val c = stripHtml(cats.optString(i))
                if (c.isNotEmpty() && !c.contains("集")) catList.add(c)
            }
        }
        val playText = v.optString("playViewText").trim()
        val subtitle = buildList {
            if (catList.isNotEmpty()) add(catList.joinToString("/"))
            if (totalEp > 0) add("全${totalEp}集")
            if (playText.isNotEmpty()) add(playText)
        }.joinToString(" · ")
        return OmniMediaItem(
            source = MODE,
            id = "$SOURCE_XIFAN:$src:$id",
            title = title,
            author = "西飯",
            subtitle = subtitle,
            badge = if (totalEp > 0) "全${totalEp}集" else "西飯",
            cover = httpsOnly(v.optString("coverImageUrl")),
            isVertical = true,
            aspect = "9:16",
        )
    }

    private fun parseHemaSeries(b: JSONObject?): OmniMediaItem? {
        if (b == null) return null
        val id = b.optString("bookId")
        val title = stripHtml(b.optString("bookName"))
        if (!DIGITS_ONLY_REGEX.matches(id) || title.isEmpty()) return null
        val totalEp = b.optString("totalChapterNum", "0").toIntOrNull() ?: 0
        val tags = b.optJSONArray("bookTypeThree")
        val catList = ArrayList<String>()
        if (tags != null) {
            for (i in 0 until tags.length()) {
                if (catList.size >= 4) break
                val name = tags.optJSONObject(i)?.optString("name").orEmpty().trim()
                if (name.isNotEmpty()) catList.add(name)
            }
        }
        val subtitle = buildList {
            if (catList.isNotEmpty()) add(catList.joinToString("/"))
            if (totalEp > 0) add("全${totalEp}集")
        }.joinToString(" · ")
        return OmniMediaItem(
            source = MODE,
            id = "$SOURCE_HEMA:$id",
            title = title,
            author = "河馬",
            subtitle = subtitle,
            badge = if (totalEp > 0) "全${totalEp}集" else "河馬",
            cover = httpsOnly(b.optString("coverWap")),
            isVertical = true,
            aspect = "9:16",
        )
    }

    private fun parseSeriesItems(arr: JSONArray?): List<OmniMediaItem> {
        if (arr == null) return emptyList()
        val out = ArrayList<OmniMediaItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").ifEmpty { o.optString("seriesId") }
            if (id.isEmpty()) continue
            val title = o.optString("title")
            val epCount = o.optInt("episodes", o.optInt("episodeCount"))
            val plays = o.optLong("plays", o.optLong("playCount"))
            val category = cleanCategoryNames(o.optString("category"))
            val rank = o.optInt("rank")
            val epText = if (epCount > 0) "全${epCount}集" else ""
            val playText = formatPlayCount(plays)
            val subtitle = listOf(category, epText, playText).filter { it.isNotBlank() }.joinToString(" · ")
            out.add(
                OmniMediaItem(
                    source = MODE,
                    id = id,
                    title = title,
                    author = category.ifEmpty { "紅果短劇" },
                    subtitle = subtitle,
                    badge = if (rank > 0) "TOP $rank" else epText,
                    cover = compatibleImageUrl(o.optString("cover")),
                    durationSec = o.optInt("durationSec", 0),
                    isVertical = true,
                    aspect = "9:16",
                ),
            )
        }
        return out
    }

    private fun parseTrackItems(arr: JSONArray?): List<OmniMediaItem> {
        if (arr == null) return emptyList()
        val out = ArrayList<OmniMediaItem>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("seriesId").ifEmpty { o.optString("id") }
            if (id.isEmpty()) continue
            val epIdx = o.optInt("episodeIndex", 0)
            val epCount = o.optInt("episodeCount", 0)
            val posMs = o.optInt("positionMs", 0)
            val durMs = o.optInt("durationMs", 0)
            val timeMs = o.optLong("time", 0L)
            val badge = if (epIdx >= 0) "第${epIdx + 1}集" else ""
            val subtitle = buildList {
                if (badge.isNotEmpty()) add("看到$badge")
                if (epCount > 0) add("全${epCount}集")
                val pub = o.optString("publishText").trim()
                if (pub.isNotEmpty()) add(pub)
            }.joinToString(" · ")
            out.add(
                OmniMediaItem(
                    source = MODE,
                    id = id,
                    title = o.optString("title"),
                    author = "紅果短劇",
                    subtitle = subtitle,
                    badge = badge,
                    cover = compatibleImageUrl(o.optString("cover")),
                    durationSec = (durMs / 1000).coerceAtLeast(0),
                    progressSec = (posMs / 1000).coerceAtLeast(0),
                    isVertical = true,
                    aspect = "9:16",
                    watchedAtMs = timeMs,
                ),
            )
        }
        return out
    }

    private fun toEpisodeMediaItem(
        seriesId: String,
        detail: DetailData,
        ep: EpisodeData,
        fallbackIndex: Int,
    ): OmniMediaItem {
        val number = if (ep.index > 0) ep.index else fallbackIndex
        val title = if (ep.title.isNotBlank()) "第${number}集 · ${ep.title}" else "第${number}集"
        val subtitle = buildList {
            if (ep.durationSec > 0) add("${ep.durationSec}秒")
            if (detail.heatText.isNotBlank()) add(detail.heatText)
        }.joinToString(" · ")
        return OmniMediaItem(
            source = MODE,
            id = ep.vid,
            title = title,
            author = detail.title,
            authorId = seriesId,
            subtitle = subtitle,
            badge = "第${number}集",
            cover = compatibleImageUrl(ep.cover.ifBlank { detail.cover }),
            durationSec = ep.durationSec,
            isVertical = true,
            aspect = "9:16",
        )
    }

    private fun refreshAuthInternal() {
        val data = callCoreQuiet("me", null) ?: return
        val nowLogged = data.optBoolean("loggedIn", false)
        val pf = data.optJSONObject("profile")
        synchronized(this) {
            signedIn = nowLogged
            if (nowLogged && pf != null) {
                cachedUid = pf.optString("uid", cachedUid)
                cachedAccountName = pf.optString("name", cachedAccountName)
                cachedAvatar = pf.optString("avatar", cachedAvatar)
                cachedVip = pf.optBoolean("vip", cachedVip)
            } else if (!nowLogged) {
                cachedUid = ""
                cachedAccountName = ""
                cachedAvatar = ""
                cachedVip = false
            }
        }
        prefs.edit()
            .putBoolean(PREF_LOGGED_IN, nowLogged)
            .apply {
                if (nowLogged && pf != null) putString(PREF_PROFILE, pf.toString())
                else if (!nowLogged) remove(PREF_PROFILE)
            }
            .apply()
    }

    private fun restoreProfileFromPrefs() {
        try {
            val raw = prefs.getString(PREF_PROFILE, null) ?: return
            val pf = JSONObject(raw)
            cachedUid = pf.optString("uid")
            cachedAccountName = pf.optString("name")
            cachedAvatar = pf.optString("avatar")
            cachedVip = pf.optBoolean("vip")
        } catch (_: Throwable) {
        }
    }

    private fun buildRedFruitUserAgent(includeTtNet: Boolean): String {
        val sb = StringBuilder()
            .append("com.phoenix.read/74132")
            .append(" (Linux; U; Android ").append(Build.VERSION.RELEASE)
            .append("; ").append(Locale.getDefault().toString())
        val model = Build.MODEL
        if (!model.isNullOrEmpty()) sb.append("; ").append(model)
        val buildId = Build.ID
        if (!buildId.isNullOrEmpty()) sb.append("; Build/").append(buildId)
        if (includeTtNet) {
            sb.append("; Cronet/TTNetVersion:04657795 2026-01-23 QuicVersion:c67e9834 2025-09-08)")
        } else {
            sb.append(')')
        }
        return sb.toString()
    }

    private fun compatibleImageUrl(input: String?): String {
        if (input.isNullOrBlank()) return ""
        var url = input.trim()
        if (url.startsWith("http://")) {
            try {
                val h = URI(url).host
                if (h != null && (
                        h.endsWith(".fqnovelpic.com") ||
                            h.endsWith(".byteimg.com") ||
                            h.endsWith(".snssdk.com") ||
                            h.endsWith(".pstatp.com")
                        )
                ) {
                    url = "https://" + url.substring(7)
                }
            } catch (_: Exception) {
            }
        }
        try {
            val uri = URI(url)
            val host = uri.host
            val path = uri.path
            if (host != null && path != null &&
                (host.endsWith(".fqnovelpic.com") || host.endsWith(".byteimg.com"))
            ) {
                for (seg in arrayOf("/novel-pic/", "/novel-static/")) {
                    val idx = path.indexOf(seg)
                    if (idx >= 0) {
                        val id = path.substring(idx + seg.length).split('~', '.')[0]
                        if (HEX_32_REGEX.matches(id)) {
                            return "https://p3-novel.byteimg.com/img$seg$id~tplv-noop.jpeg"
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return url
    }

    private fun parseHeadersObject(obj: JSONObject?): Map<String, String> {
        if (obj == null) return emptyMap()
        val out = LinkedHashMap<String, String>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val v = obj.optString(k)
            if (k.isNotBlank() && v.isNotBlank()) out[k] = v
        }
        return out
    }

    private fun MutableMap<String, String>.putIfAbsentCompat(key: String, value: String) {
        if (keys.none { it.equals(key, ignoreCase = true) }) this[key] = value
    }

    private fun cleanCategoryNames(raw: String): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("[")) return trimmed
        return try {
            val a = JSONArray(trimmed)
            val out = ArrayList<String>()
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i)
                val v = o?.optString("name")?.ifEmpty { o.optString("category_name") }
                    ?: a.optString(i)
                if (v.isNotBlank()) out.add(v.trim())
            }
            out.joinToString(",")
        } catch (_: Exception) {
            trimmed
        }
    }

    private fun formatPlayCount(playCount: Long): String = when {
        playCount <= 0 -> ""
        playCount >= 100_000_000L -> String.format(Locale.US, "%.1f億次播放", playCount / 100_000_000.0)
        playCount >= 10_000L -> String.format(Locale.US, "%.1f萬次播放", playCount / 10_000.0)
        else -> "${playCount}次播放"
    }

    private fun parseQualityNumber(def: String): Int =
        QUALITY_NUMBER_REGEX.find(def)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

    private fun urlEncode(value: String): String = try {
        URLEncoder.encode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

    private fun stripHtml(raw: String?): String =
        raw?.replace(HTML_TAG_REGEX, "")?.replace(LINE_BREAK_REGEX, " ")?.trim().orEmpty()

    private fun httpsOnly(raw: String?): String =
        raw?.takeIf { it.startsWith("https://") }.orEmpty()

    private fun readBaselineVersion(): String = try {
        appContext.assets.open("core_version.txt").use { input ->
            val buf = ByteArray(64)
            val n = input.read(buf)
            if (n <= 0) "" else String(buf, 0, n, Charsets.UTF_8).trim()
        }
    } catch (_: Throwable) {
        ""
    }

    private fun readTextSmall(file: File): String {
        if (!file.isFile) return ""
        return try {
            FileInputStream(file).use { input ->
                val buf = ByteArray(64)
                val n = input.read(buf)
                if (n <= 0) "" else String(buf, 0, n, Charsets.UTF_8).trim()
            }
        } catch (_: Throwable) {
            ""
        }
    }

    private fun writeTextAtomic(file: File, text: String) {
        try {
            val dir = file.parentFile
            if (dir != null && !dir.exists()) dir.mkdirs()
            val tmp = File(dir, "${file.name}.tmp")
            FileOutputStream(tmp, false).use { it.write(text.toByteArray(Charsets.UTF_8)) }
            if (!tmp.renameTo(file)) {
                safeDelete(file)
                tmp.renameTo(file)
            }
        } catch (_: Throwable) {
        }
    }

    private fun safeDelete(file: File) {
        try {
            if (file.exists()) file.delete()
        } catch (_: Throwable) {
        }
    }

    private fun isVersionNewer(candidate: String, current: String): Boolean {
        val a = versionParts(candidate)
        val b = versionParts(current)
        for (i in 0 until 4) {
            if (a[i] != b[i]) return a[i] > b[i]
        }
        return false
    }

    private fun versionParts(v: String): IntArray {
        val out = IntArray(4)
        var head = v.trim()
        if (head.startsWith("v") || head.startsWith("V")) head = head.substring(1)
        val cutDash = head.indexOf('-')
        val cutPlus = head.indexOf('+')
        val cut = when {
            cutDash >= 0 && cutPlus >= 0 -> minOf(cutDash, cutPlus)
            cutDash >= 0 -> cutDash
            else -> cutPlus
        }
        if (cut >= 0) head = head.substring(0, cut)
        val parts = head.split('.')
        for (i in 0 until minOf(4, parts.size)) {
            out[i] = parts[i].trim().toIntOrNull() ?: 0
        }
        return out
    }

    private fun encodeCursor(state: CursorState): String {
        val json = JSONObject()
            .put("o", state.offset)
            .put("p", state.page)
            .put("c", state.cell)
            .put("s", state.session)
        return Base64.encodeToString(
            json.toString().toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
    }

    private fun decodeCursor(cursor: String): CursorState {
        val trimmed = cursor.trim()
        if (trimmed.isEmpty()) return CursorState()
        trimmed.toIntOrNull()?.let { n ->
            return CursorState(offset = n.coerceAtLeast(0), page = n.coerceAtLeast(1))
        }
        return try {
            val raw = String(
                Base64.decode(trimmed, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                Charsets.UTF_8,
            )
            val o = JSONObject(raw)
            CursorState(
                offset = o.optInt("o", 0),
                page = o.optInt("p", 1),
                cell = o.optString("c", ""),
                session = o.optString("s", ""),
            )
        } catch (_: Throwable) {
            CursorState()
        }
    }

    private data class CursorState(
        val offset: Int = 0,
        val page: Int = 1,
        val cell: String = "",
        val session: String = "",
    )

    private data class EpisodeData(
        val index: Int,
        val title: String,
        val vid: String,
        val durationSec: Int,
        val cover: String,
    )

    private data class DetailData(
        val title: String,
        val cover: String,
        val intro: String,
        val episodeCount: Int,
        val rating: String,
        val heatText: String,
        val hotTag: String,
        val actors: List<String>,
        val episodes: List<EpisodeData>,
    )

    private data class GearData(
        val definition: String,
        val codec: String,
        val width: Int,
        val height: Int,
        val fps: Float,
        val size: Long,
        val mainUrl: String,
    ) {
        fun shortSide(): Int {
            val side = minOf(width, height)
            if (side > 0) return side
            return QUALITY_NUMBER_REGEX.find(definition)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        }

        fun isH264(): Boolean {
            val c = codec.lowercase(Locale.US).trim()
            return c == "h264" || c == "avc" || c == "avc1" || c.contains("h.264")
        }

        fun isH265(): Boolean {
            val c = codec.lowercase(Locale.US).trim()
            return c == "h265" || c == "hevc" || c.contains("h.265")
        }

        fun isProprietary(): Boolean {
            val c = codec.lowercase(Locale.US)
            return c.contains("bytevc") || c.contains("bvc") || c.contains("vvc")
        }

        fun codecRank(): Int = when {
            isH264() -> 0
            isH265() -> 1
            isProprietary() -> 3
            else -> 2
        }
    }

    private data class PlayResultData(
        val gears: List<GearData>,
        val headers: Map<String, String>,
    )

    private data class CachedGears(
        val data: PlayResultData,
        val cachedAtMs: Long,
    )

    private data class OtherGenre(
        val slug: String,
        val label: String,
        val id: Int,
        val version: Int,
    )

    private data class OtherPage(
        val items: List<OmniMediaItem>,
        val more: Boolean,
        val nextPage: Int,
    )

    private data class OtherPlayEntry(
        val url: String,
        val width: Int,
        val height: Int,
        val size: Long,
    )
}
