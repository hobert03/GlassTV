package blbl.cat3399.aerial.ui

import android.app.Activity
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import blbl.cat3399.BlblApp
import blbl.cat3399.BuildConfig
import blbl.cat3399.R
import blbl.cat3399.aerial.audio.AerialDolbyRenderersFactory
import blbl.cat3399.aerial.audio.AudioDspPolicy
import blbl.cat3399.aerial.render.HdrPeakNits
import blbl.cat3399.aerial.audio.DolbyDecoderMode
import blbl.cat3399.aerial.audio.DolbyVisionPolicy
import blbl.cat3399.aerial.glass.GlassThemeMode
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.GlassVisualStyle
import blbl.cat3399.aerial.glass.ImageCacheCleaner
import blbl.cat3399.core.device.DeviceProfileEngine
import blbl.cat3399.omni.OmniAuthStatus
import blbl.cat3399.omni.OmniCoreClient
import blbl.cat3399.omni.OmniCoreManager
import blbl.cat3399.omni.OmniLoginDialog
import blbl.cat3399.player.hdr.DisplayHdrCapabilityTier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import blbl.cat3399.player.hdr.HdrCompatEngine
import blbl.cat3399.player.hdr.HdrDeviceProfile
import blbl.cat3399.ui.foundation.TvFocusBoundary
import blbl.cat3399.ui.foundation.tvFocusGroup
import blbl.cat3399.ui.theme.AccentColorStyle
import blbl.cat3399.ui.theme.BiliGlassThemeStyle
import blbl.cat3399.ui.theme.LocalBiliGlassVisualConfig
import blbl.cat3399.ui.theme.RenderEffectTier

private enum class SettingsCategory(
    @StringRes val labelRes: Int,
    @StringRes val summaryRes: Int,
) {
    GENERAL(R.string.settings_cat_general, R.string.settings_cat_general_summary),
    APPEARANCE(R.string.settings_cat_appearance, R.string.settings_cat_appearance_summary),
    PLAYBACK(R.string.settings_cat_playback, R.string.settings_cat_playback_summary),
    SYSTEM(R.string.settings_cat_system, R.string.settings_cat_system_summary),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterDetailSettingsPage(
    ambientEnabled: Boolean,
    onAmbientChanged: (Boolean) -> Unit,
    onVisualStyleChanged: (GlassVisualStyle) -> Unit,
    onThemeModeChanged: (GlassThemeMode) -> Unit,
    glassThemeStyle: BiliGlassThemeStyle,
    onGlassThemeStyleChanged: (BiliGlassThemeStyle) -> Unit,
    accentColorStyle: AccentColorStyle = AccentColorStyle.DEFAULT,
    onAccentColorStyleChanged: (AccentColorStyle) -> Unit = {},
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
    isOmniCore: Boolean = false,
    enabledPlatforms: Set<String> = AerialPrefs.ALL_PLATFORMS.toSet(),
    onEnabledPlatformsChanged: (Set<String>) -> Unit = {},
    onOmniAuthChanged: () -> Unit = {},
    checkingUpdate: Boolean,
    updateStatusText: String?,
    onCheckUpdate: () -> Unit,
    onLanguageChanged: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val visualConfig = LocalBiliGlassVisualConfig.current
    val m3 = visualConfig.m3Tonal
    val isGapps = glassThemeStyle.isGapps

    var selectedCat by remember { mutableStateOf(SettingsCategory.GENERAL) }
    val leftFocusRequesters = remember { SettingsCategory.entries.associateWith { FocusRequester() } }
    val rightFirstFocus = remember { FocusRequester() }

    val deviceSnap = remember { DeviceProfileEngine.getSnapshot(context) }
    val glassWhitelisted = remember { DeviceProfileEngine.isGlassWhitelisted(deviceSnap.tier) }
    var glassForceUnlock by remember { mutableStateOf(AerialPrefs.isGlassForceUnlocked(context)) }
    val glassAllowed = glassWhitelisted || glassForceUnlock
    var hdmiPassthrough by remember { mutableStateOf(AerialPrefs.isHdmiPassthroughEnabled(context)) }
    var upmixMode by remember { mutableStateOf(AerialPrefs.getUpmixMode(context)) }
    var sdrToHdr by remember { mutableStateOf(AerialPrefs.isSdrToHdrEnabled(context)) }
    var hdrPeakMode by remember { mutableStateOf(AerialPrefs.getHdrPeakNitsMode(context)) }
    var hdrManualNits by remember { mutableStateOf(AerialPrefs.getHdrManualPeakNits(context)) }
    var frameInterp by remember { mutableStateOf(AerialPrefs.isFrameInterpolationEnabled(context)) }
    val edidNits = remember { HdrPeakNits.edidPeakNits(context) }
    var showNitsDialog by remember { mutableStateOf(false) }
    val caps = remember { AerialDolbyRenderersFactory.probeCapabilities(context) }
    var hdrProfile by remember { mutableStateOf(HdrCompatEngine.peekCachedProfile() ?: HdrDeviceProfile.SafeSdrFallback) }
    LaunchedEffect(Unit) {
        hdrProfile = HdrCompatEngine.probeOnce(context)
    }

    var currentLanguage by remember { mutableStateOf(AerialPrefs.getAppLanguage(context)) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var imageCacheBytes by remember { mutableLongStateOf(0L) }
    var cleaningCache by remember { mutableStateOf(false) }
    var cacheClearedHint by remember { mutableStateOf(false) }

    LaunchedEffect(selectedCat) {
        if (selectedCat == SettingsCategory.GENERAL) {
            imageCacheBytes = withContext(Dispatchers.IO) {
                ImageCacheCleaner.calculateDiskCacheBytes(context)
            }
        }
    }

    var dolbyMode by remember { mutableStateOf(AerialPrefs.getDolbyDecoderMode(context)) }
    var dvPolicy by remember { mutableStateOf(AerialPrefs.getDolbyVisionPolicy(context)) }
    var prefQn by remember { mutableIntStateOf(AerialPrefs.preferredQn()) }
    var prefCodec by remember { mutableStateOf(AerialPrefs.getPreferredCodecMode(context)) }
    var autoNext by remember { mutableStateOf(AerialPrefs.isAutoPlayNextEnabled(context)) }
    var singleLoop by remember { mutableStateOf(AerialPrefs.isSingleLoopEnabled(context)) }

    val activeLeftFocus = leftFocusRequesters[selectedCat] ?: leftFocusRequesters.values.first()
    val rightScroll = rememberScrollState()

    val outerContainer: @Composable (Modifier, @Composable () -> Unit) -> Unit = { mod, content ->
        if (isGapps) {
            Box(
                modifier = mod
                    .clip(RoundedCornerShape(24.dp))
                    .background(m3.surfaceContainer),
            ) { content() }
        } else {
            // Lightweight translucent surface (never calls BiliGlassBackdropBox inside the main
            // BiliGlassBackdropHost backdrop slot, eliminating any RenderNode cycle).
            val glassTint = if (m3.isDark) {
                Color(0xFF141820).copy(alpha = 0.56f)
            } else {
                Color.White.copy(alpha = 0.62f)
            }
            val glassRim = if (m3.isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.85f)
            Box(
                modifier = mod
                    .clip(RoundedCornerShape(24.dp))
                    .background(glassTint)
                    .border(1.dp, glassRim, RoundedCornerShape(24.dp)),
            ) { content() }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 104.dp, end = 32.dp, top = 24.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Left Rail Navigation Island (260.dp wide)
            outerContainer(
                Modifier
                    .width(260.dp)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BasicText(
                        text = stringResource(R.string.settings_title),
                        style = GlassType.LargeTitle.copy(
                            color = m3.onSurface,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    BasicText(
                        text = stringResource(R.string.app_name),
                        style = GlassType.Caption.copy(
                            color = m3.onSurfaceVariant,
                            fontSize = 13.sp,
                        ),
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsCategory.entries.forEach { cat ->
                        val isSelected = selectedCat == cat
                        val interaction = remember { MutableInteractionSource() }
                        val focused by interaction.collectIsFocusedAsState()
                        val scale by animateFloatAsState(
                            targetValue = if (focused) 1.02f else 1f,
                            animationSpec = tween(140),
                            label = "catScale",
                        )
                        LaunchedEffect(focused) {
                            if (focused && selectedCat != cat) {
                                selectedCat = cat
                            }
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .heightIn(min = 52.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(if (isSelected) m3.pillActiveContainer else Color.Transparent)
                                .then(
                                    if (focused) Modifier.border(2.dp, m3.pillFocusedBorder, RoundedCornerShape(999.dp))
                                    else Modifier,
                                )
                                .focusRequester(leftFocusRequesters[cat]!!)
                                .focusProperties {
                                    right = rightFirstFocus
                                }
                                .focusable(interactionSource = interaction)
                                .onPreviewKeyEvent { ev ->
                                    if (ev.type == KeyEventType.KeyDown &&
                                        (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                                    ) {
                                        selectedCat = cat
                                        runCatching { rightFirstFocus.requestFocus() }
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .clickable(interactionSource = interaction, indication = null) {
                                    selectedCat = cat
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            BasicText(
                                text = stringResource(cat.labelRes),
                                style = GlassType.Body.copy(
                                    color = if (isSelected) m3.pillActiveContent else m3.onSurface,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // Right Detail Panel (weight(1f), maxWidth 860.dp)
            outerContainer(
                Modifier
                    .weight(1f)
                    .widthIn(max = 860.dp)
                    .fillMaxHeight(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rightScroll)
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    BasicText(
                        text = stringResource(selectedCat.labelRes),
                        style = GlassType.Title.copy(
                            color = m3.onSurface,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    BasicText(
                        text = stringResource(selectedCat.summaryRes),
                        style = GlassType.Caption.copy(color = m3.onSurfaceVariant),
                    )
                    Spacer(Modifier.height(4.dp))

                    when (selectedCat) {
                        SettingsCategory.GENERAL -> {
                            SettingsInnerCard(
                                title = stringResource(R.string.settings_language_title),
                                subtitle = stringResource(R.string.settings_language_subtitle),
                                isGapps = isGapps,
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SettingsRadioPill(
                                        text = LocaleHelper.displayLabel(currentLanguage),
                                        selected = true,
                                        modifier = Modifier
                                            .focusRequester(rightFirstFocus)
                                            .focusProperties { left = activeLeftFocus },
                                        onClick = { showLanguageDialog = true },
                                    )
                                }
                            }

                            val cacheUsageText = ImageCacheCleaner.formatUsage(imageCacheBytes)
                            SettingsInnerCard(
                                title = "${stringResource(R.string.settings_image_cache_title)}  ($cacheUsageText)",
                                subtitle = if (cacheClearedHint) {
                                    stringResource(R.string.settings_image_cache_cleared)
                                } else {
                                    stringResource(R.string.settings_image_cache_subtitle)
                                },
                                isGapps = isGapps,
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SettingsRadioPill(
                                        text = if (cleaningCache) {
                                            "…"
                                        } else {
                                            "${stringResource(R.string.settings_image_cache_clear_btn)} ($cacheUsageText)"
                                        },
                                        selected = false,
                                        modifier = Modifier.focusProperties { left = activeLeftFocus },
                                        onClick = {
                                            if (cleaningCache) return@SettingsRadioPill
                                            cleaningCache = true
                                            cacheClearedHint = false
                                            scope.launch {
                                                withContext(Dispatchers.IO) {
                                                    ImageCacheCleaner.clearAll(context)
                                                }
                                                imageCacheBytes = withContext(Dispatchers.IO) {
                                                    ImageCacheCleaner.calculateDiskCacheBytes(context)
                                                }
                                                cleaningCache = false
                                                cacheClearedHint = true
                                            }
                                        },
                                    )
                                }
                            }
                            SettingsInnerCard(
                                title = "平台組合（4 選 N）",
                                subtitle = "自由勾選要顯示的平台（至少保留 1 個）。關閉 YouTube 時不會載入 Go Core，記憶體開銷為零。",
                                isGapps = isGapps,
                            ) {
                                val platformOptions = listOf(
                                    AerialPrefs.PLATFORM_BILIBILI to "B 站",
                                    AerialPrefs.PLATFORM_YOUTUBE to "YouTube",
                                    AerialPrefs.PLATFORM_DOUYIN to "抖音",
                                    AerialPrefs.PLATFORM_HONGGUO to "紅果短劇",
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    platformOptions.forEach { (pid, label) ->
                                        val isOn = pid in enabledPlatforms
                                        SettingsRadioPill(
                                            text = if (isOn) "✓ $label" else label,
                                            selected = isOn,
                                            modifier = Modifier.focusProperties { left = activeLeftFocus },
                                            onClick = {
                                                val next = enabledPlatforms.toMutableSet()
                                                if (isOn) {
                                                    if (next.size <= 1) return@SettingsRadioPill
                                                    next.remove(pid)
                                                } else {
                                                    next.add(pid)
                                                }
                                                val saved = AerialPrefs.setEnabledPlatforms(context, next)
                                                onEnabledPlatformsChanged(saved)
                                            },
                                        )
                                    }
                                }
                            }
                        }

                        SettingsCategory.APPEARANCE -> {
                            SettingsInnerCard(title = "外觀主題", subtitle = glassThemeStyle.descHk, isGapps = isGapps) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    BiliGlassThemeStyle.entries.filter { glassAllowed || it.isGapps }.forEachIndexed { idx, st ->
                                        SettingsRadioPill(
                                            text = st.labelHk,
                                            selected = glassThemeStyle == st,
                                            modifier = Modifier
                                                .then(if (idx == 0) Modifier.focusRequester(rightFirstFocus) else Modifier)
                                                .then(if (idx == 0) Modifier.focusProperties { left = activeLeftFocus } else Modifier),
                                            onClick = {
                                                AerialPrefs.setBiliGlassThemeStyle(context, st)
                                                onGlassThemeStyleChanged(st)
                                                onThemeModeChanged(AerialPrefs.getThemeMode(context))
                                                onVisualStyleChanged(AerialPrefs.getVisualStyle(context))
                                                onAmbientChanged(AerialPrefs.isAmbientBackdropEnabled(context))
                                            },
                                        )
                                    }
                                }
                            }

                            SettingsSwitchCard(
                                title = "進階：強制解鎖液態玻璃",
                                subtitle = if (glassWhitelisted) {
                                    "本機為白名單晶片，液態玻璃已預設開放"
                                } else {
                                    "本機非白名單晶片，預設鎖定液態玻璃以保流暢；解鎖後可能卡頓"
                                },
                                checked = glassAllowed,
                                enabled = !glassWhitelisted,
                                isGapps = isGapps,
                                leftFocus = activeLeftFocus,
                                onToggle = {
                                    if (!glassWhitelisted) {
                                        glassForceUnlock = !glassForceUnlock
                                        AerialPrefs.setGlassForceUnlocked(context, glassForceUnlock)
                                        val cur = AerialPrefs.getBiliGlassThemeStyle(context)
                                        AerialPrefs.setBiliGlassThemeStyle(context, cur)
                                        onGlassThemeStyleChanged(cur)
                                        onThemeModeChanged(AerialPrefs.getThemeMode(context))
                                        onVisualStyleChanged(AerialPrefs.getVisualStyle(context))
                                        onAmbientChanged(AerialPrefs.isAmbientBackdropEnabled(context))
                                    }
                                },
                            )

                            SettingsInnerCard(
                                title = "色彩風格",
                                subtitle = "套用至選中膠囊、開關軌道與焦點外框（即時生效）",
                                isGapps = isGapps,
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    AccentColorStyle.entries.forEachIndexed { idx, acc ->
                                        val dotColor = if (m3.isDark) acc.swatchDark else acc.swatchLight
                                        SettingsRadioPill(
                                            text = acc.labelHk,
                                            selected = accentColorStyle == acc,
                                            leadingDotColor = dotColor,
                                            modifier = if (idx == 0) Modifier.focusProperties { left = activeLeftFocus } else Modifier,
                                            onClick = {
                                                AerialPrefs.setAccentColorStyle(context, acc)
                                                onAccentColorStyleChanged(acc)
                                            },
                                        )
                                    }
                                }
                            }

                            val ambientSubtitle = if (isGapps) {
                                "類 GApps 主題採用純實底分層，已停用動態背景"
                            } else {
                                "依據當前焦點海報動態暈染背景色彩（僅 Liquid Glass 模式支援）"
                            }
                            SettingsSwitchCard(
                                title = "動態背景",
                                subtitle = ambientSubtitle,
                                checked = ambientEnabled && !isGapps,
                                enabled = !isGapps,
                                isGapps = isGapps,
                                leftFocus = activeLeftFocus,
                                onToggle = {
                                    if (!isGapps) {
                                        val next = !ambientEnabled
                                        AerialPrefs.setAmbientBackdropEnabled(context, next)
                                        onAmbientChanged(next)
                                    }
                                },
                            )
                        }

                        SettingsCategory.PLAYBACK -> {
                            SettingsSubHeader("音訊與 HDR 解碼")
                            SettingsSwitchCard(
                                title = "杜比全景聲 HDMI 直通",
                                subtitle = AudioDspPolicy.statusText(hdmiPassthrough, upmixMode, 1.0f) +
                                    "\n倍速非 1.0x 或開啟升混時自動退回 PCM（重新開啟播放器後生效）",
                                checked = hdmiPassthrough,
                                enabled = true,
                                isGapps = isGapps,
                                leftFocus = activeLeftFocus,
                                onToggle = {
                                    hdmiPassthrough = !hdmiPassthrough
                                    AerialPrefs.setHdmiPassthroughEnabled(context, hdmiPassthrough)
                                },
                            )
                            SettingsInnerCard(
                                title = "立體聲升混（2.0 → 5.1 / 7.1）",
                                subtitle = "目前：${AudioDspPolicy.upmixLabel(upmixMode)}；開啟時會停用 HDMI 直通",
                                isGapps = isGapps,
                            ) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(AudioDspPolicy.UPMIX_OFF, AudioDspPolicy.UPMIX_5_1, AudioDspPolicy.UPMIX_7_1).forEach { m ->
                                        SettingsRadioPill(
                                            text = AudioDspPolicy.upmixLabel(m),
                                            selected = upmixMode == m,
                                            onClick = {
                                                upmixMode = m
                                                AerialPrefs.setUpmixMode(context, m)
                                            },
                                        )
                                    }
                                }
                            }
                            SettingsInnerCard(title = "杜比全景聲解碼引擎", subtitle = dolbyMode.descHk, isGapps = isGapps) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DolbyDecoderMode.entries.forEachIndexed { idx, mode ->
                                        SettingsRadioPill(
                                            text = mode.labelHk,
                                            selected = dolbyMode == mode,
                                            modifier = Modifier
                                                .then(if (idx == 0) Modifier.focusRequester(rightFirstFocus) else Modifier)
                                                .then(if (idx == 0) Modifier.focusProperties { left = activeLeftFocus } else Modifier),
                                            onClick = {
                                                dolbyMode = mode
                                                AerialPrefs.setDolbyDecoderMode(context, mode)
                                            },
                                        )
                                    }
                                }
                            }

                            SettingsInnerCard(
                                title = "杜比視界策略",
                                subtitle = "AUTO 自動偵測硬解能力；不支援時自動降級為 HEVC Main10 / SDR",
                                isGapps = isGapps,
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    DolbyVisionPolicy.entries.forEachIndexed { idx, pol ->
                                        SettingsRadioPill(
                                            text = pol.labelHk,
                                            selected = dvPolicy == pol,
                                            modifier = if (idx == 0) Modifier.focusProperties { left = activeLeftFocus } else Modifier,
                                            onClick = {
                                                dvPolicy = pol
                                                AerialPrefs.setDolbyVisionPolicy(context, pol)
                                            },
                                        )
                                    }
                                }
                            }

                            SettingsInnerCard(title = "默認畫質與編碼偏好", subtitle = "配合晶片硬解上限自動選取最流暢串流", isGapps = isGapps) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(126 to "杜比視界", 125 to "HDR", 120 to "4K", 116 to "1080P60", 80 to "1080P", 64 to "720P").forEachIndexed { idx, (qn, lbl) ->
                                            SettingsRadioPill(
                                                text = lbl,
                                                selected = prefQn == qn,
                                                modifier = if (idx == 0) Modifier.focusProperties { left = activeLeftFocus } else Modifier,
                                                onClick = {
                                                    prefQn = qn
                                                    AerialPrefs.setPreferredQn(qn)
                                                },
                                            )
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf("AUTO" to "自動智能", "HEVC" to "HEVC", "AV1" to "AV1", "AVC" to "AVC 相容").forEachIndexed { idx, (code, lbl) ->
                                            SettingsRadioPill(
                                                text = lbl,
                                                selected = prefCodec == code,
                                                modifier = if (idx == 0) Modifier.focusProperties { left = activeLeftFocus } else Modifier,
                                                onClick = {
                                                    prefCodec = code
                                                    AerialPrefs.setPreferredCodecMode(context, code)
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            SettingsSubHeader("畫質增強（實驗性）")
                            SettingsSwitchCard(
                                title = "SDR → HDR 增強",
                                subtitle = "單 Pass GLSL 逆色調映射，平滑拉升亮部動態範圍並保護膚色與暗部（需重新播放生效）",
                                checked = sdrToHdr,
                                enabled = true,
                                isGapps = isGapps,
                                leftFocus = activeLeftFocus,
                                onToggle = {
                                    sdrToHdr = !sdrToHdr
                                    AerialPrefs.setSdrToHdrEnabled(context, sdrToHdr)
                                },
                            )
                            SettingsInnerCard(
                                title = "HDR 峰值亮度模式",
                                subtitle = if (hdrPeakMode == HdrPeakNitsMode.AUTO_EDID) {
                                    "自動讀取 EDID：目前偵測到 $edidNits nits"
                                } else {
                                    "手動指定峰值亮度：$hdrManualNits nits"
                                },
                                isGapps = isGapps,
                            ) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    SettingsRadioPill(
                                        text = "自動 EDID（$edidNits nits）",
                                        selected = hdrPeakMode == HdrPeakNitsMode.AUTO_EDID,
                                        onClick = {
                                            hdrPeakMode = HdrPeakNitsMode.AUTO_EDID
                                            AerialPrefs.setHdrPeakNitsMode(context, HdrPeakNitsMode.AUTO_EDID)
                                        },
                                    )
                                    SettingsRadioPill(
                                        text = "手動指定（$hdrManualNits nits）",
                                        selected = hdrPeakMode == HdrPeakNitsMode.MANUAL,
                                        onClick = {
                                            hdrPeakMode = HdrPeakNitsMode.MANUAL
                                            AerialPrefs.setHdrPeakNitsMode(context, HdrPeakNitsMode.MANUAL)
                                        },
                                    )
                                    SettingsRadioPill(
                                        text = "輸入數值…",
                                        selected = false,
                                        onClick = { showNitsDialog = true },
                                    )
                                }
                            }
                            SettingsSwitchCard(
                                title = "受限 2x 動態補幀",
                                subtitle = if (glassAllowed) {
                                    "僅對 ≤ 30fps 片源生效，帶場景切換閾值保護；高幀率片源自動旁路"
                                } else {
                                    "已鎖定：需白名單晶片或於「外觀」進階設定強制解鎖液態玻璃後方可啟用"
                                },
                                checked = frameInterp && glassAllowed,
                                enabled = glassAllowed,
                                isGapps = isGapps,
                                leftFocus = activeLeftFocus,
                                onToggle = {
                                    if (glassAllowed) {
                                        frameInterp = !frameInterp
                                        AerialPrefs.setFrameInterpolationEnabled(context, frameInterp)
                                    }
                                },
                            )

                            SettingsSubHeader("播放行為")
                            SettingsSwitchCard(
                                title = "單片循環播放",
                                subtitle = if (singleLoop) "已開啟 REPEAT_MODE_ONE（已自動關閉連播下一部）" else "播完自動重複播放當前影片",
                                checked = singleLoop,
                                enabled = true,
                                isGapps = isGapps,
                                leftFocus = activeLeftFocus,
                                onToggle = {
                                    val next = !singleLoop
                                    singleLoop = next
                                    AerialPrefs.setSingleLoopEnabled(context, next)
                                    if (next && autoNext) {
                                        autoNext = false
                                        AerialPrefs.setAutoPlayNextEnabled(context, false)
                                    }
                                },
                            )
                            SettingsSwitchCard(
                                title = "自動連播下一個影片",
                                subtitle = if (singleLoop) "單片循環開啟期間暫時停用自動連播" else "播完後自動切換下一 P、合集下一集或相關推薦",
                                checked = autoNext && !singleLoop,
                                enabled = !singleLoop,
                                isGapps = isGapps,
                                leftFocus = activeLeftFocus,
                                onToggle = {
                                    if (!singleLoop) {
                                        val next = !autoNext
                                        autoNext = next
                                        AerialPrefs.setAutoPlayNextEnabled(context, next)
                                    }
                                },
                            )
                        }

                        SettingsCategory.SYSTEM -> {
                            val hdrLabel = when (hdrProfile.capabilityTier) {
                                DisplayHdrCapabilityTier.DUAL_DOLBY_VISION -> "雙杜比就緒 (DV)"
                                DisplayHdrCapabilityTier.HDR10_ONLY -> "HDR10 / HLG"
                                DisplayHdrCapabilityTier.SDR_ONLY -> "SDR 直出"
                            }
                            val pipeLabel = "${visualConfig.effectiveTier.name} · API ${android.os.Build.VERSION.SDK_INT}"
                            val backdropLabel = if (visualConfig.effectiveTier == RenderEffectTier.REALTIME_GLASS && android.os.Build.VERSION.SDK_INT >= 33) "ON" else "OFF"

                            // Read-only Diagnostic Card
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(m3.surfaceHigh)
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    DiagRow("裝置檔位", "${deviceSnap.tier.labelHk} (${deviceSnap.totalRamMb} MB)", m3.onSurfaceVariant, m3.onSurface)
                                    DiagRow("晶片型號", "${deviceSnap.manufacturer} ${deviceSnap.model} · ${deviceSnap.socModel}", m3.onSurfaceVariant, m3.onSurface)
                                    DiagRow("HDR 顯示", hdrLabel, m3.onSurfaceVariant, m3.onSurface)
                                    DiagRow("視覺管線", "$pipeLabel · Backdrop=$backdropLabel", m3.onSurfaceVariant, m3.onSurface)
                                    DiagRow("杜比音訊", if (caps.canDecodeDolbyAtmos) "已就緒（FFmpeg / 系統）" else "標準 PCM", m3.onSurfaceVariant, m3.onSurface)
                                }
                            }

                            SettingsInnerCard(
                                title = stringResource(R.string.settings_check_update_title),
                                subtitle = updateStatusText ?: stringResource(R.string.settings_check_update_subtitle),
                                isGapps = isGapps,
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SettingsRadioPill(
                                        text = if (checkingUpdate) {
                                            stringResource(R.string.settings_checking_update_btn)
                                        } else {
                                            stringResource(R.string.settings_check_update_btn)
                                        },
                                        selected = false,
                                        modifier = Modifier
                                            .focusRequester(rightFirstFocus)
                                            .focusProperties { left = activeLeftFocus },
                                        onClick = { if (!checkingUpdate) onCheckUpdate() },
                                    )
                                }
                            }

                            SettingsInnerCard(
                                title = stringResource(R.string.settings_account_title),
                                subtitle = stringResource(R.string.settings_account_subtitle),
                                isGapps = isGapps,
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SettingsRadioPill(
                                        text = stringResource(R.string.settings_account_login),
                                        selected = false,
                                        modifier = Modifier.focusProperties { left = activeLeftFocus },
                                        onClick = onOpenLogin,
                                    )
                                    SettingsRadioPill(
                                        text = stringResource(R.string.settings_account_logout),
                                        selected = false,
                                        onClick = onLogout,
                                    )
                                }
                            }

                            // Hidden when only Bilibili is enabled (zero OmniCoreManager calls)
                            if (isOmniCore) {
                                OmniAccountsSettingsSection(
                                    isGapps = isGapps,
                                    onAuthChanged = onOmniAuthChanged,
                                )
                            }

                            SettingsInnerCard(
                                title = stringResource(R.string.settings_about_title),
                                subtitle = "GlassTV v${BuildConfig.VERSION_NAME} · GPL-3.0 · github.com/hobert03/GlassTV",
                                isGapps = isGapps,
                            ) {}
                        }
                    }
                }
            }
        }

        if (showNitsDialog) {
            PeakNitsNumpadDialog(
                initialNits = hdrManualNits,
                onDismiss = { showNitsDialog = false },
                onConfirm = { nits ->
                    val clamped = nits.coerceIn(100, 4000)
                    hdrManualNits = clamped
                    hdrPeakMode = HdrPeakNitsMode.MANUAL
                    AerialPrefs.setHdrManualPeakNits(context, clamped)
                    AerialPrefs.setHdrPeakNitsMode(context, HdrPeakNitsMode.MANUAL)
                    showNitsDialog = false
                },
            )
        }

        if (showLanguageDialog) {
            LanguagePickerDialog(
                currentTag = currentLanguage,
                onDismiss = { showLanguageDialog = false },
                onSelect = { option ->
                    showLanguageDialog = false
                    if (option.tag != currentLanguage) {
                        currentLanguage = option.tag
                        AerialPrefs.setAppLanguage(context, option.tag)
                        if (isOmniCore && OmniCoreManager.isLoaded()) {
                            val appCtx = context.applicationContext
                            BlblApp.launchIo {
                                OmniCoreClient(appCtx).setLocaleSilently(option.tag)
                            }
                        }
                        if (onLanguageChanged != null) {
                            onLanguageChanged()
                        } else {
                            (context as? Activity)?.recreate()
                        }
                    }
                },
            )
        }
    }
}

/**
 * D-Pad-friendly, zero-GPU-blur Liquid Glass radio dialog for switching app language.
 * Uses a clean translucent tinted glass card with subtle rim border (no RenderEffect / Modifier.blur).
 */
@Composable
private fun PeakNitsNumpadDialog(
    initialNits: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val m3 = LocalBiliGlassVisualConfig.current.m3Tonal
    var text by remember { mutableStateOf(initialNits.coerceIn(100, 4000).toString()) }
    val parsed = text.toIntOrNull()
    val valid = parsed != null && parsed in 100..4000
    val rows = listOf(
        listOf("1", "2", "3"),
        listOf("4", "5", "6"),
        listOf("7", "8", "9"),
        listOf("清除", "0", "退格"),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.65f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(340.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(if (m3.isDark) Color(0xFF1A1C22) else Color(0xFFF6F6F9))
                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(22.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                text = "手動峰值亮度（100–4000 nits）",
                style = GlassType.Title.copy(color = if (m3.isDark) Color.White else Color(0xFF111113)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (m3.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                BasicText(
                    text = "${text.ifEmpty { "0" }} nits",
                    style = GlassType.Title.copy(
                        color = if (valid) (if (m3.isDark) Color.White else Color(0xFF111113)) else Color(0xFFFF6B6B),
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
            }
            rows.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    row.forEach { key ->
                        SettingsRadioPill(
                            text = key,
                            selected = false,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                when (key) {
                                    "清除" -> text = ""
                                    "退格" -> if (text.isNotEmpty()) text = text.dropLast(1)
                                    else -> if (text.length < 4) text = (text + key).trimStart('0').ifEmpty { "0" }
                                }
                            },
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SettingsRadioPill(
                    text = "取消",
                    selected = false,
                    modifier = Modifier.weight(1f),
                    onClick = onDismiss,
                )
                SettingsRadioPill(
                    text = "確認",
                    selected = valid,
                    modifier = Modifier.weight(1f),
                    onClick = { if (valid) onConfirm(parsed!!) },
                )
            }
        }
    }
}

@Composable
private fun LanguagePickerDialog(
    currentTag: String,
    onDismiss: () -> Unit,
    onSelect: (LocaleHelper.LanguageOption) -> Unit,
) {
    val m3 = LocalBiliGlassVisualConfig.current.m3Tonal
    val cardFill = if (m3.isDark) Color(0xEC161B26) else Color(0xF5F6F9FE)
    val rimColor = if (m3.isDark) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.90f)
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { firstFocus.requestFocus() }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6000000))
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.Back || ev.key == Key.Escape)
                ) {
                    onDismiss()
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 380.dp, max = 460.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(cardFill)
                .border(1.dp, rimColor, RoundedCornerShape(24.dp))
                .tvFocusGroup(TvFocusBoundary.All)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BasicText(
                text = stringResource(R.string.settings_language_dialog_title),
                style = GlassType.Title.copy(color = m3.onSurface, fontWeight = FontWeight.SemiBold),
            )
            BasicText(
                text = stringResource(R.string.settings_language_dialog_hint),
                style = GlassType.Caption.copy(color = m3.onSurfaceVariant),
            )
            Spacer(Modifier.height(2.dp))
            LocaleHelper.supportedOptions.forEachIndexed { idx, opt ->
                val isSelected = opt.tag == currentTag
                val interaction = remember { MutableInteractionSource() }
                val focused by interaction.collectIsFocusedAsState()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            when {
                                isSelected -> m3.pillActiveContainer
                                focused -> m3.surfaceHigh
                                else -> m3.surfaceContainer.copy(alpha = 0.65f)
                            },
                        )
                        .then(
                            if (focused) Modifier.border(2.dp, m3.pillFocusedBorder, RoundedCornerShape(14.dp))
                            else Modifier.border(1.dp, m3.outlineSubtle.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                        )
                        .then(
                            if ((isSelected && currentTag.isNotBlank()) || (idx == 0 && LocaleHelper.supportedOptions.none { it.tag == currentTag })) {
                                Modifier.focusRequester(firstFocus)
                            } else {
                                Modifier
                            },
                        )
                        .focusable(interactionSource = interaction)
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown &&
                                (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                            ) {
                                onSelect(opt)
                                true
                            } else {
                                false
                            }
                        }
                        .clickable(interactionSource = interaction, indication = null) {
                            onSelect(opt)
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BasicText(
                        text = opt.nativeLabel,
                        style = GlassType.Body.copy(
                            color = if (isSelected) m3.pillActiveContent else m3.onSurface,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                    )
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .clip(CircleShape)
                            .border(
                                width = 2.dp,
                                color = if (isSelected) m3.pillFocusedBorder else m3.onSurfaceVariant,
                                shape = CircleShape,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(m3.pillFocusedBorder),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                SettingsRadioPill(
                    text = stringResource(R.string.settings_language_cancel),
                    selected = false,
                    onClick = onDismiss,
                )
            }
        }
    }
}

@Composable
private fun SettingsSubHeader(title: String) {
    val m3 = LocalBiliGlassVisualConfig.current.m3Tonal
    BasicText(
        text = title,
        style = GlassType.Caption.copy(color = m3.onSurfaceVariant, fontWeight = FontWeight.SemiBold),
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
    )
}

@Composable
private fun DiagRow(label: String, value: String, labelColor: Color, valueColor: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText(label, style = GlassType.Caption.copy(color = labelColor), modifier = Modifier.width(84.dp))
        BasicText(
            text = value,
            style = GlassType.Caption.copy(color = valueColor),
            softWrap = true,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OmniAccountsSettingsSection(
    isGapps: Boolean,
    onAuthChanged: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember(context) { OmniCoreClient(context) }
    var statuses by remember { mutableStateOf<Map<String, OmniAuthStatus>>(emptyMap()) }
    var loginTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var busyMode by remember { mutableStateOf<String?>(null) }

    fun refreshStatuses() {
        scope.launch {
            if (AerialPrefs.isYouTubeEnabled(context)) {
                withContext(Dispatchers.IO) { OmniCoreManager.ensureStarted(context) }
            }
            runCatching { client.getAuthStatus() }.onSuccess { statuses = it }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { client.getAuthStatus() }.onSuccess { statuses = it }
    }

    val targets = listOf(
        "youtube" to "YouTube",
        "douyin" to "抖音",
        "hongguo" to "紅果短劇",
    )

    SettingsInnerCard(
        title = "外站帳號管理",
        subtitle = "僅聚合核心可用 · 支援掃碼 / Device Code / Cookie 匯入",
        isGapps = isGapps,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            targets.forEach { (mode, label) ->
                val st = statuses[mode]
                val statusLabel = when {
                    st?.signedIn == true -> "已登入${if (st.account.isNotBlank()) " · ${st.account}" else ""}"
                    else -> "未登入"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        BasicText(label, style = GlassType.Body)
                        BasicText(statusLabel, style = GlassType.Caption)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (st?.signedIn == true) {
                            SettingsRadioPill(
                                text = if (busyMode == mode) "登出中..." else "登出",
                                selected = false,
                                onClick = {
                                    if (busyMode != null) return@SettingsRadioPill
                                    busyMode = mode
                                    scope.launch {
                                        runCatching { client.logout(mode) }
                                        busyMode = null
                                        refreshStatuses()
                                        onAuthChanged()
                                    }
                                },
                            )
                        } else {
                            SettingsRadioPill(
                                text = "登入",
                                selected = true,
                                onClick = { loginTarget = mode to label },
                            )
                        }
                    }
                }
            }
        }
    }

    val pending = loginTarget
    if (pending != null) {
        OmniLoginDialog(
            mode = pending.first,
            modeLabel = pending.second,
            onDismiss = { loginTarget = null },
            onSuccess = {
                loginTarget = null
                refreshStatuses()
                onAuthChanged()
            },
        )
    }
}

@Composable
private fun SettingsInnerCard(
    title: String,
    subtitle: String,
    isGapps: Boolean,
    content: @Composable () -> Unit,
) {
    val m3 = LocalBiliGlassVisualConfig.current.m3Tonal
    val cardBg = if (isGapps) m3.surfaceHigh.copy(alpha = 0.65f) else Color.White.copy(alpha = if (m3.isDark) 0.06f else 0.35f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BasicText(title, style = GlassType.Body.copy(color = m3.onSurface, fontWeight = FontWeight.SemiBold))
        BasicText(subtitle, style = GlassType.Caption.copy(color = m3.onSurfaceVariant))
        content()
    }
}

@Composable
private fun SettingsRadioPill(
    text: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    leadingDotColor: Color? = null,
    onClick: () -> Unit,
) {
    val m3 = LocalBiliGlassVisualConfig.current.m3Tonal
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
        animationSpec = tween(140),
        label = "pillScale",
    )
    val bg = if (selected) m3.pillActiveContainer else m3.pillContainer
    val fg = if (selected) m3.pillActiveContent else m3.onSurface

    Box(
        modifier = modifier
            .padding(4.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .then(
                if (focused) Modifier.border(2.dp, m3.pillFocusedBorder, RoundedCornerShape(999.dp))
                else Modifier,
            )
            .focusable(interactionSource = interaction)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (leadingDotColor != null) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(leadingDotColor),
                )
            }
            BasicText(
                text = text,
                style = GlassType.Caption.copy(
                    color = fg,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun SettingsSwitchCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    isGapps: Boolean,
    leftFocus: FocusRequester,
    onToggle: () -> Unit,
) {
    val m3 = LocalBiliGlassVisualConfig.current.m3Tonal
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.02f else 1f,
        animationSpec = tween(140),
        label = "swScale",
    )
    val cardBg = if (isGapps) m3.surfaceHigh.copy(alpha = 0.65f) else Color.White.copy(alpha = if (m3.isDark) 0.06f else 0.35f)
    val trackBg = if (checked) m3.pillFocusedBorder else m3.surfaceHigh
    val thumbColor = if (checked) m3.surfaceLowest else m3.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(3.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .heightIn(min = 68.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .then(
                if (focused) Modifier.border(2.dp, m3.pillFocusedBorder, RoundedCornerShape(16.dp))
                else Modifier,
            )
            .focusProperties { left = leftFocus }
            .focusable(interactionSource = interaction)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown &&
                    (ev.key == Key.DirectionCenter || ev.key == Key.Enter || ev.key == Key.NumPadEnter)
                ) {
                    if (enabled) onToggle()
                    true
                } else {
                    false
                }
            }
            .clickable(interactionSource = interaction, indication = null) {
                if (enabled) onToggle()
            }
            .alpha(if (enabled) 1f else 0.55f)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(title, style = GlassType.Body.copy(color = m3.onSurface, fontWeight = FontWeight.SemiBold))
            BasicText(
                text = subtitle,
                style = GlassType.Caption.copy(color = m3.onSurfaceVariant),
                softWrap = true,
                maxLines = 3,
            )
        }
        // Switch track 52x30dp, thumb 22dp
        Box(
            modifier = Modifier
                .size(width = 52.dp, height = 30.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(trackBg)
                .then(
                    if (!checked) Modifier.border(1.dp, m3.outlineSubtle, RoundedCornerShape(999.dp))
                    else Modifier,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset(x = if (checked) 26.dp else 4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }
    }
}
