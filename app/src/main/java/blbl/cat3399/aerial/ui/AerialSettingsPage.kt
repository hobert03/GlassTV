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
fun SettingsPage(
    ambientEnabled: Boolean,
    onAmbientChanged: (Boolean) -> Unit,
    visualStyle: GlassVisualStyle,
    onVisualStyleChanged: (GlassVisualStyle) -> Unit,
    themeMode: GlassThemeMode,
    onThemeModeChanged: (GlassThemeMode) -> Unit,
    glassThemeStyle: BiliGlassThemeStyle = BiliGlassThemeStyle.LIQUID_LIGHT,
    onGlassThemeStyleChanged: (BiliGlassThemeStyle) -> Unit = {},
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
    checkingUpdate: Boolean = false,
    updateStatusText: String? = null,
    onCheckUpdate: () -> Unit = {},
) {
    val context = LocalContext.current
    val deviceSnap = remember { DeviceProfileEngine.getSnapshot(context) }
    val chip = remember { ChipsetProfile.probe(context, forceRefresh = true) }
    val caps = remember { AerialDolbyRenderersFactory.probeCapabilities(context) }
    var hdrProfile by remember { mutableStateOf(HdrCompatEngine.peekCachedProfile() ?: HdrDeviceProfile.SafeSdrFallback) }
    LaunchedEffect(Unit) {
        hdrProfile = HdrCompatEngine.probeOnce(context)
    }
    var dolbyMode by remember { mutableStateOf(AerialPrefs.getDolbyDecoderMode(context)) }
    var dvPolicy by remember { mutableStateOf(AerialPrefs.getDolbyVisionPolicy(context)) }
    var prefAudio by remember { mutableIntStateOf(AerialPrefs.preferredAudioId()) }
    var prefQn by remember { mutableIntStateOf(AerialPrefs.preferredQn()) }
    var prefCodec by remember { mutableStateOf(AerialPrefs.getPreferredCodecMode(context)) }
    var danmakuOn by remember { mutableStateOf(AerialPrefs.danmakuEnabled()) }
    var dmOpacity by remember { mutableStateOf(AerialPrefs.getDanmakuOpacity(context)) }
    var dmFontSp by remember { mutableStateOf(AerialPrefs.getDanmakuFontSizeSp(context)) }
    var wsolaOn by remember { mutableStateOf(AerialPrefs.isWsolaEnabled(context)) }
    var autoNext by remember { mutableStateOf(AerialPrefs.isAutoPlayNextEnabled(context)) }
    var singleLoop by remember { mutableStateOf(AerialPrefs.isSingleLoopEnabled(context)) }
    var matchFps by remember { mutableStateOf(AerialPrefs.isMatchFrameRateEnabled(context)) }
    var cacheMbText by remember { mutableStateOf(String.format(java.util.Locale.US, "%.1f MB", BiliImageCache.cacheUsageMb())) }

    val scrollState = rememberScrollState()
    val scrollScope = rememberCoroutineScope()
    val labelColor = LocalBiliGlassVisualConfig.current.m3Tonal.onSurfaceVariant
    val isExpressive = glassThemeStyle.isGapps
    val cardGap = if (isExpressive) 2.dp else 14.dp

    TvScrollableSettingsColumn(
        scrollState = scrollState,
        contentPadding = PaddingValues(start = 108.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(cardGap),
        boundary = TvFocusBoundary(trapUp = true, trapDown = true, trapRight = true),
        modifier = Modifier.fillMaxSize(),
    ) {
        BasicText("設定 · BiliGlass 全晶片版", style = GlassType.LargeTitle)

        // Universal Multi-Chip Hardware, DeviceTier & HDR/Dolby Diagnostics Card
        GlassSurface(
            corner = 20.dp,
            fillColor = GlassPalette.Glass,
            accentBorder = if (caps.canDecodeDolbyAtmos) GlassPalette.DolbyGold else GlassPalette.Accent,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val hdrTierLabel = when (hdrProfile.capabilityTier) {
                DisplayHdrCapabilityTier.DUAL_DOLBY_VISION -> "雙杜比就緒 (DV)"
                DisplayHdrCapabilityTier.HDR10_ONLY -> "HDR10 / HLG（DV P8 自動轉 HEVC Main10）"
                DisplayHdrCapabilityTier.SDR_ONLY -> "SDR 直出"
            }
            val liveVisualCfg = LocalBiliGlassVisualConfig.current
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassGlyph(GlassIcon.Dolby, GlassPalette.DolbyGold, size = 22.dp)
                    BasicText("晶片硬件能力與杜比引擎檢測", style = GlassType.Title)
                    Spacer(Modifier.weight(1f))
                    GlassBadge(
                        text = deviceSnap.tier.labelHk,
                        bgColor = GlassPalette.FillStrong,
                        textColor = GlassPalette.Accent,
                    )
                    GlassBadge(
                        text = if (caps.canDecodeDolbyAtmos) "杜比已就緒" else "標準音訊",
                        bgColor = if (caps.canDecodeDolbyAtmos) GlassPalette.DolbyBg else GlassPalette.FillStrong,
                        textColor = if (caps.canDecodeDolbyAtmos) GlassPalette.DolbyGold else GlassPalette.Label,
                        borderColor = if (caps.canDecodeDolbyAtmos) GlassPalette.DolbyGold else null,
                    )
                }
                BasicText(
                    text = buildString {
                        append("識別機型：${deviceSnap.manufacturer} ${deviceSnap.model} · SoC：${deviceSnap.socModel} (${deviceSnap.totalRamMb} MB)\n")
                        append("分級：${deviceSnap.tier.name} · 顯示 HDR：$hdrTierLabel\n")
                        append("視覺管線：${liveVisualCfg.effectiveTier.name} (API ${android.os.Build.VERSION.SDK_INT}) · Backdrop=${if (liveVisualCfg.effectiveTier == RenderEffectTier.REALTIME_GLASS && android.os.Build.VERSION.SDK_INT >= 33) "ON" else "OFF"}\n")
                        append(chip.hardwareSummaryHk)
                        append("\n系統 E-AC-3 解碼：${caps.systemEac3CodecName ?: "無"} · 內置 FFmpeg：${if (caps.ffmpegSupportsEac3) "可用 (${chip.primaryAbi})" else "不可用"}")
                    },
                    style = GlassType.Callout,
                )
            }
        }

        // Group 1: 外觀與視覺
        SettingsSectionHeader("外觀與視覺", "主題風格、動態背景與視覺管線")
        SettingsCard(
            title = "視覺主題與明暗",
            subtitle = "支援「液態玻璃 · 淺色 / 深色」與「GM3 Expressive 純實底零模糊連體圓角卡片」",
            groupIndex = 0,
            groupCount = 1,
            onFocused = { scrollScope.launch { scrollState.animateScrollTo(0) } },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("視覺主題", style = GlassType.Caption.copy(color = labelColor))
                    BiliGlassThemeStyle.entries.forEach { st ->
                        GlassPillButton(
                            text = st.labelHk,
                            selected = glassThemeStyle == st,
                            accentColor = GlassPalette.Accent,
                            onClick = {
                                AerialPrefs.setBiliGlassThemeStyle(context, st)
                                onGlassThemeStyleChanged(st)
                            },
                            modifier = Modifier.focusProperties {
                                up = FocusRequester.Cancel
                            },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("明暗細節", style = GlassType.Caption.copy(color = labelColor))
                    GlassThemeMode.entries.forEach { tm ->
                        GlassPillButton(
                            text = tm.labelHk,
                            selected = themeMode == tm,
                            accentColor = GlassPalette.Accent,
                            onClick = {
                                AerialPrefs.setThemeMode(context, tm)
                                onThemeModeChanged(tm)
                            },
                        )
                    }
                    GlassPillButton(
                        text = if (ambientEnabled && visualStyle == GlassVisualStyle.LIQUID_GLASS) "動態背景：開" else "動態背景：關",
                        selected = ambientEnabled && visualStyle == GlassVisualStyle.LIQUID_GLASS,
                        accentColor = GlassPalette.Accent,
                        onClick = {
                            val next = !ambientEnabled
                            AerialPrefs.setAmbientBackdropEnabled(context, next)
                            onAmbientChanged(next)
                        },
                    )
                }
            }
        }

        // Group 2: 播放與音訊解碼
        SettingsSectionHeader("播放與音訊解碼", "杜比全景聲、HDR / DV 策略、畫質編碼與彈幕偏好")
        SettingsCard(
            title = "杜比全景聲解碼引擎",
            subtitle = dolbyMode.descHk,
            groupIndex = 0,
            groupCount = 6,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DolbyDecoderMode.entries.forEach { mode ->
                    GlassPillButton(
                        text = mode.labelHk,
                        selected = dolbyMode == mode,
                        accentColor = GlassPalette.DolbyGold,
                        onClick = {
                            dolbyMode = mode
                            AerialPrefs.setDolbyDecoderMode(context, mode)
                        },
                    )
                }
            }
        }

        // Dolby Vision Policy (auto-adapts across Snapdragon / MediaTek / Shield / TV / Amlogic)
        val dvHint = when {
            chip.isKnownUbootDvLocked -> "偵測到此機型 U-Boot 鎖定杜比視界，自動模式會優先選 4K HDR10 避免報錯"
            chip.hasHwDolbyVision -> "偵測到此晶片支援硬件杜比視界解碼，自動模式已開啟杜比視界支援"
            else -> "偵測到此晶片無獨立杜比視界解碼器，自動模式會以 4K / HDR10 硬件解碼播放"
        }
        SettingsCard(title = "杜比視界（Dolby Vision）策略", subtitle = dvHint, groupIndex = 1, groupCount = 6) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DolbyVisionPolicy.entries.forEach { pol ->
                    GlassPillButton(
                        text = pol.labelHk,
                        selected = dvPolicy == pol,
                        accentColor = GlassPalette.DolbyGold,
                        onClick = {
                            dvPolicy = pol
                            AerialPrefs.setDolbyVisionPolicy(context, pol)
                        },
                    )
                }
            }
        }

        // Preferred Audio Track
        SettingsCard(title = "默認音質偏好", subtitle = "選擇「杜比全景聲 (30250)」會於影片提供杜比音軌時自動優先啟用", groupIndex = 2, groupCount = 6) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    30250 to "杜比全景聲",
                    30251 to "Hi-Res 無損",
                    30280 to "192K 高品質",
                    30232 to "132K 標準",
                ).forEach { (id, label) ->
                    GlassPillButton(
                        text = label,
                        selected = prefAudio == id,
                        accentColor = if (id == 30250) GlassPalette.DolbyGold else GlassPalette.Accent,
                        onClick = {
                            prefAudio = id
                            AerialPrefs.setPreferredAudioId(id)
                        },
                    )
                }
            }
        }

        // Preferred Video Quality
        SettingsCard(title = "默認畫質偏好", subtitle = "會配合晶片硬件解碼上限自動匹配最高流暢畫質，失敗自動降級唔卡頓", groupIndex = 3, groupCount = 6) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    126 to "杜比視界",
                    125 to "HDR 真彩",
                    120 to "4K 超清",
                    116 to "1080P60",
                    112 to "1080P+",
                    80 to "1080P",
                    64 to "720P",
                ).forEach { (qn, label) ->
                    GlassPillButton(
                        text = label,
                        selected = prefQn == qn,
                        accentColor = if (qn == 126) GlassPalette.DolbyGold else GlassPalette.Accent,
                        onClick = {
                            prefQn = qn
                            AerialPrefs.setPreferredQn(qn)
                        },
                    )
                }
            }
        }

        // Smart Video Codec Preference
        SettingsCard(
            title = "影片編碼偏好（全晶片適配）",
            subtitle = "「自動智能」會按晶片實測硬件能力優先 HEVC / AV1 硬解，跳過無硬解嘅軟解編碼防止掉幀",
            groupIndex = 4,
            groupCount = 6,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("AUTO" to "自動智能", "HEVC" to "HEVC", "AV1" to "AV1", "AVC" to "AVC 相容").forEach { (code, label) ->
                    GlassPillButton(
                        text = label,
                        selected = prefCodec == code,
                        accentColor = GlassPalette.Accent,
                        onClick = {
                            prefCodec = code
                            AerialPrefs.setPreferredCodecMode(context, code)
                        },
                    )
                }
            }
        }

        // Playback & Danmaku Defaults
        SettingsCard(title = "播放體驗與彈幕偏好", subtitle = "支援斷點續播、自動連播下一 P、WSOLA 浮點倍速、分段彈幕及電視無縫幀率匹配", groupIndex = 5, groupCount = 6) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassPillButton(
                        text = if (autoNext) "自動連播下一個：開" else "自動連播下一個：關",
                        selected = autoNext,
                        accentColor = GlassPalette.Accent,
                        onClick = {
                            autoNext = !autoNext
                            AerialPrefs.setAutoPlayNextEnabled(context, autoNext)
                        },
                    )
                    GlassPillButton(
                        text = if (singleLoop) "單片循環播放：開" else "單片循環播放：關",
                        selected = singleLoop,
                        accentColor = GlassPalette.Accent,
                        onClick = {
                            singleLoop = !singleLoop
                            AerialPrefs.setSingleLoopEnabled(context, singleLoop)
                        },
                    )
                    GlassPillButton(
                        text = if (matchFps) "自動幀率匹配：開" else "自動幀率匹配：關",
                        selected = matchFps,
                        accentColor = GlassPalette.Accent,
                        onClick = {
                            matchFps = !matchFps
                            AerialPrefs.setMatchFrameRateEnabled(context, matchFps)
                        },
                    )
                    GlassPillButton(
                        text = if (wsolaOn) "WSOLA 浮點倍速：開" else "WSOLA 浮點倍速：關",
                        selected = wsolaOn,
                        accentColor = GlassPalette.Green,
                        onClick = {
                            wsolaOn = !wsolaOn
                            AerialPrefs.setWsolaEnabled(context, wsolaOn)
                        },
                    )
                    GlassPillButton(
                        text = if (danmakuOn) "默認彈幕：開" else "默認彈幕：關",
                        selected = danmakuOn,
                        accentColor = GlassPalette.BiliPink,
                        onClick = {
                            danmakuOn = !danmakuOn
                            AerialPrefs.setDanmakuEnabled(danmakuOn)
                        },
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("彈幕透明度", style = GlassType.Caption.copy(color = labelColor))
                    listOf(0.5f to "50%", 0.7f to "70%", 0.85f to "85%", 1.0f to "100%").forEach { (v, lbl) ->
                        GlassPillButton(
                            text = lbl,
                            selected = kotlin.math.abs(dmOpacity - v) < 0.05f,
                            accentColor = GlassPalette.BiliPink,
                            onClick = {
                                dmOpacity = v
                                AerialPrefs.setDanmakuOpacity(context, v)
                            },
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    BasicText("字號", style = GlassType.Caption.copy(color = labelColor))
                    listOf(16f to "小", 18f to "標準", 22f to "大").forEach { (v, lbl) ->
                        GlassPillButton(
                            text = lbl,
                            selected = kotlin.math.abs(dmFontSp - v) < 0.5f,
                            accentColor = GlassPalette.BiliPink,
                            onClick = {
                                dmFontSp = v
                                AerialPrefs.setDanmakuFontSizeSp(context, v)
                            },
                        )
                    }
                }
            }
        }

        // Group 3: 系統與更新
        SettingsSectionHeader("系統與更新", "版本更新、快取管理、推薦配置與帳號登入")
        SettingsCard(
            title = "帳號與版本",
            subtitle = "當前版本 v${BuildConfig.VERSION_NAME} · 全架構通吃（arm64-v8a / armeabi-v7a / x86_64）· 支援手機、平板、Android TV 與各品牌盒子",
            groupIndex = 0,
            groupCount = 1,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassPillButton(
                        text = if (checkingUpdate) "檢查更新中..." else "檢查更新",
                        accentColor = GlassPalette.Green,
                        onClick = { if (!checkingUpdate) onCheckUpdate() },
                        modifier = Modifier.focusProperties { down = FocusRequester.Cancel },
                    )
                    GlassPillButton(
                        text = "清除圖片快取 ($cacheMbText)",
                        onClick = {
                            BiliImageCache.clearCache()
                            cacheMbText = "0.0 MB"
                        },
                        modifier = Modifier.focusProperties { down = FocusRequester.Cancel },
                    )
                    GlassPillButton(
                        text = "一鍵恢復本機推薦配置",
                        accentColor = GlassPalette.Accent,
                        onClick = {
                            AerialPrefs.restoreDeviceRecommendedDefaults(context)
                            dolbyMode = AerialPrefs.getDolbyDecoderMode(context)
                            dvPolicy = AerialPrefs.getDolbyVisionPolicy(context)
                            onVisualStyleChanged(AerialPrefs.getVisualStyle(context))
                            onThemeModeChanged(AerialPrefs.getThemeMode(context))
                            onAmbientChanged(AerialPrefs.isAmbientBackdropEnabled(context))
                        },
                        modifier = Modifier.focusProperties { down = FocusRequester.Cancel },
                    )
                    GlassPillButton(
                        text = "掃碼登入 / 切換帳號",
                        accentColor = GlassPalette.BiliPink,
                        onClick = onOpenLogin,
                        modifier = Modifier.focusProperties { down = FocusRequester.Cancel },
                    )
                    GlassPillButton(
                        text = "清除登入 Cookie",
                        accentColor = GlassPalette.Red,
                        onClick = onLogout,
                        modifier = Modifier.focusProperties { down = FocusRequester.Cancel },
                    )
                }
                if (!updateStatusText.isNullOrBlank()) {
                    BasicText(
                        text = updateStatusText,
                        style = GlassType.Caption.copy(color = GlassPalette.SecondaryLabel),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String, subtitle: String) {
    val visualConfig = LocalBiliGlassVisualConfig.current
    Column(
        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp, start = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BasicText(
            text = title,
            style = GlassType.Title.copy(color = visualConfig.m3Tonal.accent),
        )
        BasicText(
            text = subtitle,
            style = GlassType.Caption.copy(color = GlassPalette.SecondaryLabel),
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String,
    groupIndex: Int = 0,
    groupCount: Int = 1,
    onFocused: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    val visualConfig = LocalBiliGlassVisualConfig.current
    val isExpressive = visualConfig.effectiveTier == RenderEffectTier.PRESET_ANIM
    val cardMod = Modifier
        .fillMaxWidth()
        .onFocusChanged { state ->
            if (state.hasFocus && onFocused != null) {
                onFocused()
            }
        }
        .tvBringIntoViewOnFocus(bringIntoViewRequester)
        .focusGroup()

    if (isExpressive) {
        val shape = if (groupCount > 1) expressiveGroupShape(groupIndex, groupCount) else RoundedCornerShape(22.dp)
        Box(
            modifier = cardMod
                .background(visualConfig.m3Tonal.surfaceContainer, shape),
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BasicText(title, style = GlassType.Headline.copy(color = visualConfig.m3Tonal.onSurface))
                BasicText(subtitle, style = GlassType.Callout.copy(color = visualConfig.m3Tonal.onSurfaceVariant))
                content()
            }
        }
    } else {
        GlassSurface(
            corner = 20.dp,
            fillColor = GlassPalette.Glass,
            modifier = cardMod,
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BasicText(title, style = GlassType.Headline)
                BasicText(subtitle, style = GlassType.Callout)
                content()
            }
        }
    }
}

