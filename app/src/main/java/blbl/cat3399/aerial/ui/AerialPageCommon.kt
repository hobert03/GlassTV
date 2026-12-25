package blbl.cat3399.aerial.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import blbl.cat3399.BuildConfig
import blbl.cat3399.aerial.audio.AerialDolbyRenderersFactory
import blbl.cat3399.aerial.audio.ChipsetProfile
import blbl.cat3399.aerial.audio.DolbyDecoderMode
import blbl.cat3399.aerial.audio.DolbyVisionPolicy
import blbl.cat3399.aerial.glass.BiliAsyncImage
import blbl.cat3399.aerial.glass.BiliImageCache
import blbl.cat3399.aerial.glass.GlassBadge
import blbl.cat3399.aerial.glass.GlassGlyph
import blbl.cat3399.aerial.glass.GlassIcon
import blbl.cat3399.aerial.glass.GlassIconButton
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassPillButton
import blbl.cat3399.aerial.glass.GlassSegmentedBar
import blbl.cat3399.aerial.glass.GlassSurface
import blbl.cat3399.aerial.glass.GlassThemeMode
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.GlassVisualStyle
import blbl.cat3399.aerial.glass.liquidGlassSurface
import blbl.cat3399.aerial.glass.tvInteractive
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.device.DeviceProfileEngine
import blbl.cat3399.player.hdr.HdrCompatEngine
import blbl.cat3399.player.hdr.HdrDeviceProfile
import blbl.cat3399.player.hdr.DisplayHdrCapabilityTier
import blbl.cat3399.ui.foundation.TvOverlayHost
import blbl.cat3399.ui.foundation.TvScrollableSettingsColumn
import blbl.cat3399.ui.foundation.tvBringIntoViewOnFocus
import blbl.cat3399.ui.foundation.tvFocusAnchor
import blbl.cat3399.ui.foundation.tvFocusGroup
import blbl.cat3399.ui.foundation.TvFocusBoundary
import blbl.cat3399.ui.theme.BiliGlassBackdropBox
import blbl.cat3399.ui.theme.BiliGlassBackdropHost
import blbl.cat3399.ui.theme.BiliGlassThemeStyle
import blbl.cat3399.ui.theme.LocalBiliGlassVisualConfig
import blbl.cat3399.ui.theme.RenderEffectTier
import blbl.cat3399.ui.theme.expressiveGroupShape
import androidx.compose.foundation.shape.RoundedCornerShape
import blbl.cat3399.core.model.BangumiEpisode
import blbl.cat3399.core.model.BangumiSeason
import blbl.cat3399.core.model.BangumiSeasonDetail
import blbl.cat3399.core.model.FavFolder
import blbl.cat3399.core.model.Following
import blbl.cat3399.core.model.HistoryEntry
import blbl.cat3399.core.model.LiveRoomCard
import blbl.cat3399.core.model.VideoCard
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.omni.HongguoPosterCard
import blbl.cat3399.omni.HongguoTheaterHomeFeed
import blbl.cat3399.omni.OmniAuthStatus
import blbl.cat3399.omni.OmniChannel
import blbl.cat3399.omni.OmniCoreClient
import blbl.cat3399.omni.OmniCoreManager
import blbl.cat3399.omni.OmniHistoryStore
import blbl.cat3399.omni.OmniMediaItem
import blbl.cat3399.omni.rememberOmniPerformanceProfile
import blbl.cat3399.omni.OmniTvFocusCapsule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch


data class AccountSummary(
    val isLogin: Boolean = false,
    val mid: Long = 0L,
    val uname: String = "",
    val face: String? = null,
    val level: Int = 0,
    val vipLabel: String = "",
)


internal fun normalizeOmniTitle(title: String): String =
    title.lowercase().replace(Regex("[\\s\\p{Punct}]+"), "").trim()

internal fun dedupOmniItems(items: List<OmniMediaItem>): List<OmniMediaItem> {
    val seenKeys = HashSet<String>(items.size)
    val seenTitles = HashSet<String>(items.size)
    val out = ArrayList<OmniMediaItem>(items.size)
    for (item in items) {
        val key = item.stableKey()
        if (!seenKeys.add(key)) continue
        val normTitle = normalizeOmniTitle(item.title)
        if (normTitle.length >= 6 && !seenTitles.add(normTitle)) continue
        out.add(item)
    }
    return out
}

internal fun OmniMediaItem.toVideoCard(): VideoCard =
    VideoCard(
        bvid = stableKey(),
        cid = null,
        aid = null,
        title = title,
        coverUrl = cover,
        durationSec = durationSec,
        ownerName = author,
        ownerFace = null,
        view = null,
        danmaku = null,
        pubDate = null,
        pubDateText = subtitle.takeIf { it.isNotBlank() },
        progressSec = progressSec.takeIf { it > 0 }?.toLong(),
    )


@Composable
internal fun rememberResponsiveColumns(tvDefault: Int = 4): Int {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return when {
        widthDp < 600 -> (tvDefault - 2).coerceAtLeast(2)
        widthDp < 840 -> (tvDefault - 1).coerceAtLeast(3)
        else -> tvDefault
    }
}


@Composable
internal fun LightweightCapsuleTab(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val visualConfig = LocalBiliGlassVisualConfig.current
    val isExpressive = visualConfig.effectiveTier == RenderEffectTier.PRESET_ANIM
    val m3 = visualConfig.m3Tonal
    val pillShape = RoundedCornerShape(999.dp)
    val bgColor = when {
        focused && isExpressive -> m3.surfaceHigh
        focused -> if (visualConfig.isDark) Color.White.copy(alpha = 0.24f) else Color.Black.copy(alpha = 0.12f)
        selected && isExpressive -> m3.pillActiveContainer
        selected -> if (visualConfig.isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.07f)
        else -> Color.Transparent
    }
    val fgColor = when {
        focused && isExpressive -> m3.onSurface
        focused -> if (visualConfig.isDark) Color.White else Color(0xFF0E141E)
        selected && isExpressive -> m3.pillActiveContent
        selected -> if (visualConfig.isDark) Color.White else m3.accent
        else -> GlassPalette.Label
    }
    Box(
        modifier = modifier
            .clip(pillShape)
            .background(bgColor)
            .then(
                if (focused) Modifier.border(1.5.dp, m3.accent, pillShape) else Modifier
            )
            .tvInteractive(interaction, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = GlassType.Callout.copy(color = fgColor),
            maxLines = 1,
        )
    }
}

@Composable
internal fun VideoGridBody(
    items: List<VideoCard>,
    loading: Boolean,
    errorMsg: String?,
    emptyText: String,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onPlayVideo: (VideoCard) -> Unit,
    onCoverFocused: (String?) -> Unit,
    topPadding: Dp = 4.dp,
    gridState: LazyGridState = rememberLazyGridState(),
) {
    val cols = rememberResponsiveColumns(tvDefault = 4)
    when {
        loading && items.isEmpty() -> CenteredStatusText("正在載入影片...")
        errorMsg != null && items.isEmpty() -> EmptyGlassPrompt(errorMsg, "重試", onRetry)
        items.isEmpty() -> CenteredStatusText(emptyText)
        else -> {
            LazyVerticalGrid(
                state = gridState,
                columns = GridCells.Fixed(cols),
                contentPadding = PaddingValues(top = topPadding, bottom = 28.dp, start = 108.dp, end = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(items, key = { idx, card -> "${card.stableKey()}_$idx" }) { index, card ->
                    if (index >= items.size - 8) {
                        LaunchedEffect(items.size) { onLoadMore() }
                    }
                    GlassVideoCard(
                        card = card,
                        onClick = { onPlayVideo(card) },
                        onFocused = onCoverFocused,
                    )
                }
            }
        }
    }
}

@Composable
internal fun CenteredStatusText(text: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        GlassSurface(corner = 18.dp, fillColor = GlassPalette.Glass) {
            BasicText(text, style = GlassType.Body, modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp))
        }
    }
}

@Composable
internal fun EmptyGlassPrompt(title: String, actionLabel: String, onAction: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        GlassSurface(corner = 22.dp, fillColor = GlassPalette.Glass) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BasicText(title, style = GlassType.Headline)
                GlassPillButton(text = actionLabel, accentColor = GlassPalette.Accent, selected = true, onClick = onAction)
            }
        }
    }
}

/**
 * Independent external-platform search page (`youtube`, `douyin`, `hongguo`).
 * Completely isolated from Bilibili hot words, tabs, and `BiliApi.*`.
 */
