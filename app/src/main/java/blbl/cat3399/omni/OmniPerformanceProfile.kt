package blbl.cat3399.omni

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import blbl.cat3399.aerial.ui.AerialPrefs
import blbl.cat3399.core.device.DeviceProfileEngine
import blbl.cat3399.core.device.DeviceTier

/**
 * Unified performance tier policy for external-platform UI (`omni/`: YouTube, Douyin,
 * Hongguo, and Platform Picker), derived directly from [DeviceProfileEngine].
 *
 * Ensures low-power / S905 / Pocket TV 2 devices disable GPU realtime blur, reduce
 * off-screen grid/row preloading, downscale decoded covers, and avoid expensive
 * focus bounce animations or shadow redraws.
 */
@Immutable
data class OmniPerformanceProfile(
    val tier: DeviceTier,
    val isLowPowerTier: Boolean,
    val disableRealtimeBlur: Boolean,
    val enableFocusBounce: Boolean,
    val enableFocusShadow: Boolean,
    val beyondBoundsItemCount: Int,
    val coverMaxDecodePx: Int,
    val preferRgb565: Boolean,
    val enableAmbientBackdrop: Boolean,
) {
    companion object {
        fun fromTier(tier: DeviceTier, liteMode: Boolean = false): OmniPerformanceProfile {
            if (liteMode || tier == DeviceTier.LEGACY_LOW_RAM) {
                return OmniPerformanceProfile(
                    tier = tier,
                    isLowPowerTier = true,
                    disableRealtimeBlur = true,
                    enableFocusBounce = false,
                    enableFocusShadow = false,
                    beyondBoundsItemCount = 1,
                    coverMaxDecodePx = 320,
                    preferRgb565 = true,
                    enableAmbientBackdrop = false,
                )
            }
            return when (tier) {
                DeviceTier.MID_S905_TV -> OmniPerformanceProfile(
                    tier = tier,
                    isLowPowerTier = true,
                    disableRealtimeBlur = true,
                    enableFocusBounce = false,
                    enableFocusShadow = false,
                    beyondBoundsItemCount = 2,
                    coverMaxDecodePx = 420,
                    preferRgb565 = true,
                    enableAmbientBackdrop = true,
                )

                DeviceTier.POCKET_TV_2 -> OmniPerformanceProfile(
                    tier = tier,
                    isLowPowerTier = true,
                    disableRealtimeBlur = true,
                    enableFocusBounce = false,
                    enableFocusShadow = false,
                    beyondBoundsItemCount = 2,
                    coverMaxDecodePx = 480,
                    preferRgb565 = true,
                    enableAmbientBackdrop = true,
                )

                DeviceTier.FLAGSHIP_TV -> OmniPerformanceProfile(
                    tier = tier,
                    isLowPowerTier = false,
                    disableRealtimeBlur = false,
                    enableFocusBounce = true,
                    enableFocusShadow = true,
                    beyondBoundsItemCount = 4,
                    coverMaxDecodePx = 720,
                    preferRgb565 = false,
                    enableAmbientBackdrop = true,
                )

                DeviceTier.LEGACY_LOW_RAM -> fromTier(tier, liteMode = true)
            }
        }

        fun resolve(context: Context): OmniPerformanceProfile {
            val snap = DeviceProfileEngine.getSnapshot(context)
            val lite = AerialPrefs.isLitePerformanceMode(context)
            return fromTier(tier = snap.tier, liteMode = lite)
        }
    }
}

@Composable
fun rememberOmniPerformanceProfile(): OmniPerformanceProfile {
    val context = LocalContext.current
    return remember(context) { OmniPerformanceProfile.resolve(context) }
}
