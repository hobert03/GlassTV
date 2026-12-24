package blbl.cat3399.omni

import android.content.Context
import blbl.cat3399.aerial.ui.AerialPrefs
import blbl.cat3399.omni.provider.GuoDuoProvider
import blbl.cat3399.omni.provider.MyDvProvider
import blbl.cat3399.omni.provider.OmniNativeProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

class OmniCoreClient(
    private val context: Context,
    private val httpClient: OkHttpClient = SHARED_HTTP_CLIENT,
) {
    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val BADGE_DIGITS_REGEX = Regex("(\\d+)")

        @Volatile
        private var sharedGuoDuoProvider: GuoDuoProvider? = null

        @Volatile
        private var sharedMyDvProvider: MyDvProvider? = null

        private fun getOrCreateGuoDuoProvider(context: Context, httpClient: OkHttpClient): GuoDuoProvider {
            sharedGuoDuoProvider?.let { return it }
            return synchronized(this) {
                sharedGuoDuoProvider ?: GuoDuoProvider(context.applicationContext, httpClient).also {
                    sharedGuoDuoProvider = it
                }
            }
        }

        private fun getOrCreateMyDvProvider(context: Context, httpClient: OkHttpClient): MyDvProvider {
            sharedMyDvProvider?.let { return it }
            return synchronized(this) {
                sharedMyDvProvider ?: MyDvProvider(context.applicationContext, httpClient).also {
                    sharedMyDvProvider = it
                }
            }
        }

        /**
         * Forwards system memory trim signals only to already-initialized native providers.
         * Never lazily instantiates a provider or touches Go Core.
         */
        fun trimMemory(level: Int) {
            sharedGuoDuoProvider?.trimMemory(level)
            sharedMyDvProvider?.trimMemory(level)
        }

        // Single shared OkHttpClient & connection pool across all screens and switches
        val SHARED_HTTP_CLIENT: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
                .retryOnConnectionFailure(true)
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(12, TimeUnit.SECONDS)
                .build()
        }

        private fun parseIsoTimeMs(raw: String): Long {
            if (raw.isBlank()) return 0L
            return runCatching {
                val cleaned = raw.trim().replace(Regex("\\.\\d+Z$"), "Z")
                val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                fmt.parse(cleaned)?.time ?: 0L
            }.getOrDefault(0L)
        }
    }

    private val guoDuoProvider: GuoDuoProvider by lazy {
        getOrCreateGuoDuoProvider(context.applicationContext, httpClient)
    }

    private val myDvProvider: MyDvProvider by lazy {
        getOrCreateMyDvProvider(context.applicationContext, httpClient)
    }

    private fun isHongguo(mode: String): Boolean =
        mode.equals(GuoDuoProvider.MODE, ignoreCase = true)

    private fun isDouyin(mode: String): Boolean =
        mode.equals(MyDvProvider.MODE, ignoreCase = true)

    private fun providerFor(mode: String): OmniNativeProvider? = when {
        isHongguo(mode) -> guoDuoProvider
        isDouyin(mode) -> myDvProvider
        else -> null
    }

    suspend fun health(): Boolean = withContext(Dispatchers.IO) {
        val json = runCatching { getJson("/api/v1/health") }.getOrNull() ?: return@withContext false
        json.optBoolean("ok", false)
    }

    /**
     * Best-effort hot locale update to Go Core (`POST /api/locale`).
     * Strictly no-ops when `OMNI_CORE` is not loaded (preserving `BILI_ONLY` isolation)
     * and silently ignores errors when running against an older `.so` binary.
     */
    suspend fun setLocaleSilently(localeTag: String): Boolean = withContext(Dispatchers.IO) {
        if (!OmniCoreManager.isLoaded()) return@withContext false
        runCatching {
            val cfg = OmniCoreManager.ensureStarted(context) ?: return@runCatching false
            if (cfg.error.isNotBlank() || cfg.apiBaseUrl.isBlank()) return@runCatching false
            val body = JSONObject().apply { put("locale", localeTag) }
            val req = Request.Builder()
                .url("${cfg.apiBaseUrl}/api/locale")
                .header("Authorization", "Bearer ${cfg.token}")
                .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
                .build()
            httpClient.newCall(req).execute().use { resp -> resp.isSuccessful }
        }.getOrDefault(false)
    }

    suspend fun getChannels(mode: String): List<OmniChannel> = withContext(Dispatchers.IO) {
        val langTag = AerialPrefs.getAppLanguage(context)
        val raw = providerFor(mode)?.getChannels() ?: run {
            val json = getJson("/api/v1/modes/${encode(mode)}/channels")
            val arr = json.optJSONArray("channels") ?: return@withContext emptyList()
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        OmniChannel(
                            id = obj.optString("id", ""),
                            name = obj.optString("title", obj.optString("name", "")),
                        ),
                    )
                }
            }
        }
        OmniChannelLocalizer.localizeAll(raw, langTag)
    }

    suspend fun getFeed(
        mode: String,
        channelId: String = "",
        cursor: String = "",
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
        providerFor(mode)?.let {
            return@withContext it.getFeed(channelId = channelId, cursor = cursor)
        }
        val path = buildString {
            append("/api/v1/modes/").append(encode(mode)).append("/feed")
            val params = buildList {
                if (channelId.isNotBlank()) add("channel=${encode(channelId)}")
                if (cursor.isNotBlank()) add("cursor=${encode(cursor)}")
            }
            if (params.isNotEmpty()) append('?').append(params.joinToString("&"))
        }
        val json = getJson(path)
        val items = mutableListOf<OmniMediaItem>()
        json.optJSONArray("items")?.let { arr -> items.addAll(parseMediaItems(arr, mode)) }
        if (items.isEmpty()) {
            json.optJSONArray("shelves")?.let { shelves ->
                for (i in 0 until shelves.length()) {
                    val shelfItems = shelves.optJSONObject(i)?.optJSONArray("items") ?: continue
                    items.addAll(parseMediaItems(shelfItems, mode))
                }
            }
        }
        items to json.optString("nextCursor", "")
    }

    suspend fun search(
        mode: String,
        query: String,
        cursor: String = "",
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
        providerFor(mode)?.let {
            return@withContext it.search(query = query, cursor = cursor)
        }
        val path = buildString {
            append("/api/v1/search?q=").append(encode(query))
            if (mode.isNotBlank()) append("&mode=").append(encode(mode))
            if (cursor.isNotBlank()) append("&cursor=").append(encode(cursor))
        }
        val json = getJson(path)
        val sections = json.optJSONArray("sections") ?: return@withContext emptyList<OmniMediaItem>() to ""
        val items = mutableListOf<OmniMediaItem>()
        var nextCursor = ""
        for (i in 0 until sections.length()) {
            val sec = sections.optJSONObject(i) ?: continue
            val secMode = sec.optString("source", mode)
            sec.optJSONArray("items")?.let { arr -> items.addAll(parseMediaItems(arr, secMode)) }
            if (nextCursor.isBlank()) {
                nextCursor = sec.optString("nextCursor", "")
            }
        }
        items to nextCursor
    }

    suspend fun play(
        mode: String,
        mediaId: String,
        episodeId: String = "",
        quality: String = "",
        audioTrack: String = "",
        playlistId: String = "",
    ): OmniPlaySession = withContext(Dispatchers.IO) {
        providerFor(mode)?.let {
            return@withContext it.play(
                mediaId = mediaId,
                episodeId = episodeId,
                quality = quality,
                audioTrack = audioTrack,
                playlistId = playlistId,
            )
        }
        val body = JSONObject().apply {
            put("source", mode)
            put("id", mediaId)
            if (episodeId.isNotBlank()) put("episodeId", episodeId)
            if (quality.isNotBlank()) put("quality", quality)
            if (audioTrack.isNotBlank()) put("audioTrack", audioTrack)
            if (playlistId.isNotBlank()) put("playlistId", playlistId)
        }
        val json = postJson("/api/v1/play", body)
        val headersObj = json.optJSONObject("headers")
        val headers = buildMap {
            if (headersObj != null) {
                val keys = headersObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, headersObj.optString(k, ""))
                }
            }
        }
        val episodes = buildList {
            json.optJSONArray("episodes")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val ep = arr.optJSONObject(i) ?: continue
                    add(
                        OmniMediaItem(
                            source = mode,
                            id = ep.optString("id", ""),
                            title = ep.optString("title", ""),
                            durationSec = ep.optInt("durationSec", 0),
                        ),
                    )
                }
            }
        }
        val qualities = buildList {
            json.optJSONArray("qualities")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val q = arr.optJSONObject(i) ?: continue
                    val id = q.optString("id", "")
                    val label = q.optString("label", id)
                    if (id.isNotBlank()) {
                        add(OmniQuality(id = id, label = label, active = q.optBoolean("active", false)))
                    }
                }
            }
        }
        val audioTracks = buildList {
            json.optJSONArray("audioTracks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val t = arr.optJSONObject(i) ?: continue
                    val id = t.optString("id", "")
                    val label = t.optString("label", id)
                    if (id.isNotBlank()) {
                        add(
                            OmniAudioTrack(
                                id = id,
                                label = label,
                                isDefault = t.optBoolean("isDefault", false),
                                isOriginal = t.optBoolean("isOriginal", false),
                                isAutoDubbed = t.optBoolean("isAutoDubbed", false),
                                active = t.optBoolean("active", false),
                            ),
                        )
                    }
                }
            }
        }
        val subtitleTracks = buildList {
            json.optJSONArray("subtitleTracks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val s = arr.optJSONObject(i) ?: continue
                    val id = s.optString("id", "")
                    val langCode = s.optString("languageCode", "")
                    if (id.isNotBlank() || langCode.isNotBlank()) {
                        add(
                            OmniSubtitleTrack(
                                id = id.ifBlank { langCode },
                                label = s.optString("label", langCode),
                                languageCode = langCode,
                                baseUrl = s.optString("baseUrl", ""),
                                json3Url = s.optString("json3Url", ""),
                                vttUrl = s.optString("vttUrl", ""),
                                translatedJson3Url = s.optString("translatedJson3Url", ""),
                                translatedVttUrl = s.optString("translatedVttUrl", ""),
                                targetLang = s.optString("targetLang", ""),
                                isAutoGenerated = s.optBoolean("isAutoGenerated", false),
                                isTranslatable = s.optBoolean("isTranslatable", false),
                            ),
                        )
                    }
                }
            }
        }
        val related = json.optJSONArray("related")?.let { parseMediaItems(it, mode) } ?: emptyList()
        val playlist = json.optJSONObject("playlist")?.let { pl ->
            val plItems = pl.optJSONArray("items")?.let { parseMediaItems(it, mode) } ?: emptyList()
            OmniPlaylistInfo(
                id = pl.optString("id", ""),
                title = pl.optString("title", ""),
                items = plItems,
            )
        }
        val nextCard = json.optJSONObject("nextCard")?.let { parseMediaItem(it, mode) }
        OmniPlaySession(
            sessionId = json.optString("sessionId", ""),
            streamUrl = json.optString("streamUrl", ""),
            streamType = json.optString("streamType", ""),
            audioUrl = json.optString("audioUrl", ""),
            author = json.optString("author", ""),
            authorId = json.optString("authorId", ""),
            authorAvatar = json.optString("authorAvatar", ""),
            subtitle = json.optString("subtitle", ""),
            headers = headers,
            episodes = episodes,
            qualities = qualities,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            related = related,
            playlist = playlist,
            isVertical = json.optBoolean("isVertical", false),
            nextCard = nextCard,
        )
    }

    suspend fun closePlay(sessionId: String) = withContext(Dispatchers.IO) {
        if (sessionId.isBlank()) return@withContext
        if (sessionId.startsWith("hg:")) {
            guoDuoProvider.closePlay(sessionId)
            return@withContext
        }
        if (sessionId.startsWith("dy:")) {
            myDvProvider.closePlay(sessionId)
            return@withContext
        }
        val cfg = requireConfig()
        val req = Request.Builder()
            .url("${cfg.apiBaseUrl}/api/v1/play/${encode(sessionId)}")
            .header("Authorization", "Bearer ${cfg.token}")
            .delete()
            .build()
        httpClient.newCall(req).execute().close()
    }

    suspend fun getComments(
        mode: String,
        mediaId: String,
        cursor: String = "",
    ): Pair<List<OmniComment>, String> = withContext(Dispatchers.IO) {
        providerFor(mode)?.let {
            return@withContext it.getComments(mediaId = mediaId, cursor = cursor)
        }
        val path = buildString {
            append("/api/v1/modes/").append(encode(mode))
            append("/comments?id=").append(encode(mediaId))
            if (cursor.isNotBlank()) append("&cursor=").append(encode(cursor))
        }
        val json = getJson(path)
        val arr = json.optJSONArray("items") ?: return@withContext emptyList<OmniComment>() to ""
        val comments = buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    OmniComment(
                        id = obj.optString("id", ""),
                        author = obj.optString("author", ""),
                        content = obj.optString("text", obj.optString("content", "")),
                        likeCount = obj.optLong("likeCount", 0L),
                        timeText = obj.optString("timeText", ""),
                    ),
                )
            }
        }
        comments to json.optString("nextCursor", "")
    }

    suspend fun getAuthStatus(): Map<String, OmniAuthStatus> = withContext(Dispatchers.IO) {
        val out = linkedMapOf<String, OmniAuthStatus>()
        if (OmniCoreManager.isLoaded()) {
            runCatching {
                val json = getJson("/api/v1/auth/status")
                val modesObj = json.optJSONObject("modes")
                if (modesObj != null) {
                    val keys = modesObj.keys()
                    while (keys.hasNext()) {
                        val mode = keys.next()
                        val st = modesObj.optJSONObject(mode) ?: continue
                        out[mode] = OmniAuthStatus(
                            mode = mode,
                            signedIn = st.optBoolean("signedIn", false),
                            account = st.optString("account", ""),
                            canQr = st.optBoolean("canQr", false),
                            canImport = st.optBoolean("canImport", false),
                            accountName = st.optString("accountName", ""),
                            handle = st.optString("handle", ""),
                            avatarUrl = st.optString("avatarUrl", ""),
                            membershipTier = st.optString("membershipTier", "FREE").ifBlank { "FREE" },
                        )
                    }
                }
            }
        }
        runCatching { guoDuoProvider.getAuthStatus() }.getOrNull()?.let { hgStatus ->
            out[GuoDuoProvider.MODE] = hgStatus
        }
        runCatching { myDvProvider.getAuthStatus() }.getOrNull()?.let { dyStatus ->
            out[MyDvProvider.MODE] = dyStatus
        }
        out
    }

    suspend fun warmup(targets: List<String> = listOf("douyin", "hongguo")): Boolean = withContext(Dispatchers.IO) {
        val hasHongguo = targets.any { isHongguo(it) }
        val hasDouyin = targets.any { isDouyin(it) }
        val otherTargets = targets.filterNot { isHongguo(it) || isDouyin(it) }

        val hgOk = if (hasHongguo) {
            runCatching { guoDuoProvider.warmup() }.getOrDefault(false)
        } else {
            false
        }
        val dyOk = if (hasDouyin) {
            runCatching { myDvProvider.warmup() }.getOrDefault(false)
        } else {
            false
        }

        val otherOk = if (otherTargets.isNotEmpty() && OmniCoreManager.isLoaded()) {
            runCatching {
                val arr = JSONArray()
                otherTargets.forEach { arr.put(it) }
                val body = JSONObject().put("targets", arr)
                val json = postJson("/api/warmup", body)
                json.optBoolean("ok", true)
            }.getOrDefault(false)
        } else {
            false
        }

        val nativeRequested = hasHongguo || hasDouyin
        when {
            nativeRequested && otherTargets.isEmpty() -> (if (hasHongguo) hgOk else true) && (if (hasDouyin) dyOk else true)
            !nativeRequested -> otherOk
            else -> hgOk || dyOk || otherOk
        }
    }

    suspend fun preResolve(
        source: String,
        id: String,
        episodeId: String = "",
        quality: String = "",
    ): OmniPreResolveResult? = withContext(Dispatchers.IO) {
        return@withContext providerFor(source)?.preResolve(id = id, episodeId = episodeId, quality = quality)
    }

    suspend fun getYouTubeLibrary(
        section: String,
        cursor: String = "",
    ): OmniLibraryPage = withContext(Dispatchers.IO) {
        val path = buildString {
            append("/api/youtube/library?section=").append(encode(section))
            if (cursor.isNotBlank()) append("&cursor=").append(encode(cursor))
        }
        val json = getJson(path)
        val items = mutableListOf<OmniMediaItem>()
        json.optJSONArray("items")?.let { arr -> items.addAll(parseMediaItems(arr, "youtube")) }
        if (items.isEmpty()) {
            json.optJSONArray("shelves")?.let { shelves ->
                for (i in 0 until shelves.length()) {
                    val shelfItems = shelves.optJSONObject(i)?.optJSONArray("items") ?: continue
                    items.addAll(parseMediaItems(shelfItems, "youtube"))
                }
            }
        }
        OmniLibraryPage(
            section = section,
            title = json.optString("title", ""),
            items = items,
            nextCursor = json.optString("nextCursor", ""),
            hasMore = json.optBoolean("hasMore", false) || json.optString("nextCursor", "").isNotBlank(),
        )
    }

    suspend fun reportYouTubeWatchtime(
        videoId: String,
        positionSec: Double,
        durationSec: Double,
        playing: Boolean,
        finished: Boolean = false,
    ): Boolean = withContext(Dispatchers.IO) {
        if (videoId.isBlank()) return@withContext false
        runCatching {
            val body = JSONObject().apply {
                put("videoId", videoId)
                put("positionSec", positionSec.coerceAtLeast(0.0))
                put("durationSec", durationSec.coerceAtLeast(0.0))
                put("playing", playing)
                put("finished", finished)
            }
            val json = postJson("/api/youtube/watchtime", body)
            json.optBoolean("ok", true)
        }.getOrDefault(false)
    }

    suspend fun startQrLogin(mode: String): OmniQrSession = withContext(Dispatchers.IO) {
        if (isHongguo(mode)) return@withContext guoDuoProvider.startQrLogin()
        val json = postJson("/api/v1/auth/${encode(mode)}/qr/start", JSONObject())
        OmniQrSession(
            sessionId = json.optString("sessionId", ""),
            qrUrl = json.optString("qrUrl", ""),
            userCode = json.optString("userCode", ""),
            verificationUrl = json.optString("verificationUrl", ""),
            expiresInSec = json.optInt("expiresInSec", 180).coerceAtLeast(30),
            pollIntervalSec = json.optInt("pollIntervalSec", 2).coerceIn(1, 10),
            hint = json.optString("hint", ""),
        )
    }

    suspend fun pollQrLogin(mode: String, sessionId: String): OmniQrPollResult = withContext(Dispatchers.IO) {
        if (isHongguo(mode)) return@withContext guoDuoProvider.pollQrLogin(sessionId = sessionId)
        val json = getJson("/api/v1/auth/${encode(mode)}/qr/poll?sessionId=${encode(sessionId)}")
        OmniQrPollResult(
            status = json.optString("status", "waiting"),
            account = json.optString("account", ""),
            message = json.optString("message", ""),
            qrUrl = json.optString("qrUrl", ""),
            slowDown = json.optBoolean("slowDown", false),
        )
    }

    suspend fun importAuthCookies(mode: String, rawJson: String): OmniAuthStatus = withContext(Dispatchers.IO) {
        if (isDouyin(mode)) {
            return@withContext myDvProvider.importAuthCookies(rawJson)
        }
        val cfg = requireConfig()
        val req = Request.Builder()
            .url("${cfg.apiBaseUrl}/api/v1/auth/${encode(mode)}/import")
            .header("Authorization", "Bearer ${cfg.token}")
            .post(rawJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        val json = executeJson(req)
        OmniAuthStatus(
            mode = mode,
            signedIn = json.optBoolean("signedIn", false),
            account = json.optString("account", ""),
            canQr = json.optBoolean("canQr", false),
            canImport = json.optBoolean("canImport", false),
        )
    }

    suspend fun logout(mode: String) = withContext(Dispatchers.IO) {
        providerFor(mode)?.let {
            val ok = it.logout()
            return@withContext JSONObject().put("ok", ok)
        }
        postJson("/api/v1/auth/${encode(mode)}/logout", JSONObject())
    }

    private fun requireConfig(): OmniCoreConfig {
        val cfg = OmniCoreManager.ensureStarted(context)
            ?: throw IOException("Omni core is disabled or not locked to OMNI_CORE")
        if (cfg.error.isNotBlank() || cfg.apiBaseUrl.isBlank()) {
            throw IOException(cfg.error.ifBlank { "Omni core failed to start" })
        }
        return cfg
    }

    private fun getJson(path: String): JSONObject {
        val cfg = requireConfig()
        val req = Request.Builder()
            .url("${cfg.apiBaseUrl}$path")
            .header("Authorization", "Bearer ${cfg.token}")
            .get()
            .build()
        return executeJson(req)
    }

    private fun postJson(path: String, body: JSONObject): JSONObject {
        val cfg = requireConfig()
        val req = Request.Builder()
            .url("${cfg.apiBaseUrl}$path")
            .header("Authorization", "Bearer ${cfg.token}")
            .post(body.toString().toRequestBody(JSON_MEDIA_TYPE))
            .build()
        return executeJson(req)
    }

    private fun executeJson(req: Request): JSONObject {
        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("OmniCore HTTP ${resp.code}: $raw")
            }
            return if (raw.isBlank()) JSONObject() else JSONObject(raw)
        }
    }

    private fun parseMediaItems(arr: JSONArray, fallbackSource: String): List<OmniMediaItem> =
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(parseMediaItem(obj, fallbackSource))
            }
        }

    suspend fun getAuthorFeed(
        mode: String,
        authorId: String,
        cursor: String = "",
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
        if (authorId.isBlank()) throw IOException("缺少頻道 ID")
        providerFor(mode)?.let {
            return@withContext it.getAuthorFeed(authorId = authorId, cursor = cursor)
        }
        getFeed(mode = mode, channelId = "author:$authorId", cursor = cursor)
    }

    suspend fun getHubHistory(limit: Int = 60): List<OmniMediaItem> = withContext(Dispatchers.IO) {
        if (limit <= 0) return@withContext emptyList()
        val merged = mutableListOf<OmniMediaItem>()
        runCatching {
            merged.addAll(OmniHistoryStore.listWatch(context, MyDvProvider.MODE))
        }
        runCatching {
            merged.addAll(guoDuoProvider.getHongguoTrack("history"))
        }
        if (AerialPrefs.isYouTubeEnabled(context) && OmniCoreManager.isLoaded()) {
            runCatching {
                val json = getJson("/api/v1/hub/history?limit=$limit")
                json.optJSONArray("items")?.let { arr ->
                    merged.addAll(parseMediaItems(arr, "youtube"))
                }
            }
        }
        merged
            .sortedByDescending { it.watchedAtMs }
            .distinctBy { it.stableKey() }
            .take(limit)
    }

    suspend fun deleteHubHistory(mode: String = "") = withContext(Dispatchers.IO) {
        val normalized = mode.trim().lowercase(Locale.US)
        suspend fun clearHongguo() {
            OmniHistoryStore.clearWatch(context, GuoDuoProvider.MODE)
            runCatching {
                val items = guoDuoProvider.getHongguoTrack("history")
                items.forEach { item ->
                    val seriesId = item.authorId.ifBlank { item.id }
                    if (seriesId.isNotBlank()) {
                        runCatching { guoDuoProvider.deleteHistory(seriesId) }
                    }
                }
            }
        }
        fun clearYouTube() {
            if (!AerialPrefs.isYouTubeEnabled(context) || !OmniCoreManager.isLoaded()) return
            runCatching {
                val cfg = requireConfig()
                val req = Request.Builder()
                    .url("${cfg.apiBaseUrl}/api/v1/hub/history?source=youtube")
                    .header("Authorization", "Bearer ${cfg.token}")
                    .delete()
                    .build()
                httpClient.newCall(req).execute().close()
            }
        }
        when (normalized) {
            MyDvProvider.MODE -> OmniHistoryStore.clearWatch(context, MyDvProvider.MODE)
            GuoDuoProvider.MODE -> clearHongguo()
            "youtube" -> clearYouTube()
            "" -> {
                val enabled = AerialPrefs.getEnabledPlatforms(context)
                if (AerialPrefs.PLATFORM_DOUYIN in enabled) {
                    OmniHistoryStore.clearWatch(context, MyDvProvider.MODE)
                }
                if (AerialPrefs.PLATFORM_HONGGUO in enabled) {
                    clearHongguo()
                }
                if (AerialPrefs.PLATFORM_YOUTUBE in enabled) {
                    clearYouTube()
                }
            }
            else -> {
                if (AerialPrefs.isYouTubeEnabled(context) && OmniCoreManager.isLoaded()) {
                    runCatching {
                        val cfg = requireConfig()
                        val req = Request.Builder()
                            .url("${cfg.apiBaseUrl}/api/v1/hub/history?source=${encode(normalized)}")
                            .header("Authorization", "Bearer ${cfg.token}")
                            .delete()
                            .build()
                        httpClient.newCall(req).execute().close()
                    }
                }
            }
        }
    }

    suspend fun reportPlayProgress(
        sessionId: String,
        item: OmniMediaItem,
        positionSec: Int,
        durationSec: Int,
        finished: Boolean = false,
        flush: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        if (isHongguo(item.source) || sessionId.startsWith("hg:")) {
            val seriesId = item.authorId.ifBlank { item.id }
            if (seriesId.isBlank()) return@withContext
            val episodeId = if (item.authorId.isNotBlank()) item.id else ""
            val epIndex = BADGE_DIGITS_REGEX.find(item.badge)
                ?.groupValues?.getOrNull(1)?.toIntOrNull()?.minus(1)?.coerceAtLeast(0) ?: 0
            guoDuoProvider.reportProgress(
                mediaId = seriesId,
                episodeId = episodeId,
                episodeIndex = epIndex,
                positionMs = positionSec.coerceAtLeast(0) * 1000L,
                title = item.title,
                cover = item.cover,
            )
            return@withContext
        }
        if (isDouyin(item.source) || sessionId.startsWith("dy:")) {
            myDvProvider.recordWatchProgress(item = item, positionSec = positionSec, durationSec = durationSec)
            return@withContext
        }
        if (item.source.isBlank() || item.id.isBlank()) return@withContext
        val cardObj = JSONObject().apply {
            put("source", item.source)
            put("id", item.id)
            put("title", item.title)
            put("author", item.author)
            put("authorId", item.authorId)
            put("cover", item.cover)
            put("durationSec", durationSec.coerceAtLeast(0))
            put("progressSec", positionSec.coerceAtLeast(0))
            put("isVertical", item.isVertical)
            put("aspect", item.aspect)
        }
        val body = JSONObject().apply {
            put("sessionId", sessionId)
            put("source", item.source)
            put("id", item.id)
            put("positionSec", positionSec.coerceAtLeast(0))
            put("durationSec", durationSec.coerceAtLeast(0))
            put("finished", finished)
            put("flush", flush)
            put("card", cardObj)
        }
        postJson("/api/v1/play/progress", body)
    }

    suspend fun getHongguoTrack(tab: String = "favorites"): List<OmniMediaItem> = withContext(Dispatchers.IO) {
        guoDuoProvider.getHongguoTrack(tab = tab)
    }

    private fun parseMediaItem(obj: JSONObject, fallbackSource: String): OmniMediaItem =
        OmniMediaItem(
            source = obj.optString("source", fallbackSource).ifBlank { fallbackSource },
            id = obj.optString("id", ""),
            title = obj.optString("title", ""),
            author = obj.optString("author", ""),
            authorId = obj.optString("authorId", ""),
            subtitle = obj.optString("subtitle", ""),
            badge = obj.optString("badge", ""),
            cover = obj.optString("cover", ""),
            durationSec = obj.optInt("durationSec", 0),
            progressSec = obj.optInt("progressSec", 0),
            isVertical = obj.optBoolean("isVertical", false),
            aspect = obj.optString("aspect", "16:9"),
            watchedAtMs = parseIsoTimeMs(obj.optString("watchedAt", "")),
        )

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
