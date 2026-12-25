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


private data class HomeCategory(val label: String, val rid: Int?)

private val HOME_CATEGORIES = listOf(
    HomeCategory("推薦", null),
    HomeCategory("熱門", -1),
    HomeCategory("音樂", 3),
    HomeCategory("動畫", 1),
    HomeCategory("科技", 188),
    HomeCategory("電影", 23),
    HomeCategory("紀錄片", 177),
)


@Composable
fun HomeFeedPage(
    onPlayVideo: (VideoCard) -> Unit,
    onCoverFocused: (String?) -> Unit,
    activePlatformId: String = "bili",
    omniPlatforms: List<Pair<String, String>> = emptyList(),
    onPlatformChanged: (String) -> Unit = {},
    omniReady: Boolean = false,
    omniStarting: Boolean = false,
    omniError: String? = null,
    onRetryOmni: () -> Unit = {},
    onPlayOmniVideo: (OmniMediaItem, List<OmniMediaItem>) -> Unit = { _, _ -> },
    onOpenPlatformPicker: (() -> Unit)? = null,
    onOpenOmniLogin: ((String, String) -> Unit)? = null,
    omniAuthLabel: String = "登入 / 帳號",
) {
    val hgFirstRowFocus = remember { FocusRequester() }
    val hgTopBarFocus = remember { FocusRequester() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val isBili = activePlatformId == "bili"

    // Bilibili native state (100% preserved)
    var catIndex by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf<List<VideoCard>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var loadJob by remember { mutableStateOf<Job?>(null) }

    // Omni external platform state (YouTube / Douyin / Hongguo)
    val omniClient = remember(context) { OmniCoreClient(context) }
    var omniChannels by remember(activePlatformId) { mutableStateOf<List<OmniChannel>>(emptyList()) }
    var omniCatIndex by remember(activePlatformId) { mutableIntStateOf(0) }
    var omniItems by remember(activePlatformId) { mutableStateOf<List<OmniMediaItem>>(emptyList()) }
    var omniNextCursor by remember(activePlatformId) { mutableStateOf("") }
    var omniLoading by remember(activePlatformId) { mutableStateOf(false) }
    var omniLoadingMore by remember(activePlatformId) { mutableStateOf(false) }
    var omniFeedError by remember(activePlatformId) { mutableStateOf<String?>(null) }
    var omniJob by remember { mutableStateOf<Job?>(null) }

    fun load(reset: Boolean, targetCatIndex: Int = catIndex) {
        val cat = HOME_CATEGORIES[targetCatIndex]
        val targetPage = if (reset) 1 else page + 1
        if (reset) {
            loadJob?.cancel()
            items = emptyList()
            loading = true
            loadingMore = false
            errorMsg = null
            page = 1
        } else {
            if (loadingMore || loading) return
            loadingMore = true
        }
        loadJob = scope.launch {
            try {
                val fetched = when (cat.rid) {
                    null -> BiliApi.recommend(freshIdx = targetPage, ps = 20, fetchRow = targetPage)
                    -1 -> BiliApi.popular(pn = targetPage, ps = 20)
                    else -> BiliApi.regionLatest(rid = cat.rid, pn = targetPage, ps = 20)
                }
                if (targetCatIndex != catIndex) return@launch
                val merged = if (reset) fetched else (items + fetched).distinctBy { it.stableKey() }
                items = merged
                page = targetPage
                errorMsg = null
                if (reset) {
                    gridState.scrollToItem(0)
                    if (fetched.isNotEmpty()) onCoverFocused(fetched.first().coverUrl)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                if (targetCatIndex != catIndex) return@launch
                if (reset) {
                    items = emptyList()
                    errorMsg = err.message ?: "載入失敗"
                }
            } finally {
                if (targetCatIndex == catIndex) {
                    loading = false
                    loadingMore = false
                }
            }
        }
    }

    fun loadOmni(reset: Boolean, targetCatIdx: Int = omniCatIndex) {
        if (isBili || !omniReady) return
        val channelId = omniChannels.getOrNull(targetCatIdx)?.id.orEmpty()
        val cursor = if (reset) "" else omniNextCursor
        if (!reset && (omniLoadingMore || omniLoading || cursor.isBlank())) return
        if (reset) {
            omniJob?.cancel()
            omniItems = emptyList()
            omniNextCursor = ""
            omniLoading = true
            omniLoadingMore = false
            omniFeedError = null
        } else {
            omniLoadingMore = true
        }
        val modeSnapshot = activePlatformId
        omniJob = scope.launch {
            try {
                val (fetched, next) = omniClient.getFeed(modeSnapshot, channelId, cursor)
                if (activePlatformId != modeSnapshot || targetCatIdx != omniCatIndex) return@launch
                val merged = if (reset) fetched else (omniItems + fetched)
                omniItems = if (modeSnapshot == "youtube") dedupOmniItems(merged) else merged.distinctBy { it.stableKey() }
                omniNextCursor = next
                omniFeedError = null
                if (reset) {
                    gridState.scrollToItem(0)
                    if (fetched.isNotEmpty()) onCoverFocused(fetched.first().cover)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (err: Throwable) {
                if (activePlatformId != modeSnapshot || targetCatIdx != omniCatIndex) return@launch
                if (reset) {
                    omniItems = emptyList()
                    omniFeedError = err.message ?: "載入失敗"
                }
            } finally {
                if (activePlatformId == modeSnapshot && targetCatIdx == omniCatIndex) {
                    omniLoading = false
                    omniLoadingMore = false
                }
            }
        }
    }

    LaunchedEffect(isBili, catIndex) {
        if (isBili) load(reset = true, targetCatIndex = catIndex)
    }

    var lastOmniLoadKey by remember(activePlatformId) { mutableStateOf("") }

    val activeLangTag = AerialPrefs.getAppLanguage(context)
    LaunchedEffect(activePlatformId, omniReady, activeLangTag) {
        if (isBili || !omniReady) return@LaunchedEffect
        omniCatIndex = 0
        lastOmniLoadKey = "${activePlatformId}:0"
        if (activePlatformId == "hongguo") {
            // Launch initial feed concurrently with channel list fetch so Hongguo Hero/Top10 paints without serial blocking.
            loadOmni(reset = true, targetCatIdx = 0)
            val rawChs = runCatching { omniClient.getChannels(activePlatformId) }.getOrDefault(emptyList())
            omniChannels = rawChs.filterNot { it.id == "track" }
        } else {
            val rawChs = runCatching { omniClient.getChannels(activePlatformId) }.getOrDefault(emptyList())
            val chs = when (activePlatformId) {
                "youtube" -> rawChs.filterNot { it.id == "library" }
                else -> rawChs
            }
            omniChannels = chs
            loadOmni(reset = true, targetCatIdx = 0)
        }
    }

    LaunchedEffect(activePlatformId, omniCatIndex, omniReady) {
        if (isBili || !omniReady || omniChannels.isEmpty()) return@LaunchedEffect
        val key = "${activePlatformId}:$omniCatIndex"
        if (key == lastOmniLoadKey) return@LaunchedEffect
        lastOmniLoadKey = key
        loadOmni(reset = true, targetCatIdx = omniCatIndex)
    }

    val topBarPadding = 64.dp
    val displayCards = if (isBili) items else remember(omniItems) { omniItems.map { it.toVideoCard() } }
    val omniCardMap = if (isBili) emptyMap() else remember(omniItems) { omniItems.associateBy { it.stableKey() } }

    BiliGlassBackdropHost(
        modifier = Modifier.fillMaxSize(),
        backdrop = {
            when {
                !isBili && omniStarting -> CenteredStatusText("正在啟動聚合核心...")
                !isBili && omniError != null -> EmptyGlassPrompt(omniError, "重試", onRetryOmni)
                activePlatformId == "hongguo" -> {
                    HongguoTheaterHomeFeed(
                        items = omniItems,
                        loading = omniLoading,
                        errorMsg = omniFeedError,
                        onRetry = { loadOmni(reset = true, targetCatIdx = omniCatIndex) },
                        onLoadMore = { loadOmni(reset = false, targetCatIdx = omniCatIndex) },
                        onPlayItem = onPlayOmniVideo,
                        topPadding = topBarPadding,
                        firstRowFocusRequester = hgFirstRowFocus,
                        topBarFocusRequester = hgTopBarFocus,
                    )
                }
                else -> {
                    val emptyLabel = if (isBili) {
                        "暫無${HOME_CATEGORIES[catIndex].label}影片"
                    } else {
                        "暫無內容"
                    }
                    VideoGridBody(
                        items = displayCards,
                        loading = if (isBili) loading else omniLoading,
                        errorMsg = if (isBili) errorMsg else omniFeedError,
                        emptyText = emptyLabel,
                        onRetry = {
                            if (isBili) load(reset = true, targetCatIndex = catIndex)
                            else loadOmni(reset = true, targetCatIdx = omniCatIndex)
                        },
                        onLoadMore = {
                            if (isBili) load(reset = false, targetCatIndex = catIndex)
                            else loadOmni(reset = false, targetCatIdx = omniCatIndex)
                        },
                        onPlayVideo = { card ->
                            if (isBili) {
                                onPlayVideo(card)
                            } else {
                                val target = omniCardMap[card.bvid] ?: return@VideoGridBody
                                onPlayOmniVideo(target, omniItems)
                            }
                        },
                        onCoverFocused = onCoverFocused,
                        topPadding = topBarPadding,
                        gridState = gridState,
                    )
                }
            }
        },
        overlay = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopStart)
                    .padding(start = 108.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Only rendered when locked in OMNI_CORE mode (emptyList in BILI_ONLY)
                // tvOS capsule rule: D-pad focus ONLY highlights; press OK to confirm switch.
                if (omniPlatforms.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.focusProperties {
                                if (activePlatformId == "hongguo" && omniItems.isNotEmpty()) {
                                    down = hgFirstRowFocus
                                }
                            },
                        ) {
                            omniPlatforms.forEach { (id, label) ->
                                OmniTvFocusCapsule(
                                    text = label,
                                    selected = activePlatformId == id,
                                    onClick = { onPlatformChanged(id) },
                                    modifier = if (id == activePlatformId) Modifier.focusRequester(hgTopBarFocus) else Modifier,
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (!isBili && onOpenOmniLogin != null) {
                                val curLabel = omniPlatforms.firstOrNull { it.first == activePlatformId }?.second ?: activePlatformId
                                OmniTvFocusCapsule(
                                    text = omniAuthLabel,
                                    selected = false,
                                    onClick = { onOpenOmniLogin(activePlatformId, curLabel) },
                                )
                            }
                            if (onOpenPlatformPicker != null) {
                                OmniTvFocusCapsule(
                                    text = "切換平台",
                                    selected = false,
                                    onClick = onOpenPlatformPicker,
                                )
                            }
                        }
                    }
                }
                // Floating Liquid Glass top segmented capsule bar over scrolling video grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val tabLabels = if (isBili) {
                        HOME_CATEGORIES.map { it.label }
                    } else {
                        omniChannels.map { it.name }.ifEmpty { listOf("推薦") }
                    }
                    val activeIdx = if (isBili) catIndex else omniCatIndex.coerceIn(0, tabLabels.lastIndex)
                    BiliGlassBackdropBox(
                        corner = 999.dp,
                        blurRadius = 24.dp,
                        shadowElevation = 6.dp,
                    ) {
                        val visualCfg = LocalBiliGlassVisualConfig.current
                        val isGapps = visualCfg.effectiveTier == RenderEffectTier.PRESET_ANIM
                        val tabBounds = remember(activePlatformId, tabLabels.size) { mutableStateMapOf<Int, Pair<Float, Float>>() }
                        val targetPair = tabBounds[activeIdx]
                        val animX by animateFloatAsState(
                            targetValue = targetPair?.first ?: 0f,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                            label = "pillX",
                        )
                        val animW by animateFloatAsState(
                            targetValue = targetPair?.second ?: 0f,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                            label = "pillW",
                        )
                        val moveDelta = if (targetPair != null) abs(targetPair.first - animX) else 0f
                        val stretchFactor = if (isGapps) 0f else (moveDelta / 120f).coerceIn(0f, 1f)
                        val density = androidx.compose.ui.platform.LocalDensity.current

                        Box(modifier = Modifier.padding(4.dp)) {
                            if (targetPair != null && animW > 1f) {
                                Box(
                                    modifier = Modifier
                                        .offset { IntOffset(animX.roundToInt(), 0) }
                                        .width(with(density) { animW.toDp() })
                                        .height(34.dp)
                                        .graphicsLayer {
                                            scaleX = 1f + 0.06f * stretchFactor
                                            scaleY = 1f - 0.04f * stretchFactor
                                        }
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(
                                            if (isGapps) visualCfg.m3Tonal.pillActiveContainer
                                            else visualCfg.m3Tonal.accent.copy(alpha = if (visualCfg.isDark) 0.28f else 0.20f),
                                        ),
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                tabLabels.forEachIndexed { idx, label ->
                                    Box(
                                        modifier = Modifier.onGloballyPositioned { coords ->
                                            tabBounds[idx] = coords.positionInParent().x to coords.size.width.toFloat()
                                        },
                                    ) {
                                        LightweightCapsuleTab(
                                            text = label,
                                            selected = idx == activeIdx,
                                            onClick = {
                                                if (isBili) {
                                                    if (catIndex != idx) catIndex = idx
                                                    else load(reset = true, targetCatIndex = idx)
                                                } else {
                                                    if (omniCatIndex != idx) omniCatIndex = idx
                                                    else loadOmni(reset = true, targetCatIdx = idx)
                                                }
                                            },
                                            modifier = Modifier
                                                .then(
                                                    if (activePlatformId == "hongguo" && idx == activeIdx) {
                                                        Modifier.focusRequester(hgTopBarFocus)
                                                    } else {
                                                        Modifier
                                                    },
                                                )
                                                .focusProperties {
                                                    if (activePlatformId == "hongguo" && omniItems.isNotEmpty()) {
                                                        down = hgFirstRowFocus
                                                    }
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    GlassIconButton(
                        onClick = {
                            if (isBili) load(reset = true, targetCatIndex = catIndex)
                            else loadOmni(reset = true, targetCatIdx = omniCatIndex)
                        },
                        size = 42.dp,
                    ) { tint ->
                        GlassGlyph(GlassIcon.Refresh, tint, size = 18.dp)
                    }
                }
            }
        },
    )
}

@Composable
fun DynamicFeedPage(
    account: AccountSummary,
    onPlayVideo: (VideoCard) -> Unit,
    onCoverFocused: (String?) -> Unit,
    onOpenLogin: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<VideoCard>>(emptyList()) }
    var followings by remember { mutableStateOf<List<Following>>(emptyList()) }
    var recentUpMids by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selectedUpMid by remember { mutableStateOf<Long?>(null) } // null = 全部動態
    var nextOffset by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val loggedIn = BiliClient.cookies.hasSessData()

    fun loadFollowings() {
        if (!loggedIn || account.mid <= 0L) return
        scope.launch {
            val recent = runCatching { BiliApi.dynamicRecentUpdateUpMids() }.getOrDefault(emptySet())
            recentUpMids = recent
            runCatching { BiliApi.followings(vmid = account.mid, pn = 1, ps = 50) }
                .onSuccess { list ->
                    // Put UPs with fresh updates at the front of the filter bar
                    followings = list.sortedByDescending { if (it.mid in recent) 1 else 0 }
                }
        }
    }

    fun load(reset: Boolean, targetMid: Long? = selectedUpMid) {
        if (!loggedIn) return
        if (reset) {
            loading = true
            errorMsg = null
            if (targetMid != null && targetMid in recentUpMids) {
                recentUpMids = recentUpMids - targetMid
                scope.launch { runCatching { BiliApi.consumeDynamicRecentUpdate(targetMid) } }
            }
        } else {
            if (loadingMore || loading || nextOffset.isNullOrBlank()) return
            loadingMore = true
        }
        scope.launch {
            runCatching {
                if (targetMid == null) {
                    BiliApi.dynamicAllVideo(offset = if (reset) null else nextOffset)
                } else {
                    BiliApi.dynamicSpaceVideo(hostMid = targetMid, offset = if (reset) null else nextOffset)
                }
            }.onSuccess { res ->
                items = if (reset) res.items else (items + res.items).distinctBy { it.stableKey() }
                nextOffset = res.nextOffset
                if (reset && res.items.isNotEmpty()) onCoverFocused(res.items.first().coverUrl)
            }.onFailure { err ->
                if (reset) errorMsg = err.message ?: "動態載入失敗"
            }
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(loggedIn, account.mid) {
        if (loggedIn) {
            loadFollowings()
        }
    }

    LaunchedEffect(loggedIn, selectedUpMid) {
        if (loggedIn) load(reset = true, targetMid = selectedUpMid)
    }

    if (!loggedIn) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 108.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = "動態更新",
                    style = GlassType.LargeTitle,
                )
                GlassIconButton(onClick = {
                    loadFollowings()
                    load(reset = true, targetMid = selectedUpMid)
                }) { tint ->
                    GlassGlyph(GlassIcon.Refresh, tint, size = 18.dp)
                }
            }
            EmptyGlassPrompt(
                title = "登入 Bilibili 以查看關注 UP 主動態",
                actionLabel = "掃碼登入",
                onAction = onOpenLogin,
            )
        }
    } else {
        BiliGlassBackdropHost(
            modifier = Modifier.fillMaxSize(),
            backdrop = {
                VideoGridBody(
                    items = items,
                    loading = loading,
                    errorMsg = errorMsg,
                    emptyText = if (selectedUpMid != null) "此 UP 主暫無新動態影片" else "暫無新動態影片",
                    onRetry = { load(reset = true, targetMid = selectedUpMid) },
                    onLoadMore = { load(reset = false, targetMid = selectedUpMid) },
                    onPlayVideo = onPlayVideo,
                    onCoverFocused = onCoverFocused,
                    topPadding = 112.dp,
                )
            },
            overlay = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(start = 108.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val selectedName = selectedUpMid?.let { mid -> followings.firstOrNull { it.mid == mid }?.name }
                        BiliGlassBackdropBox(
                            corner = 999.dp,
                            blurRadius = 24.dp,
                            shadowElevation = 6.dp,
                        ) {
                            BasicText(
                                text = if (selectedName != null) "動態 · $selectedName" else "動態更新",
                                style = GlassType.Title,
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                            )
                        }
                        GlassIconButton(onClick = {
                            loadFollowings()
                            load(reset = true, targetMid = selectedUpMid)
                        }) { tint ->
                            GlassGlyph(GlassIcon.Refresh, tint, size = 18.dp)
                        }
                    }
                    // Horizontal Liquid Glass UP Account Filter Strip floating over video grid
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(start = 108.dp, bottom = 12.dp, end = 2.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        item(key = "all_ups") {
                            GlassPillButton(
                                text = "全部 UP 主",
                                selected = selectedUpMid == null,
                                accentColor = GlassPalette.Accent,
                                onClick = {
                                    if (selectedUpMid != null) selectedUpMid = null
                                    else load(reset = true, targetMid = null)
                                },
                            )
                        }
                        items(followings, key = { it.mid }) { up ->
                            val hasNew = up.mid in recentUpMids
                            GlassPillButton(
                                text = up.name,
                                selected = selectedUpMid == up.mid,
                                accentColor = if (hasNew) GlassPalette.BiliPink else GlassPalette.Accent,
                                leadingIcon = { _ ->
                                    Box(modifier = Modifier.size(20.dp)) {
                                        if (!up.avatarUrl.isNullOrBlank()) {
                                            BiliAsyncImage(
                                                url = up.avatarUrl,
                                                resizeSuffix = "@64w_64h_1c.webp",
                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier.fillMaxSize().clip(CircleShape).background(GlassPalette.FillStrong),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                GlassGlyph(GlassIcon.Person, GlassPalette.Label, size = 12.dp)
                                            }
                                        }
                                        if (hasNew) {
                                            Box(
                                                modifier = Modifier
                                                    .size(7.dp)
                                                    .align(Alignment.TopEnd)
                                                    .clip(CircleShape)
                                                    .background(GlassPalette.BiliPink),
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    if (selectedUpMid != up.mid) selectedUpMid = up.mid
                                    else load(reset = true, targetMid = up.mid)
                                },
                            )
                        }
                    }
                }
            },
        )
    }
}


@Composable
fun BangumiPage(
    account: AccountSummary,
    onPlayEpisode: (seasonId: Long, ep: BangumiEpisode, seasonTitle: String, startPosSec: Int) -> Unit,
    onCoverFocused: (String?) -> Unit,
    contentFirstFocusRequester: FocusRequester = remember { FocusRequester() },
    leftExitRequester: FocusRequester? = null,
) {
    val scope = rememberCoroutineScope()
    val cols = rememberResponsiveColumns(tvDefault = 5)
    val gridState = rememberLazyGridState()
    val firstTabRequester = remember { FocusRequester() }
    var tab by remember { mutableIntStateOf(0) } // 0=番劇 1=影視 2=我的追番
    var seasons by remember { mutableStateOf<List<BangumiSeason>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var selectedDetail by remember { mutableStateOf<BangumiSeasonDetail?>(null) }
    var detailFollowed by remember { mutableStateOf(false) }
    var loadingDetail by remember { mutableStateOf(false) }

    fun loadTab() {
        loading = true
        errorMsg = null
        scope.launch {
            runCatching {
                when (tab) {
                    0 -> BiliApi.pgcBangumiPage(null).items
                    1 -> BiliApi.pgcCinemaTabPage(null).items
                    else -> {
                        if (account.isLogin && account.mid > 0L) {
                            BiliApi.bangumiFollowList(vmid = account.mid, type = 1, pn = 1, ps = 24).items
                        } else {
                            emptyList()
                        }
                    }
                }
            }.onSuccess { list ->
                seasons = list
                if (list.isNotEmpty()) onCoverFocused(list.first().coverUrl)
            }.onFailure { err ->
                errorMsg = err.message ?: "載入番劇失敗"
            }
            loading = false
        }
    }

    LaunchedEffect(tab, account.mid) {
        loadTab()
    }

    val detailOpen = selectedDetail != null
    val firstCardAttached = seasons.isNotEmpty() && gridState.firstVisibleItemIndex == 0
    TvOverlayHost(
        overlayVisible = detailOpen,
        onDismissOverlay = { selectedDetail = null },
        content = {
        BiliGlassBackdropHost(
            modifier = Modifier
                .fillMaxSize()
                .focusProperties {
                    canFocus = false
                    onEnter = { if (detailOpen) cancelFocusChange() }
                }
                .focusGroup(),
            backdrop = {
                when {
                    loading && seasons.isEmpty() -> CenteredStatusText("正在載入番劇...")
                    errorMsg != null && seasons.isEmpty() -> EmptyGlassPrompt(errorMsg!!, "重試") { loadTab() }
                    seasons.isEmpty() -> CenteredStatusText(if (tab == 2 && !account.isLogin) "請先登入以查看追番列表" else "暫無番劇內容")
                    else -> {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Fixed(cols),
                            contentPadding = PaddingValues(top = 64.dp, bottom = 28.dp, start = 108.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            itemsIndexed(seasons, key = { idx, s -> "pgc_${s.seasonId}_$idx" }) { idx, season ->
                                val cardRequester = remember(season.seasonId, idx) { FocusRequester() }
                                val col = idx % cols
                                val isLeftEdge = col == 0
                                val isRightEdge = col == cols - 1 || idx == seasons.lastIndex
                                val isTopRow = idx < cols
                                val isBottomRow = idx + cols >= seasons.size
                                GlassBangumiCard(
                                    season = season,
                                    onFocused = onCoverFocused,
                                    onClick = {
                                        loadingDetail = true
                                        scope.launch {
                                            runCatching { BiliApi.bangumiSeasonDetail(season.seasonId) }
                                                .onSuccess {
                                                    selectedDetail = it
                                                    detailFollowed = it.isFollowed == true
                                                }
                                            loadingDetail = false
                                        }
                                    },
                                    modifier = Modifier
                                        .then(if (idx == 0 && firstCardAttached) Modifier.focusRequester(contentFirstFocusRequester) else Modifier)
                                        .tvFocusAnchor(cardRequester)
                                        .focusProperties {
                                            if (isLeftEdge && leftExitRequester != null) left = leftExitRequester
                                            if (isRightEdge) right = FocusRequester.Cancel
                                            if (isTopRow) up = firstTabRequester
                                            if (isBottomRow) down = FocusRequester.Cancel
                                        },
                                )
                            }
                        }
                    }
                }
            },
            overlay = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(start = 108.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BiliGlassBackdropBox(
                        corner = 999.dp,
                        blurRadius = 24.dp,
                        shadowElevation = 6.dp,
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf("番劇推薦", "電影 / 紀錄片", "我的追番").forEachIndexed { idx, label ->
                                LightweightCapsuleTab(
                                    text = label,
                                    selected = tab == idx,
                                    onClick = { tab = idx },
                                    modifier = Modifier
                                        .then(if (idx == 0) Modifier.focusRequester(firstTabRequester) else Modifier)
                                        .then(if (idx == 0 && !firstCardAttached) Modifier.focusRequester(contentFirstFocusRequester) else Modifier)
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            if (idx == 0 && leftExitRequester != null) left = leftExitRequester
                                            if (idx == 0 && firstCardAttached) down = contentFirstFocusRequester
                                            else if (seasons.isEmpty() && errorMsg == null) down = FocusRequester.Cancel
                                        },
                                )
                            }
                        }
                    }
                    Box(
                        modifier = Modifier.tvFocusGroup(
                            boundary = TvFocusBoundary(
                                trapUp = true,
                                trapRight = true,
                                trapDown = seasons.isEmpty() && errorMsg == null,
                            ),
                        ),
                    ) {
                        GlassIconButton(onClick = { loadTab() }) { tint ->
                            GlassGlyph(GlassIcon.Refresh, tint, size = 18.dp)
                        }
                    }
                }
            },
        )

        // Slide-over Liquid Glass Episode Picker (hosted by TvOverlayHost for deterministic focus trap & restore)
        },
        overlay = { initialFocus ->
            val detail = selectedDetail
            if (detail != null) {
                val followFocus = remember { FocusRequester() }
                val closeFocus = remember { FocusRequester() }
                val firstEpFocus = initialFocus
                val hasEpisodes = detail.episodes.isNotEmpty()
                val topAnchorFocus = if (account.isLogin) followFocus else closeFocus

                LaunchedEffect(detail.seasonId, hasEpisodes) {
                    withFrameNanos { }
                    withFrameNanos { }
                    val ok = runCatching {
                        if (hasEpisodes) firstEpFocus.requestFocus() else topAnchorFocus.requestFocus()
                        true
                    }.getOrDefault(false)
                    if (!ok) {
                        kotlinx.coroutines.delay(32L)
                        runCatching {
                            if (hasEpisodes) firstEpFocus.requestFocus() else topAnchorFocus.requestFocus()
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x66000000)),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    BiliGlassBackdropBox(
                        corner = 26.dp,
                        blurRadius = 26.dp,
                        shadowElevation = 20.dp,
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(440.dp)
                            .padding(16.dp)
                            .tvFocusGroup(TvFocusBoundary.All),
                    ) {
                        Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                BasicText(
                                    text = detail.title,
                                    style = GlassType.Title,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(Modifier.width(12.dp))
                                if (account.isLogin) {
                                    GlassPillButton(
                                        text = if (detailFollowed) "已追番" else "追番",
                                        selected = detailFollowed,
                                        accentColor = GlassPalette.BiliPink,
                                        onClick = {
                                            scope.launch {
                                                runCatching {
                                                    if (detailFollowed) BiliApi.pgcFollowDel(detail.seasonId)
                                                    else BiliApi.pgcFollowAdd(detail.seasonId)
                                                }.onSuccess { detailFollowed = !detailFollowed }
                                            }
                                        },
                                        modifier = Modifier
                                            .focusRequester(followFocus)
                                            .focusProperties {
                                                up = FocusRequester.Cancel
                                                left = FocusRequester.Cancel
                                                right = closeFocus
                                                down = if (hasEpisodes) firstEpFocus else FocusRequester.Cancel
                                            },
                                    )
                                    Spacer(Modifier.width(6.dp))
                                }
                                GlassPillButton(
                                    text = "關閉",
                                    onClick = { selectedDetail = null },
                                    modifier = Modifier
                                        .focusRequester(closeFocus)
                                        .focusProperties {
                                            up = FocusRequester.Cancel
                                            right = FocusRequester.Cancel
                                            left = if (account.isLogin) followFocus else FocusRequester.Cancel
                                            down = if (hasEpisodes) firstEpFocus else FocusRequester.Cancel
                                        },
                                )
                            }
                            detail.evaluate?.takeIf { it.isNotBlank() }?.let { desc ->
                                Spacer(Modifier.height(8.dp))
                                BasicText(
                                    text = desc,
                                    style = GlassType.Callout,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            BasicText("選集 (${detail.episodes.size})", style = GlassType.Headline)
                            Spacer(Modifier.height(10.dp))
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .tvFocusGroup(TvFocusBoundary.All),
                            ) {
                                itemsIndexed(detail.episodes, key = { _, ep -> ep.epId }) { idx, ep ->
                                    val epLabel = buildString {
                                        append(ep.title)
                                        if (ep.longTitle.isNotBlank()) append(" · ${ep.longTitle}")
                                    }
                                    val isLast = idx == detail.episodes.lastIndex
                                    GlassPillButton(
                                        text = epLabel,
                                        trailingText = ep.badge,
                                        selected = detail.progressLastEpId == ep.epId,
                                        accentColor = GlassPalette.BiliPink,
                                        onClick = {
                                            val resumeSec = if (detail.progressLastEpId == ep.epId) {
                                                (detail.progressLastTimeSec ?: 0L).toInt().coerceAtLeast(0)
                                            } else 0
                                            selectedDetail = null
                                            onPlayEpisode(detail.seasonId, ep, detail.title, resumeSec)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (idx == 0) Modifier.focusRequester(firstEpFocus) else Modifier)
                                            .focusProperties {
                                                left = FocusRequester.Cancel
                                                right = FocusRequester.Cancel
                                                if (idx == 0) up = topAnchorFocus
                                                if (isLast) down = FocusRequester.Cancel
                                            },
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (loadingDetail) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    GlassBadge("正在讀取劇集列表...", bgColor = GlassPalette.GlassDeep)
                }
            }
        },
    )
}

@Composable
fun LiveFeedPage(
    onPlayLive: (LiveRoomCard) -> Unit,
    onCoverFocused: (String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0=推薦直播 1=關注直播
    var rooms by remember { mutableStateOf<List<LiveRoomCard>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun load() {
        loading = true
        errorMsg = null
        scope.launch {
            runCatching {
                if (tab == 0) BiliApi.liveRecommend(page = 1)
                else BiliApi.liveFollowing(page = 1, pageSize = 24).items
            }.onSuccess { list ->
                rooms = list
                list.firstOrNull()?.let { onCoverFocused(it.coverUrl.ifBlank { it.keyframe }) }
            }.onFailure { err ->
                errorMsg = err.message ?: "直播載入失敗"
            }
            loading = false
        }
    }

    LaunchedEffect(tab) { load() }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 108.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            GlassSegmentedBar {
                GlassPillButton(text = "熱門直播", selected = tab == 0, onClick = { tab = 0 })
                GlassPillButton(text = "我的關注", selected = tab == 1, onClick = { tab = 1 })
            }
            GlassIconButton(onClick = { load() }) { tint ->
                GlassGlyph(GlassIcon.Refresh, tint, size = 18.dp)
            }
        }
        when {
            loading && rooms.isEmpty() -> CenteredStatusText("正在載入直播間...")
            errorMsg != null && rooms.isEmpty() -> EmptyGlassPrompt(errorMsg!!, "重試") { load() }
            rooms.isEmpty() -> CenteredStatusText("暫無直播間")
            else -> {
                val liveCols = rememberResponsiveColumns(tvDefault = 4)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(liveCols),
                    contentPadding = PaddingValues(start = 108.dp, top = 4.dp, end = 4.dp, bottom = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(rooms, key = { idx, r -> "live_${r.roomId}_$idx" }) { _, room ->
                        GlassLiveCard(room = room, onClick = { onPlayLive(room) }, onFocused = onCoverFocused)
                    }
                }
            }
        }
    }
}

