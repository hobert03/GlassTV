package blbl.cat3399.aerial.player

import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.omni.OmniCoreClient
import blbl.cat3399.omni.OmniMediaItem

/**
 * Coordinates watch-progress reporting across Bilibili, YouTube, and native Omni platforms.
 */
class AerialPlayerProgressCoordinator(
    private val omniClient: OmniCoreClient,
) {
    suspend fun reportYouTubeWatchtime(
        videoId: String,
        positionMs: Long,
        durationMs: Long,
        playing: Boolean,
        finished: Boolean = false,
    ): Boolean {
        if (videoId.isBlank()) return false
        val posSec = (positionMs / 1000.0).coerceAtLeast(0.0)
        val durSec = (durationMs / 1000.0).coerceAtLeast(0.0)
        return runCatching {
            omniClient.reportYouTubeWatchtime(
                videoId = videoId,
                positionSec = posSec,
                durationSec = durSec,
                playing = playing,
                finished = finished,
            )
        }.getOrDefault(false)
    }

    suspend fun reportOmniProgress(
        sessionId: String,
        item: OmniMediaItem,
        positionSec: Int,
        durationSec: Int,
        finished: Boolean = false,
        flush: Boolean = false,
    ) {
        runCatching {
            omniClient.reportPlayProgress(
                sessionId = sessionId,
                item = item,
                positionSec = positionSec,
                durationSec = durationSec,
                finished = finished,
                flush = flush,
            )
        }
    }

    suspend fun reportBiliProgress(
        aid: Long,
        bvid: String?,
        cid: Long,
        positionSec: Long,
    ) {
        if (aid <= 0L || cid <= 0L || positionSec <= 0L) return
        runCatching { BiliApi.historyReport(aid, cid, positionSec) }
        runCatching {
            BiliApi.webHeartbeat(
                aid = aid,
                bvid = bvid?.takeIf { it.isNotBlank() },
                cid = cid,
                playedTimeSec = positionSec,
                type = 3,
            )
        }
    }
}
