package blbl.cat3399.omni.provider

import blbl.cat3399.omni.*

interface OmniNativeProvider {
    val mode: String

    suspend fun warmup(): Boolean = true

    suspend fun getChannels(): List<OmniChannel>
    suspend fun getFeed(channelId: String = "", cursor: String = ""): Pair<List<OmniMediaItem>, String>
    suspend fun search(query: String, cursor: String = ""): Pair<List<OmniMediaItem>, String>
    suspend fun getAuthorFeed(authorId: String, cursor: String = ""): Pair<List<OmniMediaItem>, String> =
        getFeed(channelId = "author:$authorId", cursor = cursor)

    suspend fun preResolve(id: String, episodeId: String = "", quality: String = ""): OmniPreResolveResult? = null
    suspend fun play(
        mediaId: String,
        episodeId: String = "",
        quality: String = "",
        audioTrack: String = "",
        playlistId: String = ""
    ): OmniPlaySession

    suspend fun closePlay(sessionId: String) {}
    suspend fun getComments(mediaId: String, cursor: String = ""): Pair<List<OmniComment>, String> =
        emptyList<OmniComment>() to ""

    suspend fun getAuthStatus(): OmniAuthStatus
    suspend fun logout(): Boolean

    suspend fun getHongguoTrack(tab: String = "favorites"): List<OmniMediaItem> = emptyList()
    suspend fun startQrLogin(): OmniQrSession = throw UnsupportedOperationException("$mode does not support QR login")
    suspend fun pollQrLogin(sessionId: String): OmniQrPollResult = throw UnsupportedOperationException("$mode does not support QR login")

    suspend fun importAuthCookies(rawJson: String): OmniAuthStatus =
        throw UnsupportedOperationException("$mode does not support cookie import")

    fun trimMemory(level: Int) {}
}
