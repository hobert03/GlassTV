package blbl.cat3399.omni.provider

import android.content.Context
import blbl.cat3399.aerial.ui.AerialPrefs
import blbl.cat3399.omni.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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

/**
 * Go Core adapter implementing [OmniPlatformProvider] for YouTube (and any Go-backed modes).
 * Strictly preserves on-demand isolation: never starts Go Core from [trimMemory] or passive checks.
 */
class YouTubeGoCoreProvider(
    private val appContext: Context,
    private val httpClient: OkHttpClient,
    override val mode: String = MODE,
) : OmniPlatformProvider {

    companion object {
        const val MODE = "youtube"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal fun normalizeImageUrl(raw: String): String {
            val trimmed = raw.trim()
            return if (trimmed.startsWith("//")) "https:$trimmed" else trimmed
        }

        internal fun parseIsoTimeMs(raw: String): Long {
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

    suspend fun health(): Boolean = withContext(Dispatchers.IO) {
        val json = runCatching { getJson("/api/v1/health") }.getOrNull() ?: return@withContext false
        json.optBoolean("ok", false)
    }

    /**
     * Best-effort hot locale update to Go Core (`POST /api/locale`).
     * Strictly no-ops when Go Core is not loaded.
     */
    suspend fun setLocaleSilently(localeTag: String): Boolean = withContext(Dispatchers.IO) {
        if (!OmniCoreManager.isLoaded()) return@withContext false
        runCatching {
            val cfg = OmniCoreManager.ensureStarted(appContext) ?: return@runCatching false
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

    override suspend fun warmup(): Boolean = warmupTargets(listOf(mode))

    suspend fun warmupTargets(targets: List<String>): Boolean = withContext(Dispatchers.IO) {
        if (targets.isEmpty() || !OmniCoreManager.isLoaded()) return@withContext false
        runCatching {
            val arr = JSONArray()
            targets.forEach { arr.put(it) }
            val body = JSONObject().put("targets", arr)
            val json = postJson("/api/warmup", body)
            json.optBoolean("ok", true)
        }.getOrDefault(false)
    }

    override suspend fun getChannels(): List<OmniChannel> = withContext(Dispatchers.IO) {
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

    override suspend fun getFeed(
        channelId: String,
        cursor: String,
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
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

    override suspend fun search(
        query: String,
        cursor: String,
    ): Pair<List<OmniMediaItem>, String> = withContext(Dispatchers.IO) {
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

    override suspend fun play(
        mediaId: String,
        episodeId: String,
        quality: String,
        audioTrack: String,
        playlistId: String,
    ): OmniPlaySession = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("source", mode)
            put("id", mediaId)
            if (episodeId.isNotBlank()) put("episodeId", episodeId)
            if (quality.isNotBlank()) put("quality", quality)
            if (audioTrack.isNotBlank()) put("audioTrack", audioTrack)
            if (playlistId.isNotBlank()) put("playlistId", playlistId)
        }
        val json = postJson("/api/v1/play", body)
        parsePlaySession(json, mode)
    }

    override suspend fun closePlay(sessionId: String) = withContext(Dispatchers.IO) {
        if (sessionId.isBlank()) return@withContext
        val cfg = requireConfig()
        val req = Request.Builder()
            .url("${cfg.apiBaseUrl}/api/v1/play/${encode(sessionId)}")
            .header("Authorization", "Bearer ${cfg.token}")
            .delete()
            .build()
        httpClient.newCall(req).execute().close()
    }

    override suspend fun getComments(
        mediaId: String,
        cursor: String,
    ): Pair<List<OmniComment>, String> = withContext(Dispatchers.IO) {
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

    override suspend fun getAuthStatus(): OmniAuthStatus =
        getAuthStatusMap()[mode] ?: OmniAuthStatus(mode = mode, signedIn = false, canQr = true, canImport = true)

    suspend fun getAuthStatusMap(): Map<String, OmniAuthStatus> = withContext(Dispatchers.IO) {
        if (!OmniCoreManager.isLoaded()) return@withContext emptyMap()
        val out = linkedMapOf<String, OmniAuthStatus>()
        runCatching {
            val json = getJson("/api/v1/auth/status")
            val modesObj = json.optJSONObject("modes")
            if (modesObj != null) {
                val keys = modesObj.keys()
                while (keys.hasNext()) {
                    val m = keys.next()
                    val st = modesObj.optJSONObject(m) ?: continue
                    out[m] = OmniAuthStatus(
                        mode = m,
                        signedIn = st.optBoolean("signedIn", false),
                        account = st.optString("account", ""),
                        canQr = st.optBoolean("canQr", false),
                        canImport = st.optBoolean("canImport", false),
                        accountName = st.optString("accountName", ""),
                        handle = st.optString("handle", ""),
                        avatarUrl = normalizeImageUrl(st.optString("avatarUrl", "")),
                        membershipTier = st.optString("membershipTier", "FREE").ifBlank { "FREE" },
                    )
                }
            }
        }
        out
    }

    override suspend fun startQrLogin(): OmniQrSession = withContext(Dispatchers.IO) {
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

    override suspend fun pollQrLogin(sessionId: String): OmniQrPollResult = withContext(Dispatchers.IO) {
        val json = getJson("/api/v1/auth/${encode(mode)}/qr/poll?sessionId=${encode(sessionId)}")
        OmniQrPollResult(
            status = json.optString("status", "waiting"),
            account = json.optString("account", ""),
            message = json.optString("message", ""),
            qrUrl = json.optString("qrUrl", ""),
            slowDown = json.optBoolean("slowDown", false),
        )
    }

    override suspend fun importAuthCookies(rawJson: String): OmniAuthStatus = withContext(Dispatchers.IO) {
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

    override suspend fun logout(): Boolean = withContext(Dispatchers.IO) {
        val json = postJson("/api/v1/auth/${encode(mode)}/logout", JSONObject())
        json.optBoolean("ok", true)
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
        json.optJSONArray("items")?.let { arr -> items.addAll(parseMediaItems(arr, MODE)) }
        if (items.isEmpty()) {
            json.optJSONArray("shelves")?.let { shelves ->
                for (i in 0 until shelves.length()) {
                    val shelfItems = shelves.optJSONObject(i)?.optJSONArray("items") ?: continue
                    items.addAll(parseMediaItems(shelfItems, MODE))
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

    override suspend fun reportPlayProgress(
        sessionId: String,
        item: OmniMediaItem,
        positionSec: Int,
        durationSec: Int,
        finished: Boolean,
        flush: Boolean,
    ) = withContext(Dispatchers.IO) {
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
        Unit
    }

    override suspend fun getHistory(limit: Int): List<OmniMediaItem> = withContext(Dispatchers.IO) {
        if (limit <= 0 || !AerialPrefs.isYouTubeEnabled(appContext) || !OmniCoreManager.isLoaded()) {
            return@withContext emptyList()
        }
        runCatching {
            val json = getJson("/api/v1/hub/history?limit=$limit")
            json.optJSONArray("items")?.let { parseMediaItems(it, mode) } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    override suspend fun clearHistory() = withContext(Dispatchers.IO) {
        if (!AerialPrefs.isYouTubeEnabled(appContext) || !OmniCoreManager.isLoaded()) return@withContext
        runCatching {
            val cfg = requireConfig()
            val req = Request.Builder()
                .url("${cfg.apiBaseUrl}/api/v1/hub/history?source=${encode(mode)}")
                .header("Authorization", "Bearer ${cfg.token}")
                .delete()
                .build()
            httpClient.newCall(req).execute().close()
        }
        Unit
    }

    override fun trimMemory(level: Int) {
        if (OmniCoreManager.isLoaded()) {
            OmniCoreManager.trimMemory(level)
        }
    }

    private fun parsePlaySession(json: JSONObject, sourceMode: String): OmniPlaySession {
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
                            source = sourceMode,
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
        val related = json.optJSONArray("related")?.let { parseMediaItems(it, sourceMode) } ?: emptyList()
        val playlist = json.optJSONObject("playlist")?.let { pl ->
            val plItems = pl.optJSONArray("items")?.let { parseMediaItems(it, sourceMode) } ?: emptyList()
            OmniPlaylistInfo(
                id = pl.optString("id", ""),
                title = pl.optString("title", ""),
                items = plItems,
            )
        }
        val nextCard = json.optJSONObject("nextCard")?.let { parseMediaItem(it, sourceMode) }
        return OmniPlaySession(
            sessionId = json.optString("sessionId", ""),
            streamUrl = json.optString("streamUrl", ""),
            streamType = json.optString("streamType", ""),
            audioUrl = json.optString("audioUrl", ""),
            author = json.optString("author", ""),
            authorId = json.optString("authorId", ""),
            authorAvatar = normalizeImageUrl(json.optString("authorAvatar", "")),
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

    private fun parseMediaItems(arr: JSONArray, fallbackSource: String): List<OmniMediaItem> =
        buildList(arr.length()) {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                add(parseMediaItem(obj, fallbackSource))
            }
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
            cover = normalizeImageUrl(obj.optString("cover", "")),
            durationSec = obj.optInt("durationSec", 0),
            progressSec = obj.optInt("progressSec", 0),
            isVertical = obj.optBoolean("isVertical", false),
            aspect = obj.optString("aspect", "16:9"),
            watchedAtMs = parseIsoTimeMs(obj.optString("watchedAt", "")),
        )

    private fun requireConfig(): OmniCoreConfig {
        val cfg = OmniCoreManager.ensureStarted(appContext)
            ?: throw IOException("Omni core is disabled (YouTube platform not enabled)")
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

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
}
