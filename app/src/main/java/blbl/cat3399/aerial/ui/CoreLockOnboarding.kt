package blbl.cat3399.aerial.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import blbl.cat3399.aerial.glass.GlassBadge
import blbl.cat3399.aerial.glass.GlassMotion
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassPillButton
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.liquidGlassSurface
import blbl.cat3399.aerial.glass.tvInteractive
import blbl.cat3399.ui.foundation.TvFocusBoundary
import blbl.cat3399.ui.foundation.TvOverlayHost
import blbl.cat3399.ui.foundation.tvFocusGroup
import blbl.cat3399.ui.theme.BiliGlassBackdropBox
import blbl.cat3399.ui.theme.LocalBiliGlassVisualConfig
import blbl.cat3399.ui.theme.RenderEffectTier
import kotlinx.coroutines.delay

private enum class OnboardingStep(val index: Int, val label: String) {
    SelectCore(1, "選擇核心"),
    ConfirmBlockList(2, "確認屏蔽清單"),
    FinalLock(3, "最終永久鎖定"),
}

@Composable
fun CoreLockOnboarding(
    onLocked: (CoreMode) -> Unit,
) {
    val context = LocalContext.current
    val visualConfig = LocalBiliGlassVisualConfig.current
    val isExpressive = visualConfig.effectiveTier == RenderEffectTier.PRESET_ANIM
    val accent = if (isExpressive) visualConfig.m3Tonal.accent else GlassPalette.Accent
    val rootBg = if (isExpressive) visualConfig.m3Tonal.surfaceLowest else GlassPalette.Background

    var step by remember { mutableStateOf(OnboardingStep.SelectCore) }
    var selectedMode by remember { mutableStateOf(CoreMode.BILI_ONLY) }
    var countdown by remember { mutableIntStateOf(2) }

    val primaryFocus = remember { FocusRequester() }

    LaunchedEffect(step) {
        if (step == OnboardingStep.FinalLock) {
            countdown = 2
        }
        withFrameNanos { }
        withFrameNanos { }
        runCatching { primaryFocus.requestFocus() }
        if (step == OnboardingStep.FinalLock) {
            while (countdown > 0) {
                delay(1000L)
                countdown -= 1
            }
        }
    }

    TvOverlayHost(
        overlayVisible = true,
        onDismissOverlay = {
            step = when (step) {
                OnboardingStep.SelectCore -> OnboardingStep.SelectCore
                OnboardingStep.ConfirmBlockList -> OnboardingStep.SelectCore
                OnboardingStep.FinalLock -> OnboardingStep.ConfirmBlockList
            }
        },
        overlayInitialFocus = primaryFocus,
        content = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                accent.copy(alpha = if (visualConfig.isDark) 0.16f else 0.12f),
                                rootBg,
                            ),
                        ),
                    ),
            )
        },
        overlay = { _ ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 48.dp, vertical = 32.dp)
                    .tvFocusGroup(TvFocusBoundary.All),
                contentAlignment = Alignment.Center,
            ) {
                BiliGlassBackdropBox(
                    corner = 28.dp,
                    blurRadius = 26.dp,
                    shadowElevation = 24.dp,
                    modifier = Modifier.widthIn(min = 760.dp, max = 980.dp),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 36.dp, vertical = 30.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        // Header + Step indicator
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                BasicText(
                                    text = "GlassTV 首次啟動設定",
                                    style = GlassType.LargeTitle,
                                )
                                BasicText(
                                    text = "請仔細選擇執行核心，完成三次確認後將永久鎖定",
                                    style = GlassType.Callout.copy(color = GlassPalette.SecondaryLabel),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OnboardingStep.entries.forEach { s ->
                                    val active = s == step
                                    val passed = s.index < step.index
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(
                                                when {
                                                    active -> accent.copy(alpha = 0.22f)
                                                    passed -> GlassPalette.Green.copy(alpha = 0.18f)
                                                    else -> GlassPalette.Fill
                                                },
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    when {
                                                        active -> accent
                                                        passed -> GlassPalette.Green
                                                        else -> GlassPalette.TertiaryLabel
                                                    },
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            BasicText(
                                                text = s.index.toString(),
                                                style = GlassType.Badge.copy(color = Color.White),
                                            )
                                        }
                                        BasicText(
                                            text = s.label,
                                            style = GlassType.Caption.copy(
                                                color = if (active) accent else GlassPalette.SecondaryLabel,
                                                fontWeight = if (active) FontWeight.W600 else FontWeight.W500,
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                        when (step) {
                            OnboardingStep.SelectCore -> {
                                StepOneSelectCore(
                                    selectedMode = selectedMode,
                                    accent = accent,
                                    initialFocus = primaryFocus,
                                    onSelect = { mode ->
                                        selectedMode = mode
                                        step = OnboardingStep.ConfirmBlockList
                                    },
                                )
                            }
                            OnboardingStep.ConfirmBlockList -> {
                                StepTwoConfirmBlockList(
                                    selectedMode = selectedMode,
                                    accent = accent,
                                    initialFocus = primaryFocus,
                                    onBack = { step = OnboardingStep.SelectCore },
                                    onContinue = { step = OnboardingStep.FinalLock },
                                )
                            }
                            OnboardingStep.FinalLock -> {
                                StepThreeFinalLock(
                                    selectedMode = selectedMode,
                                    countdown = countdown,
                                    accent = accent,
                                    initialFocus = primaryFocus,
                                    onBack = { step = OnboardingStep.ConfirmBlockList },
                                    onConfirmLock = {
                                        if (countdown == 0) {
                                            val lockedNow = AerialPrefs.lockCoreModeOnce(context, selectedMode)
                                            val effective = if (lockedNow) {
                                                selectedMode
                                            } else {
                                                AerialPrefs.getLockedCoreMode(context) ?: selectedMode
                                            }
                                            onLocked(effective)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
    )
}

@Composable
private fun StepOneSelectCore(
    selectedMode: CoreMode,
    accent: Color,
    initialFocus: FocusRequester,
    onSelect: (CoreMode) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        CoreOptionCard(
            title = "BiliGlass 純淨核心",
            badge = "BILI_ONLY",
            badgeColor = GlassPalette.BiliPink,
            description = "僅使用原生 B 站核心，全程絕不載入任何外站 .so、零額外記憶體與介面，與純淨版 BiliGlass 完全一致。",
            highlights = listOf(
                "100% 原生 B 站體驗與畫質解碼",
                "不載入 YouTube / 抖音 / 紅果模組",
                "最低記憶體佔用與最快啟動速度",
            ),
            selected = selectedMode == CoreMode.BILI_ONLY,
            onClick = { onSelect(CoreMode.BILI_ONLY) },
            modifier = Modifier
                .weight(1f)
                .then(if (selectedMode == CoreMode.BILI_ONLY) Modifier.focusRequester(initialFocus) else Modifier),
        )
        CoreOptionCard(
            title = "GlassTV 聚合核心",
            badge = "OMNI_CORE",
            badgeColor = accent,
            description = "原生 B 站核心（不降級）＋ 精簡版外站核心（YouTube / 抖音 / 紅果），適合無 GMS 機型與大屏刷短劇。",
            highlights = listOf(
                "完整保留原生 B 站核心（不降級）",
                "擴充 YouTube / 抖音 / 紅果聚合入口",
                "適合無 GMS 電視盒與大屏刷短劇",
            ),
            selected = selectedMode == CoreMode.OMNI_CORE,
            onClick = { onSelect(CoreMode.OMNI_CORE) },
            modifier = Modifier
                .weight(1f)
                .then(if (selectedMode == CoreMode.OMNI_CORE) Modifier.focusRequester(initialFocus) else Modifier),
        )
    }
    BasicText(
        text = "使用遙控器左右鍵切換，按 OK 進入二次確認（此時尚未鎖定）。",
        style = GlassType.Caption.copy(color = GlassPalette.TertiaryLabel),
    )
}

@Composable
private fun CoreOptionCard(
    title: String,
    badge: String,
    badgeColor: Color,
    description: String,
    highlights: List<String>,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.035f else 1f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 480f),
        label = "coreCardScale",
    )
    val fill by animateColorAsState(
        targetValue = when {
            focused -> GlassPalette.CardFocused
            selected -> GlassPalette.SelectedSurface
            else -> GlassPalette.GlassCard
        },
        animationSpec = tween(160, easing = GlassMotion.EaseOut),
        label = "coreCardFill",
    )
    val borderColor = when {
        focused -> badgeColor
        selected -> badgeColor.copy(alpha = 0.65f)
        else -> null
    }

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .liquidGlassSurface(
                corner = 22.dp,
                fillColor = fill,
                focused = focused,
                accentBorder = borderColor,
            )
            .tvInteractive(interaction, onClick = onClick)
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = title,
                style = GlassType.Title.copy(color = GlassPalette.Label),
            )
            GlassBadge(
                text = badge,
                bgColor = badgeColor.copy(alpha = 0.22f),
                textColor = badgeColor,
                borderColor = badgeColor.copy(alpha = 0.55f),
            )
        }
        BasicText(
            text = description,
            style = GlassType.Body.copy(
                color = GlassPalette.SecondaryLabel,
                lineHeight = 21.sp,
            ),
        )
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            highlights.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(badgeColor),
                    )
                    BasicText(
                        text = item,
                        style = GlassType.Callout.copy(color = GlassPalette.Label),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepTwoConfirmBlockList(
    selectedMode: CoreMode,
    accent: Color,
    initialFocus: FocusRequester,
    onBack: () -> Unit,
    onContinue: () -> Unit,
) {
    val isPure = selectedMode == CoreMode.BILI_ONLY
    val modeTitle = if (isPure) "BiliGlass 純淨核心（BILI_ONLY）" else "GlassTV 聚合核心（OMNI_CORE）"
    val accentColor = if (isPure) GlassPalette.BiliPink else accent

    val blockedItems = if (isPure) {
        listOf(
            "永久屏蔽 YouTube / 抖音 / 紅果 外站分類入口與導航標籤",
            "永久屏蔽外站核心模組載入與相關設定項目",
            "全程維持與純淨版 BiliGlass 一致的主頁、播放器與記憶體開銷",
        )
    } else {
        listOf(
            "永久停用「純淨 BiliGlass 零外站隔離模式」",
            "後續版本啟用聚合模組時，將不再提供一鍵切回純淨核心",
            "原生 B 站核心維持完整功能，不進行任何畫質或解碼降級",
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                corner = 20.dp,
                fillColor = GlassPalette.GlassCard,
                accentBorder = GlassPalette.Orange.copy(alpha = 0.55f),
            )
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlassBadge(
                text = "二次確認",
                bgColor = GlassPalette.Orange.copy(alpha = 0.22f),
                textColor = GlassPalette.Orange,
                borderColor = GlassPalette.Orange.copy(alpha = 0.6f),
            )
            BasicText(
                text = "你即將選擇：$modeTitle",
                style = GlassType.Title,
            )
        }
        BasicText(
            text = "選擇此模式後將會永久屏蔽另一核心的模組與介面：",
            style = GlassType.Body.copy(color = GlassPalette.SecondaryLabel),
        )
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blockedItems.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(GlassPalette.Orange),
                    )
                    BasicText(
                        text = item,
                        style = GlassType.Body.copy(color = GlassPalette.Label),
                    )
                }
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassPillButton(
            text = "返回重選",
            onClick = onBack,
        )
        GlassPillButton(
            text = "繼續下一步",
            selected = true,
            accentColor = accentColor,
            modifier = Modifier.focusRequester(initialFocus),
            onClick = onContinue,
        )
    }
}

@Composable
private fun StepThreeFinalLock(
    selectedMode: CoreMode,
    countdown: Int,
    accent: Color,
    initialFocus: FocusRequester,
    onBack: () -> Unit,
    onConfirmLock: () -> Unit,
) {
    val isPure = selectedMode == CoreMode.BILI_ONLY
    val modeTitle = if (isPure) "BiliGlass 純淨核心（BILI_ONLY）" else "GlassTV 聚合核心（OMNI_CORE）"
    val lockLabel = if (countdown > 0) "永久鎖定 (${countdown}s)" else "確認永久鎖定"
    val lockAccent = if (countdown > 0) GlassPalette.Orange else GlassPalette.Red

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                corner = 20.dp,
                fillColor = GlassPalette.GlassCard,
                accentBorder = lockAccent.copy(alpha = 0.65f),
            )
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlassBadge(
                text = "最終確認",
                bgColor = GlassPalette.Red.copy(alpha = 0.22f),
                textColor = GlassPalette.Red,
                borderColor = GlassPalette.Red.copy(alpha = 0.6f),
            )
            BasicText(
                text = modeTitle,
                style = GlassType.Title,
            )
        }
        BasicText(
            text = "鎖定後將無法於 App 內切換模式，僅可透過系統「清除應用程式資料」重設。",
            style = GlassType.Body.copy(
                color = GlassPalette.Label,
                fontWeight = FontWeight.W600,
                lineHeight = 22.sp,
            ),
        )
        BasicText(
            text = if (countdown > 0) {
                "防誤觸保護倒數中，請在 ${countdown} 秒後按 OK 確認寫入永久鎖定。"
            } else {
                "倒數已結束，現在可按 OK 永久鎖定並進入 GlassTV。"
            },
            style = GlassType.Callout.copy(color = GlassPalette.SecondaryLabel),
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassPillButton(
            text = "返回重選",
            onClick = onBack,
        )
        // IMPORTANT (TV D-Pad focus): Keep this button ALWAYS focusable and enabled.
        // Countdown is enforced strictly inside onClick so focus never drops or jumps during countdown.
        GlassPillButton(
            text = lockLabel,
            selected = true,
            accentColor = lockAccent,
            modifier = Modifier.focusRequester(initialFocus),
            onClick = {
                if (countdown == 0) {
                    onConfirmLock()
                }
            },
        )
    }
}
