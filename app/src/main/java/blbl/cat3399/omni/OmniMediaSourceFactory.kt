package blbl.cat3399.omni

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource

/**
 * Shared Media3 MediaSource builder for Omni playback sessions (YouTube / Douyin / Hongguo).
 *
 * Explicitly applies `setUserAgent(ua)` whenever `headers` contains a `User-Agent` key
 * (case-insensitive) so `DefaultHttpDataSource` never overwrites it with its default UA
 * and avoids upstream 403 responses.
 */
object OmniMediaSourceFactory {

    @OptIn(UnstableApi::class)
    fun create(session: OmniPlaySession): MediaSource {
        var userAgent: String? = null
        val filteredHeaders = if (session.headers.isNotEmpty()) {
            LinkedHashMap<String, String>(session.headers.size).apply {
                for ((key, value) in session.headers) {
                    if (key.equals("User-Agent", ignoreCase = true)) {
                        if (value.isNotBlank()) userAgent = value
                    } else {
                        put(key, value)
                    }
                }
            }
        } else {
            emptyMap()
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .apply {
                userAgent?.let { setUserAgent(it) }
                if (filteredHeaders.isNotEmpty()) {
                    setDefaultRequestProperties(filteredHeaders)
                }
            }

        val isHls = session.streamType.equals("hls", ignoreCase = true) ||
            session.streamUrl.contains(".m3u8", ignoreCase = true)
        val videoUri = Uri.parse(session.streamUrl)
        val videoSource: MediaSource = if (isHls) {
            HlsMediaSource.Factory(httpFactory).createMediaSource(MediaItem.fromUri(videoUri))
        } else {
            ProgressiveMediaSource.Factory(httpFactory).createMediaSource(MediaItem.fromUri(videoUri))
        }

        return if (session.audioUrl.isNotBlank()) {
            val audioSource = ProgressiveMediaSource.Factory(httpFactory)
                .createMediaSource(MediaItem.fromUri(Uri.parse(session.audioUrl)))
            MergingMediaSource(true, videoSource, audioSource)
        } else {
            videoSource
        }
    }
}
