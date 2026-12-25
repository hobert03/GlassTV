package blbl.cat3399.omni

import androidx.media3.common.PlaybackException
import androidx.media3.datasource.HttpDataSource

/**
 * Pure policies for Douyin guest cookie TTL, expired signed-URL retry, and fast-switch gating.
 */
object DouyinCookieTtlPolicy {
    const val DEFAULT_GUEST_TTL_MS: Long = 6L * 60L * 60L * 1000L // 6 hours

    fun isGuestCookieFresh(
        bootstrappedAtMs: Long,
        nowMs: Long,
        hasTtwid: Boolean,
        hasVerifyFp: Boolean,
        hasMsToken: Boolean,
        ttlMs: Long = DEFAULT_GUEST_TTL_MS,
    ): Boolean {
        if (!hasTtwid || !hasVerifyFp || !hasMsToken) return false
        if (bootstrappedAtMs <= 0L) return false
        val age = nowMs - bootstrappedAtMs
        return age in 0L until ttlMs
    }
}

object OmniPlaybackErrorPolicy {
    private val RETRYABLE_HTTP_CODES = setOf(401, 403, 410)

    fun isRetryableStatus(errorCode: Int, httpStatusCode: Int?): Boolean {
        if (httpStatusCode != null && httpStatusCode in RETRYABLE_HTTP_CODES) {
            return true
        }
        return errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
            errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
            errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
            errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE
    }

    fun isRetryable(error: PlaybackException): Boolean {
        val httpCause = generateSequence(error.cause) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()
        return isRetryableStatus(error.errorCode, httpCause?.responseCode)
    }
}

object OmniFastSwitchGuard {
    const val DEFAULT_COOLDOWN_MS: Long = 350L

    fun canSwitch(lastSwitchAtMs: Long, nowMs: Long, cooldownMs: Long = DEFAULT_COOLDOWN_MS): Boolean =
        lastSwitchAtMs <= 0L || (nowMs - lastSwitchAtMs) >= cooldownMs

    fun isTokenCurrent(requestToken: Long, currentToken: Long): Boolean =
        requestToken == currentToken
}
