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


@Composable
fun MyLibraryPage(
    account: AccountSummary,
    onPlayVideo: (VideoCard) -> Unit,
    onCoverFocused: (String?) -> Unit,
    onOpenLogin: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0=歷史記錄 1=稍後再看 2=收藏夾
    var videos by remember { mutableStateOf<List<VideoCard>>(emptyList()) }
    var favFolders by remember { mutableStateOf<List<FavFolder>>(emptyList()) }
    var activeFavId by remember { mutableStateOf<Long?>(null) }
    var histCursor by remember { mutableStateOf<BiliApi.HistoryCursor?>(null) }
    var favPage by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun loadLibrary(reset: Boolean = true) {
        if (!account.isLogin) return
        if (reset) {
            loading = true
            errorMsg = null
        } else {
            if (loadingMore || loading) return
            if (tab == 1) return
            if (tab == 0 && histCursor == null) return
            loadingMore = true
        }
        scope.launch {
            runCatching {
                when (tab) {
                    0 -> {
                        val c = if (reset) null else histCursor
                        val page = BiliApi.historyCursor(
                            max = c?.max ?: 0L,
                            business = c?.business,
                            viewAt = c?.viewAt ?: 0L,
                            ps = 24,
                        )
                        histCursor = page.cursor
                        page.items.mapNotNull { (it as? HistoryEntry.Video)?.card }
                    }
                    1 -> BiliApi.toViewList()
                    else -> {
                        val folders = favFolders.ifEmpty {
                            if (account.mid > 0L) BiliApi.favFolders(account.mid) else emptyList()
                        }
                        favFolders = folders
                        val fid = activeFavId ?: folders.firstOrNull()?.mediaId
                        activeFavId = fid
                        val targetPn = if (reset) 1 else favPage + 1
                        val res = if (fid != null) BiliApi.favFolderResources(mediaId = fid, pn = targetPn, ps = 24).items else emptyList()
                        if (res.isNotEmpty()) favPage = targetPn
                        res
                    }
                }
            }.onSuccess { list ->
                videos = if (reset) list else (videos + list).distinctBy { it.stableKey() }
                if (reset && list.isNotEmpty()) onCoverFocused(list.first().coverUrl)
            }.onFailure { err ->
                if (reset) errorMsg = err.message ?: "載入失敗"
            }
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(tab, activeFavId, account.isLogin, account.mid) {
        histCursor = null
        favPage = 1
        loadLibrary(reset = true)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Liquid Glass Account Header Card
        GlassSurface(
            corner = 20.dp,
            fillColor = GlassPalette.Glass,
            modifier = Modifier.fillMaxWidth().padding(start = 108.dp, bottom = 14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!account.face.isNullOrBlank()) {
                    BiliAsyncImage(
                        url = account.face,
                        resizeSuffix = "@120w_120h_1c.webp",
                        modifier = Modifier.size(48.dp).clip(CircleShape),
                    )
                } else {
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).background(GlassPalette.FillStrong),
                        contentAlignment = Alignment.Center,
                    ) {
                        GlassGlyph(GlassIcon.Person, GlassPalette.Label, size = 24.dp)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BasicText(
                            text = if (account.isLogin) account.uname.ifBlank { "Bilibili 用戶" } else "未登入",
                            style = GlassType.Title,
                        )
                        if (account.isLogin && account.level > 0) {
                            GlassBadge("LV${account.level}", bgColor = GlassPalette.FillStrong)
                        }
                        if (account.vipLabel.isNotBlank()) {
                            GlassBadge(account.vipLabel, bgColor = GlassPalette.BiliPink.copy(alpha = 0.85f))
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    BasicText(
                        text = if (account.isLogin) "已同步播放記錄、收藏夾與大會員杜比全景聲權限" else "掃碼登入以啟用 4K、杜比全景聲及雲端同步",
                        style = GlassType.Callout,
                    )
                }
                GlassPillButton(
                    text = if (account.isLogin) "切換帳號" else "掃碼登入",
                    accentColor = GlassPalette.BiliPink,
                    selected = !account.isLogin,
                    onClick = onOpenLogin,
                )
            }
        }

        if (!account.isLogin) {
            EmptyGlassPrompt("登入後可瀏覽歷史記錄、稍後再看與收藏夾", "立即掃碼登入", onOpenLogin)
            return
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 108.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GlassSegmentedBar {
                GlassPillButton(text = "歷史記錄", selected = tab == 0, onClick = { tab = 0 })
                GlassPillButton(text = "稍後再看", selected = tab == 1, onClick = { tab = 1 })
                GlassPillButton(text = "我的收藏", selected = tab == 2, onClick = { tab = 2 })
            }
            GlassIconButton(onClick = { loadLibrary() }) { tint ->
                GlassGlyph(GlassIcon.Refresh, tint, size = 18.dp)
            }
        }

        if (tab == 2 && favFolders.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(start = 108.dp, bottom = 10.dp),
            ) {
                items(favFolders, key = { it.mediaId }) { folder ->
                    GlassPillButton(
                        text = folder.title,
                        trailingText = "${folder.mediaCount}",
                        selected = activeFavId == folder.mediaId,
                        onClick = { activeFavId = folder.mediaId },
                    )
                }
            }
        }

        VideoGridBody(
            items = videos,
            loading = loading,
            errorMsg = errorMsg,
            emptyText = "此分類暫無影片",
            onRetry = { loadLibrary(reset = true) },
            onLoadMore = { loadLibrary(reset = false) },
            onPlayVideo = onPlayVideo,
            onCoverFocused = onCoverFocused,
        )
    }
}


private data class YtLibraryTab(
    val sectionId: String,
    val label: String,
)

private val YT_LIBRARY_TABS = listOf(
    YtLibraryTab("FEhistory", "觀看記錄"),
    YtLibraryTab("WL", "稍後觀看"),
    YtLibraryTab("LL", "喜歡的影片"),
    YtLibraryTab("FEplaylist_aggregation", "播放清單"),
    YtLibraryTab("FEsubscriptions", "訂閱頻道"),
)

/**
 * Per-platform "My" page (`youtube`, `douyin`, `hongguo`):
 * - Account login / logout / switch platform card (with YouTube avatar + Premium/Lite pill)
 * - For YouTube: horizontal tabs backed by `GET /api/youtube/library`
 *   (FEhistory, WL, LL, FEplaylist_aggregation, FEsubscriptions)
 * - Platform-isolated local watch history fallback with resume & clear
 */
@Composable
fun OmniMinePage(
    platformId: String,
    platformLabel: String,
    onOpenLogin: () -> Unit,
    onOpenPlatformPicker: () -> Unit,
    onPlayOmniVideo: (OmniMediaItem, List<OmniMediaItem>) -> Unit,
    onCoverFocused: (String?) -> Unit,
    onAuthChanged: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember(context) { OmniCoreClient(context) }
    val perf = rememberOmniPerformanceProfile()
    var authStatus by remember(platformId) { mutableStateOf<OmniAuthStatus?>(null) }
    var watchHistory by remember(platformId) { mutableStateOf(OmniHistoryStore.listWatch(context, platformId)) }
    var hongguoFavorites by remember(platformId) { mutableStateOf<List<OmniMediaItem>>(emptyList()) }
    var historySynced by remember(platformId) { mutableStateOf(false) }
    var busyLogout by remember { mutableStateOf(false) }

    // YouTube library tab state
    var ytSelectedSection by remember(platformId) { mutableStateOf(YT_LIBRARY_TABS.first().sectionId) }
    var ytLibItems by remember(platformId, ytSelectedSection) { mutableStateOf<List<OmniMediaItem>>(emptyList()) }
    var ytLibCursor by remember(platformId, ytSelectedSection) { mutableStateOf("") }
    var ytLibLoading by remember(platformId, ytSelectedSection) { mutableStateOf(false) }
    var ytLibError by remember(platformId, ytSelectedSection) { mutableStateOf<String?>(null) }

    fun loadYtLibrary(section: String, reset: Boolean) {
        if (platformId != "youtube" || !AerialPrefs.isYouTubeEnabled(context) || !OmniCoreManager.isLoaded()) return
        if (ytLibLoading) return
        if (!reset && ytLibCursor.isBlank()) return
        val cursor = if (reset) "" else ytLibCursor
        ytLibLoading = true
        if (reset) {
            ytLibError = null
        }
        scope.launch {
            runCatching { client.getYouTubeLibrary(section, cursor) }
                .onSuccess { page ->
                    val merged = if (reset) page.items else (ytLibItems + page.items).distinctBy { it.stableKey() }
                    ytLibItems = merged
                    ytLibCursor = page.nextCursor
                    ytLibError = null
                    if (section == "FEhistory" && page.items.isNotEmpty()) {
                        watchHistory = OmniHistoryStore.mergeWithCloud(context, "youtube", page.items)
                        historySynced = true
                    }
                }
                .onFailure { err ->
                    if (reset) ytLibError = err.message ?: "載入失敗"
                }
            ytLibLoading = false
        }
    }

    LaunchedEffect(platformId) {
        watchHistory = OmniHistoryStore.listWatch(context, platformId)
        historySynced = false
        if (platformId == "youtube" && (!AerialPrefs.isYouTubeEnabled(context) || !OmniCoreManager.isLoaded())) {
            return@LaunchedEffect
        }
        val st = runCatching { client.getAuthStatus()[platformId] }.getOrNull()
        authStatus = st
        if (st?.signedIn == true) {
            runCatching { client.getHubHistory(60) }
                .onSuccess { cloud ->
                    val sameMode = cloud.filter { it.source == platformId }
                    watchHistory = OmniHistoryStore.mergeWithCloud(context, platformId, sameMode)
                    historySynced = true
                }
        }
        if (platformId == "hongguo") {
            runCatching { client.getHongguoTrack("favorites") }
                .onSuccess { favs -> hongguoFavorites = favs }
        }
    }

    LaunchedEffect(platformId, ytSelectedSection, authStatus?.signedIn) {
        if (platformId == "youtube" && authStatus?.signedIn == true && AerialPrefs.isYouTubeEnabled(context) && OmniCoreManager.isLoaded()) {
            loadYtLibrary(ytSelectedSection, reset = true)
        }
    }

    val tierPillText = if (platformId == "youtube") {
        when (authStatus?.membershipTier) {
            "PREMIUM" -> "YouTube Premium"
            "PREMIUM_LITE" -> "Premium Lite"
            else -> null
        }
    } else {
        null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 108.dp, top = 8.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        GlassSurface(corner = 20.dp, fillColor = GlassPalette.Glass) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (platformId == "youtube") {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            val avatar = authStatus?.avatarUrl?.takeIf { it.isNotBlank() }
                            if (avatar != null) {
                                BiliAsyncImage(
                                    url = avatar,
                                    resizeSuffix = null,
                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                )
                            } else {
                                GlassGlyph(
                                    icon = GlassIcon.Person,
                                    tint = Color.White.copy(alpha = 0.82f),
                                    size = 24.dp,
                                )
                            }
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val titleText = if (platformId == "youtube" && !authStatus?.accountName.isNullOrBlank()) {
                                authStatus?.accountName.orEmpty()
                            } else {
                                "$platformLabel · 我的"
                            }
                            BasicText(titleText, style = GlassType.Title)
                            if (tierPillText != null) {
                                Box(
                                    modifier = Modifier
                                        .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(999.dp))
                                        .border(0.75.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(999.dp))
                                        .padding(horizontal = 10.dp, vertical = 3.dp),
                                ) {
                                    BasicText(
                                        text = tierPillText,
                                        style = GlassType.Badge.copy(
                                            color = Color.White.copy(alpha = 0.92f),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        val stText = if (authStatus?.signedIn == true) {
                            val detail = listOfNotNull(
                                authStatus?.handle?.takeIf { it.isNotBlank() },
                                authStatus?.account?.takeIf { it.isNotBlank() },
                            ).firstOrNull()
                            "已登入${if (!detail.isNullOrBlank()) " · $detail" else ""}"
                        } else {
                            "尚未登入 $platformLabel 帳號"
                        }
                        BasicText(stText, style = GlassType.Callout.copy(color = GlassPalette.SecondaryLabel))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (authStatus?.signedIn == true) {
                        GlassPillButton(
                            text = if (busyLogout) "登出中..." else "登出",
                            onClick = {
                                if (busyLogout) return@GlassPillButton
                                busyLogout = true
                                scope.launch {
                                    runCatching { client.logout(platformId) }
                                    authStatus = OmniAuthStatus(platformId, signedIn = false)
                                    ytLibItems = emptyList()
                                    ytLibCursor = ""
                                    busyLogout = false
                                    onAuthChanged()
                                }
                            },
                        )
                    } else {
                        GlassPillButton(
                            text = "登入帳號",
                            selected = true,
                            accentColor = GlassPalette.Accent,
                            onClick = onOpenLogin,
                        )
                    }
                    GlassPillButton(
                        text = "切換平台",
                        onClick = onOpenPlatformPicker,
                    )
                }
            }
        }

        if (platformId == "youtube" && authStatus?.signedIn == true) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(end = 8.dp),
            ) {
                items(YT_LIBRARY_TABS, key = { it.sectionId }) { tab ->
                    GlassPillButton(
                        text = tab.label,
                        selected = ytSelectedSection == tab.sectionId,
                        accentColor = Color(0xFFFF0033),
                        onClick = { ytSelectedSection = tab.sectionId },
                    )
                }
                item(key = "yt_lib_refresh") {
                    GlassPillButton(
                        text = if (ytLibLoading) "同步中..." else "刷新雲端",
                        onClick = { loadYtLibrary(ytSelectedSection, reset = true) },
                    )
                }
            }
            val displayItems = if (ytLibItems.isNotEmpty() || ytSelectedSection != "FEhistory") {
                ytLibItems
            } else {
                watchHistory
            }
            val cards = remember(displayItems) { displayItems.map { it.toVideoCard() } }
            val activeLabel = YT_LIBRARY_TABS.firstOrNull { it.sectionId == ytSelectedSection }?.label.orEmpty()
            VideoGridBody(
                items = cards,
                loading = ytLibLoading && displayItems.isEmpty(),
                errorMsg = if (displayItems.isEmpty()) ytLibError else null,
                emptyText = "尚無「$activeLabel」內容",
                onRetry = { loadYtLibrary(ytSelectedSection, reset = true) },
                onLoadMore = { loadYtLibrary(ytSelectedSection, reset = false) },
                onPlayVideo = { card ->
                    val target = displayItems.firstOrNull { it.stableKey() == card.bvid } ?: return@VideoGridBody
                    onPlayOmniVideo(target, displayItems)
                },
                onCoverFocused = onCoverFocused,
            )
            return@Column
        }

        if (platformId == "hongguo" && hongguoFavorites.isNotEmpty()) {
            BasicText("追劇／收藏 (${hongguoFavorites.size})", style = GlassType.Headline)
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(end = 8.dp),
            ) {
                items(hongguoFavorites, key = { "fav_${it.stableKey()}" }) { item ->
                    HongguoPosterCard(
                        item = item,
                        onClick = { onPlayOmniVideo(item, hongguoFavorites) },
                        onFocused = { onCoverFocused(it.cover) },
                        modifier = Modifier.width(126.dp),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicText("觀看紀錄 (${watchHistory.size})", style = GlassType.Headline)
                GlassBadge(
                    text = if (historySynced) "帳號同步" else "本地紀錄",
                    bgColor = if (historySynced) GlassPalette.Accent.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.14f),
                    textColor = if (historySynced) Color.White else GlassPalette.SecondaryLabel,
                )
            }
            if (watchHistory.isNotEmpty()) {
                GlassPillButton(
                    text = "清空歷史",
                    onClick = {
                        OmniHistoryStore.clearWatch(context, platformId)
                        watchHistory = emptyList()
                        if (historySynced) {
                            scope.launch { runCatching { client.deleteHubHistory(platformId) } }
                        }
                    },
                )
            }
        }

        if (watchHistory.isEmpty()) {
            CenteredStatusText("尚無 $platformLabel 觀看紀錄")
        } else if (platformId == "hongguo") {
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(watchHistory, key = { idx, item -> "hist_${item.stableKey()}_$idx" }) { _, item ->
                    HongguoPosterCard(
                        item = item,
                        onClick = { onPlayOmniVideo(item, watchHistory) },
                        onFocused = { onCoverFocused(it.cover) },
                    )
                }
            }
        } else {
            val cards = remember(watchHistory) { watchHistory.map { it.toVideoCard() } }
            VideoGridBody(
                items = cards,
                loading = false,
                errorMsg = null,
                emptyText = "尚無觀看紀錄",
                onRetry = {},
                onLoadMore = {},
                onPlayVideo = { card ->
                    val target = watchHistory.firstOrNull { it.stableKey() == card.bvid } ?: return@VideoGridBody
                    onPlayOmniVideo(target, watchHistory)
                },
                onCoverFocused = onCoverFocused,
            )
        }
    }
}
