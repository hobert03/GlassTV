package blbl.cat3399.aerial.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.ui.res.stringResource
import blbl.cat3399.BlblApp
import blbl.cat3399.R
import blbl.cat3399.aerial.glass.ImageCacheCleaner
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import blbl.cat3399.BuildConfig
import blbl.cat3399.aerial.glass.AmbientCoverBackdrop
import blbl.cat3399.aerial.glass.BiliAsyncImage
import blbl.cat3399.aerial.glass.GlassGlyph
import blbl.cat3399.aerial.glass.GlassIcon
import blbl.cat3399.aerial.glass.GlassMotion
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassPillButton
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.liquidGlassSurface
import blbl.cat3399.aerial.glass.tvInteractive
import blbl.cat3399.aerial.player.AerialPlayerActivity
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.model.BangumiEpisode
import blbl.cat3399.core.model.LiveRoomCard
import blbl.cat3399.core.model.VideoCard
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.update.AppUpdater
import blbl.cat3399.ui.foundation.TvFocusBoundary
import blbl.cat3399.ui.foundation.TvOverlayHost
import blbl.cat3399.ui.foundation.tvFocusGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import blbl.cat3399.omni.OmniAuthStatus
import blbl.cat3399.omni.OmniChannelPage
import blbl.cat3399.omni.OmniCoreClient
import blbl.cat3399.omni.OmniCoreManager
import blbl.cat3399.omni.OmniDouyinFeedPlayer
import blbl.cat3399.omni.OmniLoginDialog
import blbl.cat3399.omni.OmniMediaItem
import blbl.cat3399.omni.OmniPickerPlatform
import blbl.cat3399.omni.OmniPlatformPicker
import blbl.cat3399.omni.OmniShortsPage
import blbl.cat3399.ui.theme.AccentColorStyle
import blbl.cat3399.ui.theme.BiliGlassBackdropBox
import blbl.cat3399.ui.theme.BiliGlassBackdropHost
import blbl.cat3399.ui.theme.BiliGlassThemeStyle
import blbl.cat3399.ui.theme.BiliGlassTokens
import blbl.cat3399.ui.theme.LocalBiliGlassVisualConfig
import blbl.cat3399.ui.theme.RenderEffectTier
import androidx.compose.runtime.CompositionLocalProvider
import blbl.cat3399.core.ui.Immersive
import blbl.cat3399.feature.live.LivePlayerActivity
import blbl.cat3399.feature.login.QrLoginActivity

private enum class MainTab(val labelRes: Int, val icon: GlassIcon) {
    Home(R.string.nav_home, GlassIcon.Home),
    Shorts(R.string.nav_shorts, GlassIcon.Shorts),
    Dynamic(R.string.nav_dynamic, GlassIcon.Dynamic),
    Bangumi(R.string.nav_bangumi, GlassIcon.Bangumi),
    Live(R.string.nav_live, GlassIcon.Live),
    Search(R.string.nav_search, GlassIcon.Search),
    My(R.string.nav_my, GlassIcon.Person),
    Settings(R.string.nav_settings, GlassIcon.Settings),
}

private enum class OmniPlatform(val id: String, val label: String, val prefKey: String) {
    Bili("bili", "B 站", AerialPrefs.PLATFORM_BILIBILI),
    YouTube("youtube", "YouTube", AerialPrefs.PLATFORM_YOUTUBE),
    Douyin("douyin", "抖音", AerialPrefs.PLATFORM_DOUYIN),
    Hongguo("hongguo", "紅果", AerialPrefs.PLATFORM_HONGGUO),
}

data class PendingUpSpace(val mid: Long, val name: String, val face: String? = null)

data class PendingOmniChannel(
    val mode: String,
    val authorId: String,
    val name: String,
    val avatar: String? = null,
)

class AerialMainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_OPEN_UP_MID = "open_up_mid"
        const val EXTRA_OPEN_UP_NAME = "open_up_name"
        const val EXTRA_OPEN_UP_FACE = "open_up_face"
        const val EXTRA_OPEN_OMNI_CHANNEL_MODE = "open_omni_channel_mode"
        const val EXTRA_OPEN_OMNI_CHANNEL_ID = "open_omni_channel_id"
        const val EXTRA_OPEN_OMNI_CHANNEL_NAME = "open_omni_channel_name"
        const val EXTRA_OPEN_OMNI_CHANNEL_AVATAR = "open_omni_channel_avatar"
        internal var autoUpdateCheckedThisSession = false
    }

    private var accountRefreshKey by mutableIntStateOf(0)
    private var pendingUpSpace by mutableStateOf<PendingUpSpace?>(null)
    private var pendingOmniChannel by mutableStateOf<PendingOmniChannel?>(null)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Immersive.apply(this, true)
        consumeUpSpaceIntent(intent)
        consumeOmniChannelIntent(intent)
        setContent {
            AerialMainRoot(
                refreshKey = accountRefreshKey,
                pendingUpSpace = pendingUpSpace,
                onDismissUpSpace = { pendingUpSpace = null },
                pendingOmniChannel = pendingOmniChannel,
                onOpenOmniChannel = { pendingOmniChannel = it },
                onDismissOmniChannel = { pendingOmniChannel = null },
                onPlayVideo = { openVideo(it) },
                onPlayOmniVideo = { item, queue -> openOmniVideo(item, queue) },
                onPlayEpisode = { seasonId, ep, seasonTitle, startPos -> openEpisode(seasonId, ep, seasonTitle, startPos) },
                onPlayLive = { openLive(it) },
                onOpenLogin = { startActivity(Intent(this, QrLoginActivity::class.java)) },
                onLogout = {
                    BiliClient.clearLoginSession()
                    accountRefreshKey++
                },
                onLanguageChanged = { recreate() },
            )
        }
        window.decorView.post { BlblApp.onFirstFrameDrawn() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeUpSpaceIntent(intent)
        consumeOmniChannelIntent(intent)
    }

    private fun consumeUpSpaceIntent(intent: Intent?) {
        val mid = intent?.getLongExtra(EXTRA_OPEN_UP_MID, 0L) ?: 0L
        if (mid > 0L) {
            val name = intent?.getStringExtra(EXTRA_OPEN_UP_NAME).orEmpty().ifBlank { "UP主 $mid" }
            val face = intent?.getStringExtra(EXTRA_OPEN_UP_FACE)?.takeIf { it.isNotBlank() }
            pendingUpSpace = PendingUpSpace(mid = mid, name = name, face = face)
            intent?.removeExtra(EXTRA_OPEN_UP_MID)
        }
    }

    private fun consumeOmniChannelIntent(intent: Intent?) {
        val mode = intent?.getStringExtra(EXTRA_OPEN_OMNI_CHANNEL_MODE).orEmpty()
        if (mode.isNotBlank()) {
            val id = intent?.getStringExtra(EXTRA_OPEN_OMNI_CHANNEL_ID).orEmpty()
            val name = intent?.getStringExtra(EXTRA_OPEN_OMNI_CHANNEL_NAME).orEmpty()
            val avatar = intent?.getStringExtra(EXTRA_OPEN_OMNI_CHANNEL_AVATAR)?.takeIf { it.isNotBlank() }
            if (id.isNotBlank() || name.isNotBlank()) {
                pendingOmniChannel = PendingOmniChannel(mode = mode, authorId = id, name = name, avatar = avatar)
            }
            intent?.removeExtra(EXTRA_OPEN_OMNI_CHANNEL_MODE)
        }
    }

    override fun onResume() {
        super.onResume()
        Immersive.apply(this, true)
        accountRefreshKey++
    }

    private fun openVideo(card: VideoCard) {
        val intent = Intent(this, AerialPlayerActivity::class.java).apply {
            putExtra(AerialPlayerActivity.EXTRA_SOURCE_MODE, "bili")
            putExtra(AerialPlayerActivity.EXTRA_BVID, card.bvid)
            putExtra(AerialPlayerActivity.EXTRA_AID, card.aid ?: 0L)
            putExtra(AerialPlayerActivity.EXTRA_CID, card.cid ?: 0L)
            putExtra(AerialPlayerActivity.EXTRA_EP_ID, card.epId ?: 0L)
            putExtra(AerialPlayerActivity.EXTRA_SEASON_ID, card.seasonId ?: 0L)
            putExtra(AerialPlayerActivity.EXTRA_TITLE, card.title)
            putExtra(AerialPlayerActivity.EXTRA_OWNER_NAME, card.ownerName)
            putExtra(AerialPlayerActivity.EXTRA_COVER, card.coverUrl)
            putExtra(AerialPlayerActivity.EXTRA_START_POS_SEC, card.progressSec ?: 0)
        }
        startActivity(intent)
    }

    private fun openOmniVideo(item: OmniMediaItem, queue: List<OmniMediaItem>) {
        val isVert = item.isVertical || item.source == "douyin" || item.source == "hongguo"
        val effectiveQueue = if (queue.isNotEmpty()) queue else listOf(item)
        val startIndex = effectiveQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        val intent = Intent(this, AerialPlayerActivity::class.java).apply {
            putExtra(AerialPlayerActivity.EXTRA_SOURCE_MODE, item.source)
            putExtra(AerialPlayerActivity.EXTRA_MEDIA_ID, item.id)
            putExtra(AerialPlayerActivity.EXTRA_IS_VERTICAL, isVert)
            putExtra(AerialPlayerActivity.EXTRA_TITLE, item.title)
            putExtra(AerialPlayerActivity.EXTRA_OWNER_NAME, item.author)
            putExtra(AerialPlayerActivity.EXTRA_AUTHOR_ID, item.authorId)
            putExtra(AerialPlayerActivity.EXTRA_COVER, item.cover)
            putExtra(AerialPlayerActivity.EXTRA_START_POS_SEC, item.progressSec)
            putStringArrayListExtra(
                AerialPlayerActivity.EXTRA_OMNI_QUEUE_IDS,
                ArrayList(effectiveQueue.map { it.id }),
            )
            putStringArrayListExtra(
                AerialPlayerActivity.EXTRA_OMNI_QUEUE_TITLES,
                ArrayList(effectiveQueue.map { it.title }),
            )
            putStringArrayListExtra(
                AerialPlayerActivity.EXTRA_OMNI_QUEUE_AUTHORS,
                ArrayList(effectiveQueue.map { it.author }),
            )
            putStringArrayListExtra(
                AerialPlayerActivity.EXTRA_OMNI_QUEUE_AUTHOR_IDS,
                ArrayList(effectiveQueue.map { it.authorId }),
            )
            putStringArrayListExtra(
                AerialPlayerActivity.EXTRA_OMNI_QUEUE_COVERS,
                ArrayList(effectiveQueue.map { it.cover }),
            )
            putExtra(
                AerialPlayerActivity.EXTRA_OMNI_QUEUE_VERTICAL,
                effectiveQueue.map { it.isVertical || it.source == "douyin" || it.source == "hongguo" }.toBooleanArray(),
            )
            putExtra(AerialPlayerActivity.EXTRA_OMNI_QUEUE_INDEX, startIndex)
        }
        startActivity(intent)
    }

    private fun openEpisode(seasonId: Long, ep: BangumiEpisode, seasonTitle: String, startPosSec: Int = 0) {
        val intent = Intent(this, AerialPlayerActivity::class.java).apply {
            putExtra(AerialPlayerActivity.EXTRA_BVID, ep.bvid.orEmpty())
            putExtra(AerialPlayerActivity.EXTRA_AID, ep.aid ?: 0L)
            putExtra(AerialPlayerActivity.EXTRA_CID, ep.cid ?: 0L)
            putExtra(AerialPlayerActivity.EXTRA_EP_ID, ep.epId)
            putExtra(AerialPlayerActivity.EXTRA_SEASON_ID, seasonId)
            val fullTitle = buildString {
                append(seasonTitle)
                if (ep.title.isNotBlank()) append(" · ${ep.title}")
                if (ep.longTitle.isNotBlank()) append(" ${ep.longTitle}")
            }
            putExtra(AerialPlayerActivity.EXTRA_TITLE, fullTitle)
            putExtra(AerialPlayerActivity.EXTRA_COVER, ep.coverUrl.orEmpty())
            putExtra(AerialPlayerActivity.EXTRA_START_POS_SEC, startPosSec)
        }
        startActivity(intent)
    }

    private fun openLive(room: LiveRoomCard) {
        val intent = Intent(this, LivePlayerActivity::class.java).apply {
            putExtra(LivePlayerActivity.EXTRA_ROOM_ID, room.roomId)
            putExtra(LivePlayerActivity.EXTRA_TITLE, room.title)
            putExtra(LivePlayerActivity.EXTRA_UNAME, room.uname)
        }
        startActivity(intent)
    }
}

@Composable
private fun AerialMainRoot(
    refreshKey: Int,
    pendingUpSpace: PendingUpSpace? = null,
    onDismissUpSpace: () -> Unit = {},
    pendingOmniChannel: PendingOmniChannel? = null,
    onOpenOmniChannel: (PendingOmniChannel) -> Unit = {},
    onDismissOmniChannel: () -> Unit = {},
    onPlayVideo: (VideoCard) -> Unit,
    onPlayOmniVideo: (OmniMediaItem, List<OmniMediaItem>) -> Unit = { _, _ -> },
    onPlayEpisode: (Long, BangumiEpisode, String, Int) -> Unit,
    onPlayLive: (LiveRoomCard) -> Unit,
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
    onLanguageChanged: () -> Unit = {},
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val systemDark = isSystemInDarkTheme()
    var visualStyle by remember { mutableStateOf(AerialPrefs.getVisualStyle(context)) }
    var themeMode by remember { mutableStateOf(AerialPrefs.getThemeMode(context)) }
    var glassThemeStyle by remember { mutableStateOf(AerialPrefs.getBiliGlassThemeStyle(context)) }
    var accentColorStyle by remember { mutableStateOf(AerialPrefs.getAccentColorStyle(context)) }
    val effectiveDark = when (themeMode) {
        blbl.cat3399.aerial.glass.GlassThemeMode.LIGHT -> false
        blbl.cat3399.aerial.glass.GlassThemeMode.DARK -> true
        blbl.cat3399.aerial.glass.GlassThemeMode.SYSTEM -> systemDark
    }
    val visualConfig = remember(glassThemeStyle, effectiveDark, accentColorStyle) {
        BiliGlassTokens.buildConfig(
            style = glassThemeStyle,
            systemDark = effectiveDark,
            isPlayingVideo = false,
            accentStyle = accentColorStyle,
        )
    }
    LaunchedEffect(glassThemeStyle, visualStyle, themeMode, systemDark) {
        val syncedMode = when (glassThemeStyle) {
            BiliGlassThemeStyle.LIQUID_LIGHT -> blbl.cat3399.aerial.glass.GlassThemeMode.LIGHT
            BiliGlassThemeStyle.LIQUID_DARK -> blbl.cat3399.aerial.glass.GlassThemeMode.DARK
            BiliGlassThemeStyle.GAPPS_LIGHT -> blbl.cat3399.aerial.glass.GlassThemeMode.LIGHT
            BiliGlassThemeStyle.GAPPS_DARK -> blbl.cat3399.aerial.glass.GlassThemeMode.DARK
        }
        val syncedStyle = if (glassThemeStyle.isGapps) {
            blbl.cat3399.aerial.glass.GlassVisualStyle.M3_TONAL
        } else {
            visualStyle
        }
        GlassPalette.applyTheme(syncedStyle, syncedMode, systemDark)
    }
    var activeTab by remember { mutableStateOf(MainTab.Home) }
    var enabledPlatforms by remember { mutableStateOf(AerialPrefs.getEnabledPlatforms(context)) }
    val enabledOmniPlatforms = remember(enabledPlatforms) {
        OmniPlatform.entries.filter { it.prefKey in enabledPlatforms }
            .ifEmpty { listOf(OmniPlatform.Bili) }
    }
    var activePlatform by remember {
        val lastPref = AerialPrefs.getLastActivePlatform(context)
        val initial = OmniPlatform.entries.firstOrNull { it.prefKey == lastPref && it.prefKey in enabledPlatforms }
            ?: OmniPlatform.entries.firstOrNull { it.prefKey in enabledPlatforms }
            ?: OmniPlatform.Bili
        mutableStateOf(initial)
    }
    val showPlatformSwitcher = enabledOmniPlatforms.size > 1
    // Only show the platform picker on cold start when multiple platforms are enabled.
    var showPlatformPicker by remember {
        mutableStateOf(enabledOmniPlatforms.size > 1)
    }
    var omniLoginTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var omniReady by remember { mutableStateOf(false) }
    var omniStarting by remember { mutableStateOf(false) }
    var omniError by remember { mutableStateOf<String?>(null) }
    var ytAuthStatus by remember { mutableStateOf<OmniAuthStatus?>(null) }
    var omniAuthTick by remember { mutableStateOf(0) }
    var focusedCover by remember { mutableStateOf<String?>(null) }
    var ambientEnabled by remember { mutableStateOf(AerialPrefs.isAmbientBackdropEnabled(context)) }
    var account by remember { mutableStateOf(AccountSummary(isLogin = BiliClient.cookies.hasSessData())) }
    val updateScope = rememberCoroutineScope()
    var availableUpdate by remember { mutableStateOf<AppUpdater.UpdateInfo?>(null) }
    var showUpdateDialog by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateStatusText by remember { mutableStateOf<String?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableFloatStateOf(0f) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun triggerUpdateCheck(silent: Boolean) {
        if (checkingUpdate) return
        checkingUpdate = true
        if (!silent) updateStatusText = "正在檢查最新版本..."
        updateScope.launch {
            when (val res = AppUpdater.checkLatestRelease()) {
                is AppUpdater.CheckResult.NewVersion -> {
                    AerialPrefs.setLastUpdateCheckAtMs(context, System.currentTimeMillis())
                    availableUpdate = res.info
                    downloadedApk = null
                    updateProgress = 0f
                    updateError = null
                    showUpdateDialog = true
                    updateStatusText = "發現新版本 ${res.info.tagName}"
                }
                AppUpdater.CheckResult.UpToDate -> {
                    AerialPrefs.setLastUpdateCheckAtMs(context, System.currentTimeMillis())
                    if (!silent) updateStatusText = "目前已是最新版本 v${BuildConfig.VERSION_NAME}"
                }
                is AppUpdater.CheckResult.Failure -> {
                    if (!silent) updateStatusText = "檢查失敗：${res.message}"
                }
            }
            checkingUpdate = false
        }
    }

    LaunchedEffect(showPlatformPicker, omniReady, enabledPlatforms) {
        val nativeTargets = buildList {
            if (AerialPrefs.PLATFORM_DOUYIN in enabledPlatforms) add("douyin")
            if (AerialPrefs.PLATFORM_HONGGUO in enabledPlatforms) add("hongguo")
        }
        if (nativeTargets.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                runCatching { OmniCoreClient(context).warmup(nativeTargets) }
            }
        }
    }

    LaunchedEffect(omniReady, omniAuthTick, enabledPlatforms) {
        if (AerialPrefs.PLATFORM_YOUTUBE !in enabledPlatforms || !omniReady) return@LaunchedEffect
        val st = withContext(Dispatchers.IO) {
            runCatching { OmniCoreClient(context).getAuthStatus()["youtube"] }.getOrNull()
        }
        if (st != null) ytAuthStatus = st
    }

    // Strict on-demand Go Core startup: ONLY start libmydouyin_core.so and WebView when YouTube is active & enabled.
    // Douyin (MyDvProvider) and Hongguo (GuoDuoProvider) are native and require ZERO Go Core memory.
    LaunchedEffect(activePlatform, showPlatformPicker, enabledPlatforms) {
        if (showPlatformPicker) return@LaunchedEffect
        if (activePlatform != OmniPlatform.YouTube || AerialPrefs.PLATFORM_YOUTUBE !in enabledPlatforms) {
            return@LaunchedEffect
        }
        if (omniReady) {
            OmniCoreManager.ensureWebViewBridge(context)
            return@LaunchedEffect
        }
        omniStarting = true
        omniError = null
        val cfg = withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
        if (cfg != null && cfg.error.isBlank() && cfg.apiBaseUrl.isNotBlank()) {
            omniReady = true
            omniError = null
            OmniCoreManager.ensureWebViewBridge(context)
        } else {
            omniReady = false
            omniError = cfg?.error?.ifBlank { "YouTube 核心啟動失敗" } ?: "YouTube 核心未啟用"
        }
        omniStarting = false
    }

    LaunchedEffect(showPlatformPicker) {
        if (showPlatformPicker) return@LaunchedEffect
        val now = System.currentTimeMillis()
        val lastCheck = AerialPrefs.getLastUpdateCheckAtMs(context)
        if (!AerialMainActivity.autoUpdateCheckedThisSession &&
            now - lastCheck >= AerialPrefs.UPDATE_CHECK_INTERVAL_MS
        ) {
            AerialMainActivity.autoUpdateCheckedThisSession = true
            triggerUpdateCheck(silent = true)
        }
    }

    LaunchedEffect(refreshKey, showPlatformPicker) {
        if (showPlatformPicker) return@LaunchedEffect
        runCatching { BiliApi.nav() }.onSuccess { json ->
            val data = json.optJSONObject("data")
            val isLogin = data?.optBoolean("isLogin", false) ?: BiliClient.cookies.hasSessData()
            val level = data?.optJSONObject("level_info")?.optInt("current_level", 0) ?: 0
            val vipLabel = data?.optJSONObject("vipLabel")?.optString("text", "").orEmpty()
            account = AccountSummary(
                isLogin = isLogin,
                mid = data?.optLong("mid", 0L) ?: 0L,
                uname = data?.optString("uname", "").orEmpty(),
                face = data?.optString("face", null),
                level = level,
                vipLabel = vipLabel,
            )
        }
    }

    val rootBg = if (glassThemeStyle.isGapps) {
        visualConfig.m3Tonal.surfaceLowest
    } else {
        GlassPalette.Background
    }
    val updateOverlayOpen = showUpdateDialog && availableUpdate != null
    val upOverlayOpen = pendingUpSpace != null
    val omniChannelOverlayOpen = pendingOmniChannel != null
    val navRailFocusRequester = remember { FocusRequester() }
    val contentFirstFocusRequester = remember { FocusRequester() }
    var upSpaceVideos by remember(pendingUpSpace?.mid) { mutableStateOf<List<VideoCard>>(emptyList()) }
    var upSpaceLoading by remember(pendingUpSpace?.mid) { mutableStateOf(false) }
    var upSpaceError by remember(pendingUpSpace?.mid) { mutableStateOf<String?>(null) }
    LaunchedEffect(pendingUpSpace?.mid) {
        val target = pendingUpSpace ?: return@LaunchedEffect
        upSpaceLoading = true
        upSpaceError = null
        upSpaceVideos = emptyList()
        runCatching { BiliApi.dynamicSpaceVideo(hostMid = target.mid, offset = null) }
            .onSuccess { res -> upSpaceVideos = res.items }
            .onFailure { upSpaceError = it.message ?: "載入失敗" }
        upSpaceLoading = false
    }
    CompositionLocalProvider(LocalBiliGlassVisualConfig provides visualConfig) {
        // Deferred mounting: in picker state with multiple enabled platforms, do NOT compose HomeFeedPage or start any core.
        if (showPlatformPicker && showPlatformSwitcher) {
            val allPickerPlatforms = listOf(
                OmniPickerPlatform("bili", stringResource(R.string.platform_bili), "B", GlassPalette.BiliPink, stringResource(R.string.platform_picker_tag_native)),
                OmniPickerPlatform("youtube", stringResource(R.string.platform_youtube), "Y", Color(0xFFFF0033), stringResource(R.string.platform_picker_tag_omni)),
                OmniPickerPlatform("douyin", stringResource(R.string.platform_douyin), "抖", Color(0xFFFE2C55), stringResource(R.string.platform_picker_tag_vertical)),
                OmniPickerPlatform("hongguo", stringResource(R.string.platform_hongguo), "紅", Color(0xFFFF4D4F), stringResource(R.string.platform_picker_tag_drama)),
            )
            val pickerPlatforms = allPickerPlatforms.filter { p ->
                AerialPrefs.normalizePlatformId(p.id) in enabledPlatforms
            }
            OmniPlatformPicker(
                platforms = pickerPlatforms,
                onSelectPlatform = { id ->
                    val target = OmniPlatform.entries.firstOrNull { it.id == id } ?: OmniPlatform.Bili
                    activePlatform = target
                    AerialPrefs.setLastActivePlatform(context, target.prefKey)
                    activeTab = MainTab.Home
                    showPlatformPicker = false
                    ImageCacheCleaner.checkAndCleanIfNeededAsync(context)
                },
                onOpenSettings = {
                    activeTab = MainTab.Settings
                    showPlatformPicker = false
                },
                onOpenPlatformLogin = { id, label ->
                    omniLoginTarget = id to label
                },
            )
            val pendingLogin = omniLoginTarget
            if (pendingLogin != null) {
                OmniLoginDialog(
                    mode = pendingLogin.first,
                    modeLabel = pendingLogin.second,
                    onDismiss = { omniLoginTarget = null },
                    onSuccess = {
                        omniLoginTarget = null
                        omniAuthTick += 1
                    },
                )
            }
            return@CompositionLocalProvider
        }
        // Render active platform UI according to the 4-choose-N enabled platforms configuration.
        TvOverlayHost(
            overlayVisible = updateOverlayOpen || upOverlayOpen || omniChannelOverlayOpen,
            onDismissOverlay = {
                if (omniChannelOverlayOpen) {
                    onDismissOmniChannel()
                } else if (upOverlayOpen) {
                    onDismissUpSpace()
                } else {
                    downloadJob?.cancel()
                    downloadJob = null
                    isDownloadingUpdate = false
                    showUpdateDialog = false
                }
            },
            content = {
                BiliGlassBackdropHost(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(rootBg),
                    enabled = !glassThemeStyle.isGapps,
                    backdrop = {
                        if (ambientEnabled && !glassThemeStyle.isGapps) {
                            AmbientCoverBackdrop(coverUrl = focusedCover)
                        }
                        val isShortVideoCanvas =
                            (activeTab == MainTab.Home && activePlatform == OmniPlatform.Douyin) ||
                                activeTab == MainTab.Shorts
                        // Main Content Canvas (full-bleed edge-to-edge for 9:16 short video canvas;
                        // standard breathing inset for card grids & settings)
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (isShortVideoCanvas) {
                                        Modifier
                                    } else {
                                        Modifier.padding(start = 24.dp, end = 22.dp, top = 16.dp, bottom = 14.dp)
                                    },
                                ),
                        ) {
                            Crossfade(
                                targetState = activeTab,
                                animationSpec = tween(220, easing = GlassMotion.EaseOut),
                                label = "tabCrossfade",
                            ) { tab ->
                                when (tab) {
                                    MainTab.Home -> if (activePlatform == OmniPlatform.Douyin) {
                                        OmniDouyinFeedPlayer(
                                            omniReady = true,
                                            omniStarting = false,
                                            omniError = null,
                                            onRetryOmni = {},
                                            onExitToNavRail = { runCatching { navRailFocusRequester.requestFocus() } },
                                            onOpenChannel = { authorId, authorName ->
                                                onOpenOmniChannel(
                                                    PendingOmniChannel(
                                                        mode = "douyin",
                                                        authorId = authorId,
                                                        name = authorName,
                                                    ),
                                                )
                                            },
                                        )
                                    } else {
                                        val effectiveHomeOmniReady = if (activePlatform == OmniPlatform.YouTube) omniReady else true
                                        val effectiveHomeOmniStarting = if (activePlatform == OmniPlatform.YouTube) omniStarting else false
                                        val effectiveHomeOmniError = if (activePlatform == OmniPlatform.YouTube) omniError else null
                                        HomeFeedPage(
                                            onPlayVideo = onPlayVideo,
                                            onCoverFocused = { focusedCover = it },
                                            activePlatformId = activePlatform.id,
                                            // Top platform switcher bar intentionally removed in v1.1; switch via sidebar avatar or My page
                                            omniPlatforms = emptyList(),
                                            omniReady = effectiveHomeOmniReady,
                                            omniStarting = effectiveHomeOmniStarting,
                                            omniError = effectiveHomeOmniError,
                                            onRetryOmni = {
                                                if (activePlatform == OmniPlatform.YouTube) {
                                                    omniError = null
                                                    omniReady = false
                                                    omniStarting = true
                                                    updateScope.launch {
                                                        val cfg = withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
                                                        if (cfg != null && cfg.error.isBlank() && cfg.apiBaseUrl.isNotBlank()) {
                                                            omniReady = true
                                                        } else {
                                                            omniError = cfg?.error?.ifBlank { "YouTube 核心啟動失敗" } ?: "YouTube 核心未啟用"
                                                        }
                                                        omniStarting = false
                                                    }
                                                }
                                            },
                                            onPlayOmniVideo = onPlayOmniVideo,
                                        )
                                    }
                                    MainTab.Shorts -> OmniShortsPage(
                                        omniReady = omniReady,
                                        omniStarting = omniStarting,
                                        omniError = omniError,
                                        onRetryOmni = {
                                            omniError = null
                                            omniReady = false
                                            omniStarting = true
                                            updateScope.launch {
                                                val cfg = withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
                                                if (cfg != null && cfg.error.isBlank() && cfg.apiBaseUrl.isNotBlank()) {
                                                    omniReady = true
                                                } else {
                                                    omniError = cfg?.error?.ifBlank { "聚合核心啟動失敗" } ?: "聚合核心未啟用"
                                                }
                                                omniStarting = false
                                            }
                                        },
                                        onExitToNavRail = { runCatching { navRailFocusRequester.requestFocus() } },
                                        onOpenChannel = { authorId, authorName ->
                                            onOpenOmniChannel(
                                                PendingOmniChannel(
                                                    mode = "youtube",
                                                    authorId = authorId,
                                                    name = authorName,
                                                ),
                                            )
                                        },
                                        onPlayOmniVideo = onPlayOmniVideo,
                                        onCoverFocused = { focusedCover = it },
                                    )
                                    MainTab.Dynamic -> DynamicFeedPage(
                                        account = account,
                                        onPlayVideo = onPlayVideo,
                                        onCoverFocused = { focusedCover = it },
                                        onOpenLogin = onOpenLogin,
                                    )
                                    MainTab.Bangumi -> BangumiPage(
                                        account = account,
                                        onPlayEpisode = onPlayEpisode,
                                        onCoverFocused = { focusedCover = it },
                                        contentFirstFocusRequester = contentFirstFocusRequester,
                                        leftExitRequester = navRailFocusRequester,
                                    )
                                    MainTab.Live -> LiveFeedPage(onPlayLive = onPlayLive, onCoverFocused = { focusedCover = it })
                                    MainTab.Search -> if (activePlatform != OmniPlatform.Bili) {
                                        val effectiveSearchReady = if (activePlatform == OmniPlatform.YouTube) omniReady else true
                                        OmniSearchPage(
                                            platformId = activePlatform.id,
                                            platformLabel = activePlatform.label,
                                            omniReady = effectiveSearchReady,
                                            onPlayOmniVideo = onPlayOmniVideo,
                                            onCoverFocused = { focusedCover = it },
                                        )
                                    } else {
                                        SearchPage(
                                            onPlayVideo = onPlayVideo,
                                            onPlayEpisode = onPlayEpisode,
                                            onPlayLive = onPlayLive,
                                            onCoverFocused = { focusedCover = it },
                                        )
                                    }
                                    MainTab.My -> if (activePlatform != OmniPlatform.Bili) {
                                        OmniMinePage(
                                            platformId = activePlatform.id,
                                            platformLabel = activePlatform.label,
                                            onOpenLogin = { omniLoginTarget = activePlatform.id to activePlatform.label },
                                            onOpenPlatformPicker = { if (showPlatformSwitcher) showPlatformPicker = true },
                                            onPlayOmniVideo = onPlayOmniVideo,
                                            onCoverFocused = { focusedCover = it },
                                            onAuthChanged = {
                                                omniAuthTick += 1
                                                if (activePlatform == OmniPlatform.YouTube) {
                                                    omniReady = false
                                                    omniStarting = true
                                                    updateScope.launch {
                                                        val cfg = withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
                                                        omniReady = cfg != null && cfg.error.isBlank()
                                                        omniStarting = false
                                                    }
                                                }
                                            },
                                        )
                                    } else {
                                        MyLibraryPage(
                                            account = account,
                                            onPlayVideo = onPlayVideo,
                                            onCoverFocused = { focusedCover = it },
                                            onOpenLogin = onOpenLogin,
                                        )
                                    }
                                    MainTab.Settings -> MasterDetailSettingsPage(
                                        ambientEnabled = ambientEnabled,
                                        onAmbientChanged = { ambientEnabled = it },
                                        onVisualStyleChanged = {
                                            visualStyle = it
                                            glassThemeStyle = AerialPrefs.getBiliGlassThemeStyle(context)
                                        },
                                        onThemeModeChanged = {
                                            themeMode = it
                                            glassThemeStyle = AerialPrefs.getBiliGlassThemeStyle(context)
                                        },
                                        glassThemeStyle = glassThemeStyle,
                                        onGlassThemeStyleChanged = { st ->
                                            glassThemeStyle = st
                                            visualStyle = AerialPrefs.getVisualStyle(context)
                                            themeMode = AerialPrefs.getThemeMode(context)
                                            ambientEnabled = AerialPrefs.isAmbientBackdropEnabled(context)
                                        },
                                        accentColorStyle = accentColorStyle,
                                        onAccentColorStyleChanged = { acc ->
                                            accentColorStyle = acc
                                        },
                                        onOpenLogin = onOpenLogin,
                                        onLogout = onLogout,
                                        isOmniCore = enabledPlatforms.any { it != AerialPrefs.PLATFORM_BILIBILI },
                                        enabledPlatforms = enabledPlatforms,
                                        onEnabledPlatformsChanged = { next ->
                                            enabledPlatforms = next
                                            if (AerialPrefs.PLATFORM_YOUTUBE !in next) {
                                                OmniCoreManager.releaseWebViewBridge()
                                            }
                                            if (activePlatform.prefKey !in next) {
                                                val fallback = OmniPlatform.entries.firstOrNull { it.prefKey in next } ?: OmniPlatform.Bili
                                                activePlatform = fallback
                                                AerialPrefs.setLastActivePlatform(context, fallback.prefKey)
                                            }
                                        },
                                        onOmniAuthChanged = {
                                            if (activePlatform == OmniPlatform.YouTube && AerialPrefs.PLATFORM_YOUTUBE in enabledPlatforms) {
                                                omniReady = false
                                                omniStarting = true
                                                updateScope.launch {
                                                    val cfg = withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
                                                    omniReady = cfg != null && cfg.error.isBlank()
                                                    omniStarting = false
                                                }
                                            }
                                        },
                                        checkingUpdate = checkingUpdate,
                                        updateStatusText = updateStatusText,
                                        onCheckUpdate = { triggerUpdateCheck(silent = false) },
                                        onLanguageChanged = onLanguageChanged,
                                    )
                                }
                            }
                        }
                    },
                    overlay = {
                        val isShortVideoCanvas =
                            (activeTab == MainTab.Home && activePlatform == OmniPlatform.Douyin) ||
                                activeTab == MainTab.Shorts
                        val railOuterWidth = if (isShortVideoCanvas) 92.dp else 114.dp
                        val railStartPadding = if (isShortVideoCanvas) 10.dp else 18.dp
                        val railVertPadding = if (isShortVideoCanvas) 12.dp else 16.dp
                        val railInnerHorizPadding = if (isShortVideoCanvas) 6.dp else 8.dp
                        val railItemWidth = if (isShortVideoCanvas) 68.dp else 78.dp
                        // Floating Liquid Glass / GM3 Expressive separated capsule navigation island
                        Column(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(railOuterWidth)
                                .padding(start = railStartPadding, top = railVertPadding, bottom = railVertPadding),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            BiliGlassBackdropBox(
                                corner = if (isShortVideoCanvas) 26.dp else 30.dp,
                                blurRadius = 24.dp,
                                shadowElevation = 16.dp,
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = railInnerHorizPadding),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    // Brand / Account Avatar Pill at top of floating island
                                    val isExternalPlatform = activePlatform != OmniPlatform.Bili
                                    val badgeColor = when {
                                        !isExternalPlatform -> GlassPalette.BiliPink
                                        activePlatform == OmniPlatform.YouTube -> Color(0xFFFF0033)
                                        activePlatform == OmniPlatform.Douyin -> Color(0xFFFE2C55)
                                        else -> Color(0xFFFF4D4F)
                                    }
                                    val badgeInteraction = remember { MutableInteractionSource() }
                                    val badgeFocused by badgeInteraction.collectIsFocusedAsState()
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(if (badgeFocused) Color.White else badgeColor.copy(alpha = 0.22f))
                                            .then(
                                                if (showPlatformSwitcher) {
                                                    Modifier.tvInteractive(badgeInteraction, onClick = { showPlatformPicker = true })
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (!isExternalPlatform && !account.face.isNullOrBlank()) {
                                            BiliAsyncImage(
                                                url = account.face,
                                                resizeSuffix = "@96w_96h_1c.webp",
                                                modifier = Modifier.fillMaxSize().clip(CircleShape),
                                            )
                                        } else if (isExternalPlatform && activePlatform == OmniPlatform.YouTube) {
                                            val ytAvatar = ytAuthStatus?.avatarUrl?.takeIf { it.isNotBlank() }
                                            if (ytAvatar != null) {
                                                BiliAsyncImage(
                                                    url = ytAvatar,
                                                    resizeSuffix = null,
                                                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                                                )
                                            } else {
                                                GlassGlyph(
                                                    icon = GlassIcon.Person,
                                                    tint = if (badgeFocused) Color(0xFF111113) else Color.White.copy(alpha = 0.88f),
                                                    size = 22.dp,
                                                )
                                            }
                                        } else {
                                            val badgeGlyph = when {
                                                !isExternalPlatform -> "B"
                                                activePlatform == OmniPlatform.Douyin -> "抖"
                                                else -> "紅"
                                            }
                                            BasicText(badgeGlyph, style = GlassType.Title.copy(color = badgeColor))
                                        }
                                    }
                                    val ytTier = if (isExternalPlatform && activePlatform == OmniPlatform.YouTube) {
                                        ytAuthStatus?.membershipTier.orEmpty()
                                    } else {
                                        ""
                                    }
                                    val tierPillLabel = when (ytTier) {
                                        "PREMIUM" -> "Premium"
                                        "PREMIUM_LITE" -> "Lite"
                                        else -> null
                                    }
                                    if (tierPillLabel != null) {
                                        Box(
                                            modifier = Modifier
                                                .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(999.dp))
                                                .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                        ) {
                                            BasicText(
                                                text = tierPillLabel,
                                                style = GlassType.Badge.copy(
                                                    color = Color.White.copy(alpha = 0.90f),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Medium,
                                                ),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(4.dp))

                                    val visibleTabs = when {
                                        isExternalPlatform && activePlatform == OmniPlatform.YouTube ->
                                            listOf(MainTab.Home, MainTab.Shorts, MainTab.Search, MainTab.My, MainTab.Settings)
                                        isExternalPlatform ->
                                            listOf(MainTab.Home, MainTab.Search, MainTab.My, MainTab.Settings)
                                        else ->
                                            listOf(MainTab.Home, MainTab.Dynamic, MainTab.Bangumi, MainTab.Live, MainTab.Search, MainTab.My, MainTab.Settings)
                                    }
                                    visibleTabs.forEachIndexed { idx, tab ->
                                        NavRailItem(
                                            tab = tab,
                                            selected = activeTab == tab,
                                            itemWidth = railItemWidth,
                                            onClick = { activeTab = tab },
                                            modifier = Modifier
                                                .then(if (activeTab == tab) Modifier.focusRequester(navRailFocusRequester) else Modifier)
                                                .focusProperties {
                                                    left = FocusRequester.Cancel
                                                    if (idx == 0) up = FocusRequester.Cancel
                                                    if (idx == visibleTabs.lastIndex) down = FocusRequester.Cancel
                                                    if (activeTab == MainTab.Bangumi) right = contentFirstFocusRequester
                                                },
                                        )
                                    }
                                }
                            }
                        }
                    },
                )
            },
            overlay = { initialFocus ->
                val info = availableUpdate
                val upTarget = pendingUpSpace
                val channelTarget = pendingOmniChannel
                if (omniChannelOverlayOpen && channelTarget != null) {
                    OmniChannelPage(
                        mode = channelTarget.mode,
                        authorId = channelTarget.authorId,
                        initName = channelTarget.name,
                        initAvatar = channelTarget.avatar,
                        onBack = {
                            onDismissOmniChannel()
                            runCatching { navRailFocusRequester.requestFocus() }
                        },
                        onPlayOmniVideo = { item, queue ->
                            onDismissOmniChannel()
                            onPlayOmniVideo(item, queue)
                        },
                    )
                } else if (upOverlayOpen && upTarget != null) {
                    AerialUpChannelPage(
                        mid = upTarget.mid,
                        initName = upTarget.name,
                        initFace = upTarget.face,
                        onBack = onDismissUpSpace,
                        onPlayVideo = { card ->
                            onDismissUpSpace()
                            onPlayVideo(card)
                        },
                    )
                } else if (updateOverlayOpen && info != null) {
                    LaunchedEffect(info.tagName) {
                        withFrameNanos { }
                        withFrameNanos { }
                        runCatching { initialFocus.requestFocus() }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0x99000000)),
                        contentAlignment = Alignment.Center,
                    ) {
                        BiliGlassBackdropBox(
                            corner = 26.dp,
                            blurRadius = 26.dp,
                            shadowElevation = 24.dp,
                            modifier = Modifier
                                .widthIn(min = 420.dp, max = 560.dp)
                                .padding(24.dp)
                                .tvFocusGroup(TvFocusBoundary.All),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                BasicText(
                                    text = "發現新版本 ${info.tagName}",
                                    style = GlassType.Title,
                                )
                                val sizeLabel = AppUpdater.formatSize(info.sizeBytes).let {
                                    if (it.isNotEmpty()) " · $it" else ""
                                }
                                BasicText(
                                    text = "目前版本 v${BuildConfig.VERSION_NAME} · ${info.assetName}$sizeLabel",
                                    style = GlassType.Caption.copy(color = GlassPalette.SecondaryLabel),
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 180.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .verticalScroll(rememberScrollState())
                                        .padding(12.dp),
                                ) {
                                    BasicText(
                                        text = info.body,
                                        style = GlassType.Callout,
                                    )
                                }
                                val targetUrl = info.releaseHtmlUrl.ifBlank {
                                    "https://github.com/hobert03/GlassTV/releases/latest"
                                }
                                val hasApkAsset = info.downloadUrl.isNotBlank()
                                var showUrlFallback by remember(targetUrl) { mutableStateOf(!hasApkAsset) }
                                val qrBitmap = remember(targetUrl, showUrlFallback) {
                                    if (!showUrlFallback) null
                                    else runCatching {
                                        val size = 240
                                        val matrix = MultiFormatWriter().encode(
                                            targetUrl,
                                            BarcodeFormat.QR_CODE,
                                            size,
                                            size,
                                            mapOf(EncodeHintType.MARGIN to 1),
                                        )
                                        val pixels = IntArray(size * size)
                                        for (y in 0 until size) {
                                            val row = y * size
                                            for (x in 0 until size) {
                                                pixels[row + x] = if (matrix.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                                            }
                                        }
                                        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
                                            setPixels(pixels, 0, size, 0, 0, size, size)
                                        }
                                    }.getOrNull()
                                }
                                if (isDownloadingUpdate || downloadedApk != null) {
                                    val pct = (updateProgress * 100f).toInt().coerceIn(0, 100)
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color.White.copy(alpha = 0.16f)),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(if (downloadedApk != null) 1f else updateProgress.coerceIn(0f, 1f))
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(4.dp))
                                                    .background(GlassPalette.Accent),
                                            )
                                        }
                                        BasicText(
                                            text = if (downloadedApk != null) "下載完成，請點擊「立即安裝」" else "下載進度：$pct%",
                                            style = GlassType.Caption.copy(color = GlassPalette.SecondaryLabel),
                                        )
                                    }
                                }
                                if (!updateError.isNullOrBlank()) {
                                    BasicText(
                                        text = updateError.orEmpty(),
                                        style = GlassType.Caption.copy(color = GlassPalette.Red),
                                    )
                                }
                                if (showUrlFallback) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        BasicText(
                                            text = if (!hasApkAsset) "此版本未附帶 APK，請前往發布頁下載：" else "備用發布頁網址（可掃碼開啟）：",
                                            style = GlassType.Caption.copy(color = visualConfig.m3Tonal.onSurfaceVariant),
                                        )
                                        BasicText(
                                            text = targetUrl,
                                            style = GlassType.Caption.copy(color = visualConfig.m3Tonal.accent),
                                        )
                                        qrBitmap?.let { bmp ->
                                            Image(
                                                bitmap = bmp.asImageBitmap(),
                                                contentDescription = "GitHub Release QR Code",
                                                modifier = Modifier
                                                    .size(140.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color.White)
                                                    .padding(6.dp),
                                            )
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                                ) {
                                    GlassPillButton(
                                        text = "稍後",
                                        onClick = {
                                            downloadJob?.cancel()
                                            downloadJob = null
                                            isDownloadingUpdate = false
                                            showUpdateDialog = false
                                        },
                                    )
                                    if (showUrlFallback && !hasApkAsset) {
                                        GlassPillButton(
                                            text = "前往發布頁",
                                            selected = true,
                                            accentColor = GlassPalette.Accent,
                                            modifier = Modifier.focusRequester(initialFocus),
                                            onClick = {
                                                try {
                                                    val viewIntent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                    context.startActivity(viewIntent)
                                                    showUpdateDialog = false
                                                } catch (_: ActivityNotFoundException) {
                                                    updateError = "此裝置無可用瀏覽器，請掃碼或手動開啟上方網址"
                                                }
                                            },
                                        )
                                    } else {
                                        val primaryLabel = when {
                                            downloadedApk != null -> "立即安裝"
                                            isDownloadingUpdate -> "下載中 ${(updateProgress * 100f).toInt()}%"
                                            else -> "下載更新"
                                        }
                                        GlassPillButton(
                                            text = primaryLabel,
                                            selected = true,
                                            accentColor = GlassPalette.Accent,
                                            modifier = Modifier.focusRequester(initialFocus),
                                            onClick = {
                                                val ready = downloadedApk
                                                if (ready != null) {
                                                    runCatching { AppUpdater.installApk(context, ready) }
                                                        .onFailure {
                                                            updateError = it.message ?: "無法啟動安裝器"
                                                            showUrlFallback = true
                                                        }
                                                } else if (!isDownloadingUpdate) {
                                                    isDownloadingUpdate = true
                                                    updateError = null
                                                    updateProgress = 0f
                                                    downloadJob = updateScope.launch {
                                                        runCatching {
                                                            AppUpdater.downloadApk(context, info) { p ->
                                                                updateProgress = p
                                                            }
                                                        }.onSuccess { file ->
                                                            downloadedApk = file
                                                            isDownloadingUpdate = false
                                                            runCatching { AppUpdater.installApk(context, file) }
                                                                .onFailure {
                                                                    updateError = it.message ?: "無法啟動安裝器"
                                                                    showUrlFallback = true
                                                                }
                                                        }.onFailure { err ->
                                                            if (err !is kotlinx.coroutines.CancellationException) {
                                                                isDownloadingUpdate = false
                                                                updateError = "下載失敗：${err.message ?: "網路錯誤"}"
                                                                showUrlFallback = true
                                                            }
                                                        }
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
        )
        val pendingMainLogin = omniLoginTarget
        if (pendingMainLogin != null) {
            OmniLoginDialog(
                mode = pendingMainLogin.first,
                modeLabel = pendingMainLogin.second,
                onDismiss = { omniLoginTarget = null },
                onSuccess = {
                    omniLoginTarget = null
                    if (activePlatform == OmniPlatform.YouTube) {
                        omniReady = false
                        omniStarting = true
                        updateScope.launch {
                            val cfg = withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
                            omniReady = cfg != null && cfg.error.isBlank()
                            omniStarting = false
                        }
                    }
                },
            )
        }
    }
}

@Composable
private fun NavRailItem(
    tab: MainTab,
    selected: Boolean,
    itemWidth: androidx.compose.ui.unit.Dp = 78.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.08f else 1f,
        animationSpec = spring(dampingRatio = 0.74f, stiffness = 500f),
        label = "railScale",
    )
    val visualConfig = LocalBiliGlassVisualConfig.current
    val isExpressive = visualConfig.effectiveTier == RenderEffectTier.PRESET_ANIM
    val m3 = visualConfig.m3Tonal
    val bg by animateColorAsState(
        targetValue = when {
            focused && isExpressive -> m3.surfaceHigh
            focused -> GlassPalette.Focus
            selected && isExpressive -> m3.pillActiveContainer
            selected -> if (visualConfig.isDark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.72f)
            else -> Color.Transparent
        },
        animationSpec = tween(150),
        label = "railBg",
    )
    val fg = when {
        focused && isExpressive -> m3.onSurface
        focused -> GlassPalette.OnFocus
        selected && isExpressive -> m3.pillActiveContent
        selected -> GlassPalette.Label
        else -> GlassPalette.SecondaryLabel
    }

    Column(
        modifier = modifier
            .width(itemWidth)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlassSurface(
                corner = if (isExpressive) 20.dp else 18.dp,
                fillColor = bg,
                focused = focused,
            )
            .tvInteractive(interaction, onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        GlassGlyph(tab.icon, tint = fg, size = 19.dp)
        BasicText(
            text = stringResource(tab.labelRes),
            style = GlassType.Caption.copy(color = fg),
            maxLines = 1,
        )
    }
}
