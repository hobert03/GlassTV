package blbl.cat3399.omni

import androidx.media3.common.PlaybackException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OmniPlaybackPoliciesTest {
    @Test
    fun douyinCookieTtl_freshWithinWindowAndRequiresAllTokens() {
        val t0 = 1_700_000_000_000L
        assertTrue(
            DouyinCookieTtlPolicy.isGuestCookieFresh(
                bootstrappedAtMs = t0,
                nowMs = t0 + 2L * 60L * 60L * 1000L,
                hasTtwid = true,
                hasVerifyFp = true,
                hasMsToken = true,
            ),
        )
        // Expired after 6 hours
        assertFalse(
            DouyinCookieTtlPolicy.isGuestCookieFresh(
                bootstrappedAtMs = t0,
                nowMs = t0 + DouyinCookieTtlPolicy.DEFAULT_GUEST_TTL_MS,
                hasTtwid = true,
                hasVerifyFp = true,
                hasMsToken = true,
            ),
        )
        // Missing any required guest cookie invalidates freshness
        assertFalse(
            DouyinCookieTtlPolicy.isGuestCookieFresh(
                bootstrappedAtMs = t0,
                nowMs = t0 + 1_000L,
                hasTtwid = false,
                hasVerifyFp = true,
                hasMsToken = true,
            ),
        )
        assertFalse(
            DouyinCookieTtlPolicy.isGuestCookieFresh(
                bootstrappedAtMs = 0L,
                nowMs = t0,
                hasTtwid = true,
                hasVerifyFp = true,
                hasMsToken = true,
            ),
        )
    }

    @Test
    fun playbackErrorPolicy_retriesExpiredUrlAndHttpIoErrorsOnly() {
        assertTrue(OmniPlaybackErrorPolicy.isRetryableStatus(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 403))
        assertTrue(OmniPlaybackErrorPolicy.isRetryableStatus(PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS, 410))
        assertTrue(OmniPlaybackErrorPolicy.isRetryableStatus(PlaybackException.ERROR_CODE_IO_UNSPECIFIED, null))
        assertFalse(OmniPlaybackErrorPolicy.isRetryableStatus(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED, null))
        assertFalse(OmniPlaybackErrorPolicy.isRetryableStatus(PlaybackException.ERROR_CODE_DECODING_FAILED, null))
    }

    @Test
    fun fastSwitchGuard_enforcesCooldownAndGenerationToken() {
        assertTrue(OmniFastSwitchGuard.canSwitch(lastSwitchAtMs = 0L, nowMs = 100L))
        assertFalse(OmniFastSwitchGuard.canSwitch(lastSwitchAtMs = 1_000L, nowMs = 1_200L))
        assertTrue(OmniFastSwitchGuard.canSwitch(lastSwitchAtMs = 1_000L, nowMs = 1_350L))
        assertTrue(OmniFastSwitchGuard.isTokenCurrent(requestToken = 5L, currentToken = 5L))
        assertFalse(OmniFastSwitchGuard.isTokenCurrent(requestToken = 4L, currentToken = 5L))
    }
}
