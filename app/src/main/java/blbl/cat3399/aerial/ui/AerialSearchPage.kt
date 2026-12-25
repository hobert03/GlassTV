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
fun SearchPage(
    onPlayVideo: (VideoCard) -> Unit,
    onPlayEpisode: (seasonId: Long, ep: BangumiEpisode, seasonTitle: String, startPosSec: Int) -> Unit,
    onPlayLive: (LiveRoomCard) -> Unit,
    onCoverFocused: (String?) -> Unit,
    omniMode: String? = null,
    omniReady: Boolean = false,
    onPlayOmniVideo: (OmniMediaItem, List<OmniMediaItem>) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val omniClient = remember(context) { OmniCoreClient(context) }
    var omniResults by remember(omniMode) { mutableStateOf<List<OmniMediaItem>>(emptyList()) }
    var omniNextCursor by remember(omniMode) { mutableStateOf("") }
    val gridCols = rememberResponsiveColumns(tvDefault = 4)
    val pgcCols = rememberResponsiveColumns(tvDefault = 5)
    var query by remember { mutableStateOf("") }
    var searchTab by remember { mutableIntStateOf(0) } // 0=影片 1=番劇 2=直播 3=UP主
    var hotWords by remember { mutableStateOf<List<String>>(emptyList()) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var results by remember { mutableStateOf<List<VideoCard>>(emptyList()) }
    var bangumiResults by remember { mutableStateOf<List<BangumiSeason>>(emptyList()) }
    var liveResults by remember { mutableStateOf<List<LiveRoomCard>>(emptyList()) }
    var userResults by remember { mutableStateOf<List<Following>>(emptyList()) }
    var selectedBangumi by remember { mutableStateOf<BangumiSeasonDetail?>(null) }
    var selectedUser by remember { mutableStateOf<Following?>(null) }
    var selectedUserVideos by remember { mutableStateOf<List<VideoCard>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var activeQuery by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        runCatching { BiliApi.searchHot(limit = 12) }.onSuccess { hotWords = it }
    }

    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.length in 1..24 && trimmed != activeQuery) {
            kotlinx.coroutines.delay(260L)
            runCatching { BiliApi.searchSuggest(trimmed) }
                .onSuccess { suggestions = it.take(8) }
        } else {
            suggestions = emptyList()
        }
    }

    fun executeSearch(kw: String, reset: Boolean, tabOverride: Int = searchTab) {
        val clean = kw.trim()
        if (clean.isEmpty()) return

        // Direct BV / AV quick jump!
        val bvMatch = Regex("(?i)\\b(BV1[0-9A-Za-z]{9})\\b").find(clean)
        if (reset && bvMatch != null) {
            val bv = bvMatch.groupValues[1]
            onPlayVideo(VideoCard(bvid = bv, cid = null, title = bv, coverUrl = "", durationSec = 0, ownerName = "", ownerFace = null, view = null, danmaku = null, pubDate = null, pubDateText = null))
            return
        }
        val avMatch = Regex("(?i)^av(\\d+)$").find(clean)
        if (reset && avMatch != null) {
            val aidVal = avMatch.groupValues[1].toLongOrNull() ?: 0L
            if (aidVal > 0L) {
                onPlayVideo(VideoCard(bvid = "", cid = null, aid = aidVal, title = "av$aidVal", coverUrl = "", durationSec = 0, ownerName = "", ownerFace = null, view = null, danmaku = null, pubDate = null, pubDateText = null))
                return
            }
        }

        val targetPage = if (reset) 1 else page + 1
        activeQuery = clean
        query = clean
        suggestions = emptyList()
        if (reset) {
            loading = true
            errorMsg = null
        }
        scope.launch {
            runCatching {
                if (omniMode != null) {
                    if (!omniReady) throw IllegalStateException("聚合核心尚未就緒")
                    val cursor = if (reset) "" else omniNextCursor
                    val (fetched, next) = omniClient.search(omniMode, clean, cursor)
                    omniResults = if (reset) fetched else (omniResults + fetched).distinctBy { it.stableKey() }
                    omniNextCursor = next
                    results = omniResults.map { it.toVideoCard() }
                    if (reset && fetched.isNotEmpty()) onCoverFocused(fetched.first().cover)
                } else {
                    when (tabOverride) {
                        0 -> {
                            val res = BiliApi.searchVideo(keyword = clean, page = targetPage)
                            results = if (reset) res.items else (results + res.items).distinctBy { it.stableKey() }
                            if (reset && res.items.isNotEmpty()) onCoverFocused(res.items.first().coverUrl)
                        }
                        1 -> {
                            val res = BiliApi.searchMediaBangumi(keyword = clean, page = targetPage)
                            bangumiResults = if (reset) res.items else (bangumiResults + res.items).distinctBy { it.seasonId }
                            if (reset && res.items.isNotEmpty()) onCoverFocused(res.items.first().coverUrl)
                        }
                        2 -> {
                            val res = BiliApi.searchLiveRoom(keyword = clean, page = targetPage)
                            liveResults = if (reset) res.items else (liveResults + res.items).distinctBy { it.roomId }
                            if (reset && res.items.isNotEmpty()) onCoverFocused(res.items.first().coverUrl)
                        }
                        else -> {
                            val res = BiliApi.searchUser(keyword = clean, page = targetPage)
                            userResults = if (reset) res.items else (userResults + res.items).distinctBy { it.mid }
                        }
                    }
                }
            }.onSuccess {
                page = targetPage
            }.onFailure { err ->
                if (reset) errorMsg = err.message ?: "搜尋失敗"
            }
            loading = false
        }
    }

    val searchOverlayOpen = selectedBangumi != null || selectedUser != null
    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .focusProperties {
                    canFocus = false
                    onEnter = { if (searchOverlayOpen) cancelFocusChange() }
                }
                .focusGroup(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 108.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .liquidGlassSurface(corner = 999.dp, fillColor = GlassPalette.Glass)
                        .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        BasicText("輸入關鍵字、BV / av 號直接跳轉播放...", style = GlassType.Body.copy(color = GlassPalette.TertiaryLabel))
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = GlassType.Body.copy(color = GlassPalette.Label),
                        cursorBrush = SolidColor(GlassPalette.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { executeSearch(query, reset = true) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                GlassPillButton(
                    text = "搜尋",
                    accentColor = GlassPalette.Accent,
                    selected = true,
                    leadingIcon = { tint -> GlassGlyph(GlassIcon.Search, tint, size = 15.dp) },
                    onClick = { executeSearch(query, reset = true) },
                )
                GlassPillButton(
                    text = "杜比測試",
                    accentColor = GlassPalette.DolbyGold,
                    selected = activeQuery == "杜比全景声",
                    leadingIcon = { tint -> GlassGlyph(GlassIcon.Dolby, tint, size = 15.dp) },
                    onClick = {
                        searchTab = 0
                        executeSearch("杜比全景声", reset = true, tabOverride = 0)
                    },
                )
            }

            // Multi-category search tabs
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 108.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassSegmentedBar {
                    listOf("影片", "番劇", "直播", "UP 主").forEachIndexed { idx, label ->
                        GlassPillButton(
                            text = label,
                            selected = searchTab == idx,
                            onClick = {
                                if (searchTab != idx) {
                                    searchTab = idx
                                    if (activeQuery.isNotBlank()) executeSearch(activeQuery, reset = true, tabOverride = idx)
                                }
                            },
                        )
                    }
                }
            }

            val chipWords = if (suggestions.isNotEmpty()) suggestions else hotWords
            if (chipWords.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(start = 108.dp, bottom = 12.dp),
                ) {
                    items(chipWords) { word ->
                        GlassPillButton(
                            text = word,
                            selected = activeQuery == word,
                            onClick = { executeSearch(word, reset = true) },
                        )
                    }
                }
            }

            if (activeQuery.isEmpty()) {
                CenteredStatusText("選擇熱搜詞、輸入關鍵字或直接貼入 BV 號即可播放")
            } else {
                when (searchTab) {
                    0 -> if (omniMode == "hongguo") {
                        when {
                            loading && omniResults.isEmpty() -> CenteredStatusText("正在搜尋...")
                            errorMsg != null && omniResults.isEmpty() -> EmptyGlassPrompt(errorMsg ?: "搜尋失敗", "重試") { executeSearch(activeQuery, reset = true) }
                            omniResults.isEmpty() -> CenteredStatusText("找不到「$activeQuery」相關短劇")
                            else -> {
                                LazyVerticalGrid(
                                    columns = GridCells.Fixed(6),
                                    contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp, start = 108.dp, end = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    modifier = Modifier.fillMaxSize(),
                                ) {
                                    itemsIndexed(omniResults, key = { idx, item -> "${item.stableKey()}_$idx" }) { index, item ->
                                        if (index >= omniResults.size - 8) {
                                            LaunchedEffect(omniResults.size) { executeSearch(activeQuery, reset = false) }
                                        }
                                        HongguoPosterCard(
                                            item = item,
                                            onClick = { onPlayOmniVideo(item, omniResults) },
                                            onFocused = { onCoverFocused(it.cover) },
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        VideoGridBody(
                        items = results,
                        loading = loading,
                        errorMsg = errorMsg,
                        emptyText = "找不到「$activeQuery」相關影片",
                        onRetry = { executeSearch(activeQuery, reset = true) },
                        onLoadMore = { executeSearch(activeQuery, reset = false) },
                        onPlayVideo = { card ->
                            if (omniMode != null) {
                                val target = omniResults.firstOrNull { it.stableKey() == card.bvid } ?: return@VideoGridBody
                                onPlayOmniVideo(target, omniResults)
                            } else {
                                onPlayVideo(card)
                            }
                        },
                        onCoverFocused = onCoverFocused,
                    )
                    }
                    1 -> when {
                        loading && bangumiResults.isEmpty() -> CenteredStatusText("正在搜尋番劇...")
                        bangumiResults.isEmpty() -> CenteredStatusText("找不到「$activeQuery」相關番劇")
                        else -> LazyVerticalGrid(
                            columns = GridCells.Fixed(pgcCols),
                            contentPadding = PaddingValues(start = 108.dp, top = 4.dp, end = 4.dp, bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(bangumiResults, key = { idx, s -> "s_pgc_${s.seasonId}_$idx" }) { _, season ->
                                GlassBangumiCard(
                                    season = season,
                                    onFocused = onCoverFocused,
                                    onClick = {
                                        scope.launch {
                                            runCatching { BiliApi.bangumiSeasonDetail(season.seasonId) }
                                                .onSuccess { selectedBangumi = it }
                                        }
                                    },
                                )
                            }
                        }
                    }
                    2 -> when {
                        loading && liveResults.isEmpty() -> CenteredStatusText("正在搜尋直播間...")
                        liveResults.isEmpty() -> CenteredStatusText("找不到「$activeQuery」相關直播")
                        else -> LazyVerticalGrid(
                            columns = GridCells.Fixed(gridCols),
                            contentPadding = PaddingValues(start = 108.dp, top = 4.dp, end = 4.dp, bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(liveResults, key = { idx, r -> "s_live_${r.roomId}_$idx" }) { _, room ->
                                GlassLiveCard(room = room, onClick = { onPlayLive(room) }, onFocused = onCoverFocused)
                            }
                        }
                    }
                    else -> when {
                        loading && userResults.isEmpty() -> CenteredStatusText("正在搜尋 UP 主...")
                        userResults.isEmpty() -> CenteredStatusText("找不到「$activeQuery」相關 UP 主")
                        else -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(start = 108.dp, bottom = 28.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(userResults, key = { it.mid }) { up ->
                                GlassPillButton(
                                    text = up.name,
                                    trailingText = up.sign?.take(36),
                                    leadingIcon = { _ ->
                                        if (!up.avatarUrl.isNullOrBlank()) {
                                            BiliAsyncImage(
                                                url = up.avatarUrl,
                                                resizeSuffix = "@64w_64h_1c.webp",
                                                modifier = Modifier.size(28.dp).clip(CircleShape),
                                            )
                                        } else {
                                            GlassGlyph(GlassIcon.Person, GlassPalette.Label, size = 18.dp)
                                        }
                                    },
                                    onClick = {
                                        selectedUser = up
                                        selectedUserVideos = emptyList()
                                        scope.launch {
                                            runCatching { BiliApi.dynamicSpaceVideo(hostMid = up.mid, offset = null) }
                                                .onSuccess { selectedUserVideos = it.items }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Slide-over Bangumi episode picker from search (isolated Dialog + focus trap)
        selectedBangumi?.let { detail ->
            Dialog(
                onDismissRequest = { selectedBangumi = null },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                val closeFocus = remember { FocusRequester() }
                val firstEpFocus = remember { FocusRequester() }
                val hasEps = detail.episodes.isNotEmpty()
                LaunchedEffect(detail.seasonId, hasEps) {
                    withFrameNanos { }
                    withFrameNanos { }
                    val ok = runCatching {
                        if (hasEps) firstEpFocus.requestFocus() else closeFocus.requestFocus()
                        true
                    }.getOrDefault(false)
                    if (!ok) {
                        kotlinx.coroutines.delay(32L)
                        runCatching { if (hasEps) firstEpFocus.requestFocus() else closeFocus.requestFocus() }
                    }
                }
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0x99000000)),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    GlassSurface(
                        corner = 24.dp,
                        fillColor = GlassPalette.GlassDeep,
                        modifier = Modifier.fillMaxHeight().width(440.dp).padding(16.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                BasicText(detail.title, style = GlassType.Title, maxLines = 2, modifier = Modifier.weight(1f))
                                Spacer(Modifier.width(10.dp))
                                GlassPillButton(
                                    text = "關閉",
                                    onClick = { selectedBangumi = null },
                                    modifier = Modifier
                                        .focusRequester(closeFocus)
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            left = FocusRequester.Cancel
                                            right = FocusRequester.Cancel
                                            down = if (hasEps) firstEpFocus else FocusRequester.Cancel
                                        },
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.tvFocusGroup(TvFocusBoundary.All),
                            ) {
                                itemsIndexed(detail.episodes, key = { _, ep -> ep.epId }) { idx, ep ->
                                    GlassPillButton(
                                        text = "${ep.title}${if (ep.longTitle.isNotBlank()) " · ${ep.longTitle}" else ""}",
                                        trailingText = ep.badge,
                                        accentColor = GlassPalette.BiliPink,
                                        onClick = {
                                            selectedBangumi = null
                                            onPlayEpisode(detail.seasonId, ep, detail.title, 0)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (idx == 0) Modifier.focusRequester(firstEpFocus) else Modifier)
                                            .focusProperties {
                                                left = FocusRequester.Cancel
                                                right = FocusRequester.Cancel
                                                if (idx == 0) up = closeFocus
                                                if (idx == detail.episodes.lastIndex) down = FocusRequester.Cancel
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Slide-over UP Space video picker from search (isolated Dialog + focus trap)
        selectedUser?.let { up ->
            Dialog(
                onDismissRequest = { selectedUser = null },
                properties = DialogProperties(usePlatformDefaultWidth = false),
            ) {
                val closeFocus = remember { FocusRequester() }
                val firstVidFocus = remember { FocusRequester() }
                val hasVids = selectedUserVideos.isNotEmpty()
                LaunchedEffect(up.mid, hasVids) {
                    kotlinx.coroutines.delay(60L)
                    runCatching { if (hasVids) firstVidFocus.requestFocus() else closeFocus.requestFocus() }
                }
                Box(
                    modifier = Modifier.fillMaxSize().background(Color(0x99000000)),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    GlassSurface(
                        corner = 24.dp,
                        fillColor = GlassPalette.GlassDeep,
                        modifier = Modifier.fillMaxHeight().width(480.dp).padding(16.dp),
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                BasicText("${up.name} · 投稿影片", style = GlassType.Title, maxLines = 1, modifier = Modifier.weight(1f))
                                GlassPillButton(
                                    text = "關閉",
                                    onClick = { selectedUser = null },
                                    modifier = Modifier
                                        .focusRequester(closeFocus)
                                        .focusProperties {
                                            this.up = FocusRequester.Cancel
                                            left = FocusRequester.Cancel
                                            right = FocusRequester.Cancel
                                            down = if (hasVids) firstVidFocus else FocusRequester.Cancel
                                        },
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            if (!hasVids) {
                                CenteredStatusText("正在載入 UP 主影片...")
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    itemsIndexed(selectedUserVideos, key = { _, card -> card.stableKey() }) { idx, card ->
                                        GlassPillButton(
                                            text = card.title,
                                            trailingText = formatDurationSec(card.durationSec),
                                            onClick = {
                                                selectedUser = null
                                                onPlayVideo(card)
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .then(if (idx == 0) Modifier.focusRequester(firstVidFocus) else Modifier)
                                                .focusProperties {
                                                    left = FocusRequester.Cancel
                                                    right = FocusRequester.Cancel
                                                    if (idx == 0) this.up = closeFocus
                                                    if (idx == selectedUserVideos.lastIndex) down = FocusRequester.Cancel
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}


@Composable
fun OmniSearchPage(
    platformId: String,
    platformLabel: String,
    omniReady: Boolean,
    onPlayOmniVideo: (OmniMediaItem, List<OmniMediaItem>) -> Unit,
    onCoverFocused: (String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember(context) { OmniCoreClient(context) }
    var query by remember(platformId) { mutableStateOf("") }
    var activeQuery by remember(platformId) { mutableStateOf("") }
    var history by remember(platformId) { mutableStateOf(OmniHistoryStore.listSearch(context, platformId)) }
    var results by remember(platformId) { mutableStateOf<List<OmniMediaItem>>(emptyList()) }
    var nextCursor by remember(platformId) { mutableStateOf("") }
    var loading by remember(platformId) { mutableStateOf(false) }
    var errorMsg by remember(platformId) { mutableStateOf<String?>(null) }

    fun runSearch(keyword: String, reset: Boolean) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        if (!reset && (loading || nextCursor.isBlank())) return
        query = clean
        activeQuery = clean
        if (reset) {
            loading = true
            errorMsg = null
            results = emptyList()
            nextCursor = ""
            OmniHistoryStore.recordSearch(context, platformId, clean)
            history = OmniHistoryStore.listSearch(context, platformId)
        }
        scope.launch {
            runCatching {
                if (platformId == "youtube" && !omniReady) {
                    val cfg = withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
                    if (cfg == null || cfg.error.isNotBlank()) {
                        throw IllegalStateException(cfg?.error ?: "聚合核心尚未就緒")
                    }
                }
                client.search(platformId, clean, if (reset) "" else nextCursor)
            }.onSuccess { (fetched, next) ->
                results = if (reset) fetched else (results + fetched).distinctBy { it.stableKey() }
                nextCursor = next
                if (reset && fetched.isNotEmpty()) onCoverFocused(fetched.first().cover)
            }.onFailure { err ->
                if (reset) errorMsg = err.message ?: "搜尋失敗"
            }
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 108.dp, top = 4.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .liquidGlassSurface(corner = 999.dp, fillColor = GlassPalette.Glass)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    BasicText("搜尋 $platformLabel...", style = GlassType.Body.copy(color = GlassPalette.TertiaryLabel))
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = GlassType.Body.copy(color = GlassPalette.Label),
                    cursorBrush = SolidColor(GlassPalette.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { runSearch(query, reset = true) }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            GlassPillButton(
                text = "搜尋",
                selected = true,
                accentColor = GlassPalette.Accent,
                onClick = { runSearch(query, reset = true) },
            )
        }

        if (activeQuery.isEmpty()) {
            if (history.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText("$platformLabel 搜尋紀錄", style = GlassType.Headline)
                    GlassPillButton(
                        text = "清空",
                        onClick = {
                            OmniHistoryStore.clearSearch(context, platformId)
                            history = emptyList()
                        },
                    )
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(history) { kw ->
                        OmniTvFocusCapsule(
                            text = kw,
                            selected = false,
                            onClick = { runSearch(kw, reset = true) },
                        )
                    }
                }
            } else {
                CenteredStatusText("輸入關鍵字搜尋 $platformLabel 內容")
            }
        } else if (loading && results.isEmpty()) {
            CenteredStatusText("正在搜尋 $platformLabel...")
        } else if (errorMsg != null && results.isEmpty()) {
            EmptyGlassPrompt(errorMsg ?: "搜尋失敗", "重試") { runSearch(activeQuery, reset = true) }
        } else if (results.isEmpty()) {
            CenteredStatusText("找不到「$activeQuery」相關內容")
        } else if (platformId == "hongguo") {
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                contentPadding = PaddingValues(top = 6.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                itemsIndexed(results, key = { idx, item -> "${item.stableKey()}_$idx" }) { index, item ->
                    if (index >= results.size - 8) {
                        LaunchedEffect(results.size) { runSearch(activeQuery, reset = false) }
                    }
                    HongguoPosterCard(
                        item = item,
                        onClick = { onPlayOmniVideo(item, results) },
                        onFocused = { onCoverFocused(it.cover) },
                    )
                }
            }
        } else {
            val cards = remember(results) { results.map { it.toVideoCard() } }
            VideoGridBody(
                items = cards,
                loading = loading,
                errorMsg = errorMsg,
                emptyText = "找不到「$activeQuery」相關內容",
                onRetry = { runSearch(activeQuery, reset = true) },
                onLoadMore = { runSearch(activeQuery, reset = false) },
                onPlayVideo = { card ->
                    val target = results.firstOrNull { it.stableKey() == card.bvid } ?: return@VideoGridBody
                    onPlayOmniVideo(target, results)
                },
                onCoverFocused = onCoverFocused,
            )
        }
    }
}

