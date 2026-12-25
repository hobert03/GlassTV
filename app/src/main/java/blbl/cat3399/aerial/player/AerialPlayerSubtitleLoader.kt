package blbl.cat3399.aerial.player

import blbl.cat3399.aerial.subtitle.SubtitleCue
import blbl.cat3399.aerial.subtitle.SubtitleEngine
import blbl.cat3399.aerial.subtitle.SubtitleTrackOption
import blbl.cat3399.omni.OmniCoreClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request

/**
 * Fetches and parses subtitle cue lists (Bilibili JSON, YouTube json3, WebVTT) off the main thread.
 */
object AerialPlayerSubtitleLoader {
    suspend fun fetchCues(track: SubtitleTrackOption): List<SubtitleCue> = withContext(Dispatchers.IO) {
        if (track.url.isBlank()) return@withContext emptyList()
        runCatching {
            val req = Request.Builder().url(track.url).get().build()
            val body = OmniCoreClient.SHARED_HTTP_CLIENT.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use ""
                resp.body?.string().orEmpty()
            }
            when (track.format) {
                "bili_json" -> SubtitleEngine.parseBiliJson(body)
                "json3" -> SubtitleEngine.parseYouTubeJson3(body)
                else -> SubtitleEngine.parseWebVtt(body)
            }
        }.getOrDefault(emptyList())
    }
}
