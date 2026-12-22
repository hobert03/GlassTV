package blbl.cat3399.omni

data class OmniCoreConfig(
    val apiBaseUrl: String,
    val mediaBaseUrl: String,
    val token: String,
    val error: String = "",
)

data class OmniChannel(
    val id: String,
    val name: String,
)

data class OmniMediaItem(
    val source: String,
    val id: String,
    val title: String,
    val author: String = "",
    val authorId: String = "",
    val subtitle: String = "",
    val badge: String = "",
    val cover: String = "",
    val durationSec: Int = 0,
    val progressSec: Int = 0,
    val isVertical: Boolean = false,
    val aspect: String = "16:9",
    val watchedAtMs: Long = 0L,
) {
    fun stableKey(): String = "$source:$id"
}

data class OmniChannelInfo(
    val id: String,
    val name: String,
    val avatar: String = "",
    val banner: String = "",
    val subCountText: String = "",
    val description: String = "",
    val items: List<OmniMediaItem> = emptyList(),
    val nextCursor: String = "",
)

data class OmniQuality(
    val id: String,
    val label: String,
    val active: Boolean = false,
)

data class OmniPlaySession(
    val sessionId: String,
    val streamUrl: String,
    val streamType: String = "",
    val audioUrl: String = "",
    val author: String = "",
    val authorId: String = "",
    val authorAvatar: String = "",
    val subtitle: String = "",
    val headers: Map<String, String> = emptyMap(),
    val episodes: List<OmniMediaItem> = emptyList(),
    val qualities: List<OmniQuality> = emptyList(),
    val isVertical: Boolean = false,
    val nextCard: OmniMediaItem? = null,
)

data class OmniComment(
    val id: String,
    val author: String,
    val content: String,
    val likeCount: Long = 0L,
    val timeText: String = "",
)

data class OmniAuthStatus(
    val mode: String,
    val signedIn: Boolean = false,
    val account: String = "",
    val canQr: Boolean = false,
    val canImport: Boolean = false,
)

data class OmniQrSession(
    val sessionId: String,
    val qrUrl: String = "",
    val userCode: String = "",
    val verificationUrl: String = "",
    val expiresInSec: Int = 180,
    val pollIntervalSec: Int = 2,
    val hint: String = "",
)

data class OmniQrPollResult(
    val status: String,
    val account: String = "",
    val message: String = "",
    val qrUrl: String = "",
    val slowDown: Boolean = false,
)
