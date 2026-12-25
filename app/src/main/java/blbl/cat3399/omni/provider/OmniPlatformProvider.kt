package blbl.cat3399.omni.provider

import blbl.cat3399.omni.*

/**
 * Unified provider contract across all Omni platforms (native Kotlin providers and Go Core adapters).
 */
interface OmniPlatformProvider {
    val mode: String
    val sessionPrefix: String
        get() = ""

    suspend fun warmup(): Boolean = true

    suspend fun getChannels(): List<OmniChannel>
    suspend fun getFeed(channelId: String = "", cursor: String = ""): Pair<List<OmniMediaItem>, String>
    suspend fun search(query: String, cursor: String = ""): Pair<List<OmniMediaItem>, String>
    suspend fun getAuthorFeed(authorId: String, cursor: String = ""): Pair<List<OmniMediaItem>, String> =
        getFeed(channelId = "author:$authorId", cursor = cursor)

    suspend fun preResolve(id: String, episodeId: String = "", quality: String = ""): OmniPreResolveResult? = null
    fun invalidatePlayCache(mediaId: String, episodeId: String = "") {}
    suspend fun play(
        mediaId: String,
        episodeId: String = "",
        quality: String = "",
        audioTrack: String = "",
        playlistId: String = "",
    ): OmniPlaySession

    suspend fun closePlay(sessionId: String) {}
    suspend fun getComments(mediaId: String, cursor: String = ""): Pair<List<OmniComment>, String> =
        emptyList<OmniComment>() to ""

    suspend fun getAuthStatus(): OmniAuthStatus
    suspend fun logout(): Boolean

    suspend fun startQrLogin(): OmniQrSession =
        throw UnsupportedOperationException("$mode does not support QR login")

    suspend fun pollQrLogin(sessionId: String): OmniQrPollResult =
        throw UnsupportedOperationException("$mode does not support QR login")

    suspend fun importAuthCookies(rawJson: String): OmniAuthStatus =
        throw UnsupportedOperationException("$mode does not support cookie import")

    suspend fun reportPlayProgress(
        sessionId: String,
        item: OmniMediaItem,
        positionSec: Int,
        durationSec: Int,
        finished: Boolean = false,
        flush: Boolean = false,
    ) {}

    suspend fun getHistory(limit: Int = 60): List<OmniMediaItem> = emptyList()
    suspend fun clearHistory() {}

    fun trimMemory(level: Int) {}
}
