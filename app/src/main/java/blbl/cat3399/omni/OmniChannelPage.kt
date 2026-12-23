package blbl.cat3399.omni

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import blbl.cat3399.aerial.glass.BiliAsyncImage
import blbl.cat3399.aerial.glass.GlassBadge
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassPillButton
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.tvInteractive
import blbl.cat3399.aerial.ui.formatDurationSec
import blbl.cat3399.ui.theme.LocalBiliGlassVisualConfig
import kotlinx.coroutines.launch

private enum class OmniChannelTab(val label: String) {
    VIDEOS("影片"),
    SHORTS("Shorts"),
}

/**
 * External-platform Creator / Channel Page modeled directly on BiliGlass's `AerialUpChannelPage`.
 *
 * - Supports Douyin natively via Go Core `channel=author:<secUID>`
 * - For YouTube (where Go Core currently exposes no HTTP channel route), shows a clear hint
 *   with a one-click fallback to search videos by the creator's name.
 * - Zero GPU realtime blur (uses tiny 40x54 static cover backdrop).
 */
@Composable
fun OmniChannelPage(
    mode: String,
    authorId: String,
    initName: String,
    initAvatar: String? = null,
    onBack: () -> Unit,
    onPlayOmniVideo: (OmniMediaItem, List<OmniMediaItem>) -> Unit,
) {
    val context = LocalContext.current
    val perf = rememberOmniPerformanceProfile()
    val scope = rememberCoroutineScope()
    val client = remember(context) { OmniCoreClient(context) }
    val m3 = LocalBiliGlassVisualConfig.current.m3Tonal
    val openedAtMs = remember { SystemClock.uptimeMillis() }
    val backFocus = remember { FocusRequester() }
    val gridState = rememberLazyGridState()

    var activeTab by remember(mode, authorId) { mutableStateOf(OmniChannelTab.VIDEOS) }
    var items by remember(mode, authorId) { mutableStateOf<List<OmniMediaItem>>(emptyList()) }
    var nextCursor by remember(mode, authorId) { mutableStateOf("") }
    var loading by remember(mode, authorId) { mutableStateOf(false) }
    var errorMsg by remember(mode, authorId) { mutableStateOf<String?>(null) }
    var routeUnsupported by remember(mode, authorId) { mutableStateOf(false) }
    var usingSearchFallback by remember(mode, authorId) { mutableStateOf(false) }

    val videoItems = remember(items) { items.filterNot { it.isVertical } }
    val shortItems = remember(items) { items.filter { it.isVertical } }

    fun load(reset: Boolean, searchFallback: Boolean = usingSearchFallback) {
        if (loading) return
        if (!reset && nextCursor.isBlank()) return
        val cursor = if (reset) "" else nextCursor
        loading = true
        if (reset) {
            items = emptyList()
            nextCursor = ""
            errorMsg = null
            routeUnsupported = false
        }
        scope.launch {
            runCatching {
                if (searchFallback || authorId.isBlank()) {
                    val q = initName.ifBlank { authorId }
                    client.search(mode = mode, query = q, cursor = cursor)
                } else {
                    client.getAuthorFeed(mode = mode, authorId = authorId, cursor = cursor)
                }
            }.onSuccess { (fetched, next) ->
                items = if (reset) fetched else (items + fetched).distinctBy { it.stableKey() }
                nextCursor = next
                errorMsg = null
                usingSearchFallback = searchFallback || authorId.isBlank()
            }.onFailure { err ->
                val msg = err.message.orEmpty()
                if (!searchFallback && (msg.contains("404") || msg.contains("没有这个频道") || msg.contains("未知"))) {
                    routeUnsupported = true
                    errorMsg = "Go Core 尚未開放 ${mode.uppercase()} 頻道主頁 HTTP 路由"
                } else {
                    errorMsg = msg.ifBlank { "載入頻道內容失敗" }
                }
            }
            loading = false
        }
    }

    LaunchedEffect(mode, authorId) {
        load(reset = true, searchFallback = authorId.isBlank())
        runCatching { backFocus.requestFocus() }
    }

    val preloadLookahead = (perf.beyondBoundsItemCount * 2).coerceIn(2, 8)
    val shouldLoadMore by remember(preloadLookahead) {
        derivedStateOf {
            val layout = gridState.layoutInfo
            val lastVisible = layout.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= (layout.totalItemsCount - preloadLookahead).coerceAtLeast(0) && layout.totalItemsCount > 0
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore && nextCursor.isNotBlank()) {
            load(reset = false)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(m3.surfaceLowest)
            .onPreviewKeyEvent { ev ->
                val isBack = ev.key == Key.Back || ev.key == Key.Escape || ev.key == Key.ButtonB
                if (isBack && ev.type == KeyEventType.KeyDown) {
                    if (ev.nativeKeyEvent.downTime >= openedAtMs && ev.nativeKeyEvent.repeatCount == 0) {
                        onBack()
                    }
                    true
                } else {
                    false
                }
            },
    ) {
        // Low-res static backdrop (zero GPU blur; disabled on low-RAM tier)
        val bannerCover = initAvatar ?: items.firstOrNull()?.cover
        if (perf.enableAmbientBackdrop && !bannerCover.isNullOrBlank()) {
            OmniStaticAmbientBackdrop(
                coverUrl = bannerCover,
                intensity = 0.26f,
                targetW = 40,
                targetH = 54,
                modifier = Modifier.fillMaxSize(),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 32.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Channel Header (mirrors AerialUpChannelPage)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(m3.surfaceContainer.copy(alpha = 0.90f))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OmniTvFocusCapsule(
                    text = "返回",
                    selected = false,
                    onClick = onBack,
                    modifier = Modifier.focusRequester(backFocus),
                )
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!initAvatar.isNullOrBlank()) {
                        BiliAsyncImage(
                            url = initAvatar,
                            resizeSuffix = null,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        val glyph = initName.firstOrNull()?.uppercase() ?: mode.firstOrNull()?.uppercase() ?: "C"
                        BasicText(glyph, style = GlassType.Title.copy(color = Color.White))
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BasicText(
                        text = initName.ifBlank { authorId.ifBlank { "頻道主頁" } },
                        style = GlassType.Title.copy(color = m3.onSurface, fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val metaText = buildString {
                        append(mode.uppercase())
                        if (authorId.isNotBlank()) append(" · $authorId")
                        if (usingSearchFallback) append(" · 搜尋模式")
                        if (items.isNotEmpty()) append(" · ${items.size} 部影片")
                    }
                    BasicText(
                        text = metaText,
                        style = GlassType.Caption.copy(color = m3.onSurfaceVariant),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Tabs row (show Shorts tab when Shorts exist)
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OmniTvFocusCapsule(
                    text = "影片 (${videoItems.size})",
                    selected = activeTab == OmniChannelTab.VIDEOS,
                    onClick = { activeTab = OmniChannelTab.VIDEOS },
                )
                if (shortItems.isNotEmpty() || mode == "youtube") {
                    OmniTvFocusCapsule(
                        text = "Shorts (${shortItems.size})",
                        selected = activeTab == OmniChannelTab.SHORTS,
                        onClick = { activeTab = OmniChannelTab.SHORTS },
                    )
                }
            }

            // Content Area
            val showing = if (activeTab == OmniChannelTab.SHORTS) shortItems else videoItems
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading && items.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            BasicText("正在載入頻道影片...", style = GlassType.Body.copy(color = m3.onSurfaceVariant))
                        }
                    }
                    errorMsg != null && items.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                BasicText(errorMsg.orEmpty(), style = GlassType.Headline.copy(color = m3.onSurface))
                                if (routeUnsupported && initName.isNotBlank()) {
                                    GlassPillButton(
                                        text = "改以搜尋「$initName」影片",
                                        selected = true,
                                        accentColor = GlassPalette.Accent,
                                        onClick = { load(reset = true, searchFallback = true) },
                                    )
                                } else {
                                    GlassPillButton(
                                        text = "重試",
                                        selected = true,
                                        accentColor = GlassPalette.Accent,
                                        onClick = { load(reset = true) },
                                    )
                                }
                            }
                        }
                    }
                    showing.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            BasicText(
                                text = if (activeTab == OmniChannelTab.SHORTS) "目前無 Shorts 內容" else "暫無影片",
                                style = GlassType.Body.copy(color = m3.onSurfaceVariant),
                            )
                        }
                    }
                    activeTab == OmniChannelTab.SHORTS -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(6),
                            state = gridState,
                            contentPadding = PaddingValues(bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(showing, key = { idx, it -> "${it.stableKey()}_$idx" }) { _, item ->
                                OmniShortGridCard(
                                    item = item,
                                    onClick = { onPlayOmniVideo(item.copy(isVertical = true), showing) },
                                )
                            }
                        }
                    }
                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            state = gridState,
                            contentPadding = PaddingValues(bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(showing, key = { idx, it -> "${it.stableKey()}_$idx" }) { _, item ->
                                ChannelOmniVideoTile(
                                    item = item,
                                    onClick = { onPlayOmniVideo(item, showing) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelOmniVideoTile(
    item: OmniMediaItem,
    onClick: () -> Unit,
) {
    val perf = rememberOmniPerformanceProfile()
    val m3 = LocalBiliGlassVisualConfig.current.m3Tonal
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(
        modifier = Modifier
            .graphicsLayer {
                val s = if (focused && perf.enableFocusBounce) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .padding(2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(m3.surfaceContainer)
            .then(
                if (focused) Modifier.border(2.dp, m3.pillFocusedBorder, RoundedCornerShape(16.dp))
                else Modifier,
            )
            .tvInteractive(interaction, onClick = onClick)
            .padding(bottom = 10.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)),
        ) {
            BiliAsyncImage(
                url = item.cover,
                resizeSuffix = null,
                maxDecodePx = perf.coverMaxDecodePx,
                modifier = Modifier.fillMaxSize(),
            )
            val badge = item.badge.ifBlank { formatDurationSec(item.durationSec) }
            if (badge.isNotBlank()) {
                GlassBadge(
                    text = badge,
                    bgColor = Color.Black.copy(alpha = 0.68f),
                    textColor = Color.White,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 6.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = item.title,
            style = GlassType.Body.copy(color = m3.onSurface),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp).height(38.dp),
        )
        if (item.subtitle.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            BasicText(
                text = item.subtitle,
                style = GlassType.Caption.copy(color = m3.onSurfaceVariant),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 10.dp),
            )
        }
    }
}
