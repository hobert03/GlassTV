package blbl.cat3399.omni.provider

import blbl.cat3399.omni.OmniMediaItem

interface OmniNativeProvider : OmniPlatformProvider {
    suspend fun getHongguoTrack(tab: String = "favorites"): List<OmniMediaItem> = emptyList()
}
