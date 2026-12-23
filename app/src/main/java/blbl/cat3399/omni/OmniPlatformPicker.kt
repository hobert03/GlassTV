package blbl.cat3399.omni

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import blbl.cat3399.R
import blbl.cat3399.aerial.glass.GlassGlyph
import blbl.cat3399.aerial.glass.GlassIcon
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.tvInteractive

data class OmniPickerPlatform(
    val id: String,
    val label: String,
    val glyph: String,
    val accent: Color,
    val statusText: String,
)

/**
 * YouTube-for-Android-TV inspired Liquid Glass platform picker shown on every
 * cold start / re-entry in OMNI_CORE mode (never persisted).
 *
 * Strictly zero GPU RenderEffect/AGSL blur for instant first-frame launch on budget TV boxes.
 * In BILI_ONLY mode this composable is never composed.
 */
@Composable
fun OmniPlatformPicker(
    platforms: List<OmniPickerPlatform>,
    onSelectPlatform: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPlatformLogin: (id: String, label: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val perf = rememberOmniPerformanceProfile()
    val orbRequesters = remember(platforms.size) { List(platforms.size) { FocusRequester() } }
    val actionRequesters = remember(platforms.size) { List(platforms.size) { FocusRequester() } }
    var focusedIndex by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        withFrameNanos { }
        runCatching { orbRequesters.firstOrNull()?.requestFocus() }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF1A1520),
                        Color(0xFF0A0A0E),
                    ),
                    radius = 1200f,
                ),
            ),
    ) {
        // Subtle static warm ambient glow in bottom-right corner (disabled on low-RAM tier)
        if (perf.enableAmbientBackdrop) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                GlassPalette.Accent.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            center = androidx.compose.ui.geometry.Offset(1400f, 900f),
                            radius = 900f,
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            // Top centered Liquid Glass brand capsule
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(999.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(999.dp))
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        BasicText(
                            text = stringResource(R.string.app_name),
                            style = GlassType.Title.copy(
                                color = Color.White,
                                fontWeight = FontWeight.W700,
                                letterSpacing = 0.5.sp,
                            ),
                        )
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .background(Color.White.copy(alpha = 0.45f), CircleShape),
                        )
                        BasicText(
                            text = stringResource(R.string.platform_picker_title),
                            style = GlassType.Callout.copy(color = Color.White.copy(alpha = 0.72f)),
                        )
                    }
                }
            }

            // Center horizontal row of 4 large circular Liquid Glass platform orbs
            Row(
                horizontalArrangement = Arrangement.spacedBy(40.dp),
                verticalAlignment = Alignment.Top,
            ) {
                platforms.forEachIndexed { idx, p ->
                    val orbInteraction = remember { MutableInteractionSource() }
                    val orbFocused by orbInteraction.collectIsFocusedAsState()
                    val scale by animateFloatAsState(
                        targetValue = if (orbFocused && perf.enableFocusBounce) 1.22f else 1.0f,
                        animationSpec = tween(120, easing = DecelerateEasing),
                        label = "orbScale_$idx",
                    )
                    val borderColor by animateColorAsState(
                        targetValue = if (orbFocused) Color.White else Color.White.copy(alpha = 0.20f),
                        animationSpec = tween(120),
                        label = "orbBorder_$idx",
                    )
                    val showSubAction = focusedIndex == idx

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(116.dp)
                                .graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                }
                                .background(
                                    brush = Brush.verticalGradient(
                                        0f to p.accent.copy(alpha = if (orbFocused) 0.42f else 0.24f),
                                        1f to Color(0xFF16161C).copy(alpha = 0.88f),
                                    ),
                                    shape = CircleShape,
                                )
                                .border(
                                    width = if (orbFocused) 2.5.dp else 1.dp,
                                    color = borderColor,
                                    shape = CircleShape,
                                )
                                .focusRequester(orbRequesters[idx])
                                .focusProperties {
                                    down = actionRequesters[idx]
                                    if (idx == 0) left = FocusRequester.Cancel
                                    if (idx == platforms.lastIndex) right = FocusRequester.Cancel
                                }
                                .onFocusChanged { st ->
                                    if (st.isFocused) focusedIndex = idx
                                }
                                .tvInteractive(orbInteraction, onClick = { onSelectPlatform(p.id) }),
                            contentAlignment = Alignment.Center,
                        ) {
                            OmniPlatformVectorIcon(
                                platformId = p.id,
                                tint = Color.White,
                                modifier = Modifier.size(48.dp),
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            BasicText(
                                text = p.label,
                                style = GlassType.Headline.copy(
                                    color = if (orbFocused) Color.White else Color.White.copy(alpha = 0.72f),
                                    fontWeight = if (orbFocused) FontWeight.W700 else FontWeight.W500,
                                ),
                            )
                            BasicText(
                                text = p.statusText,
                                style = GlassType.Caption.copy(
                                    color = if (orbFocused) p.accent else Color.White.copy(alpha = 0.45f),
                                ),
                            )
                        }

                        // Small 36.dp circular sub-action button beneath the focused orb
                        // (B站 -> Settings, YouTube/抖音/紅果 -> Login / Account dialog)
                        val subInteraction = remember { MutableInteractionSource() }
                        val subFocused by subInteraction.collectIsFocusedAsState()
                        val subAlpha by animateFloatAsState(
                            targetValue = if (showSubAction || subFocused) 1f else 0.18f,
                            animationSpec = tween(120),
                            label = "subAlpha_$idx",
                        )
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .graphicsLayer { alpha = subAlpha }
                                .background(
                                    color = if (subFocused) Color(0xFFF5F5F7) else Color.White.copy(alpha = 0.14f),
                                    shape = CircleShape,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (subFocused) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape,
                                )
                                .focusRequester(actionRequesters[idx])
                                .focusProperties {
                                    up = orbRequesters[idx]
                                    if (idx == 0) left = FocusRequester.Cancel
                                    if (idx == platforms.lastIndex) right = FocusRequester.Cancel
                                }
                                .tvInteractive(
                                    subInteraction,
                                    onClick = {
                                        if (p.id == "bili") {
                                            onOpenSettings()
                                        } else {
                                            onOpenPlatformLogin(p.id, p.label)
                                        }
                                    },
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            GlassGlyph(
                                icon = if (p.id == "bili") GlassIcon.Settings else GlassIcon.Person,
                                tint = if (subFocused) Color(0xFF111113) else Color.White,
                                size = 18.dp,
                            )
                        }
                    }
                }
            }

            // Bottom subtle remote hint
            val cur = platforms.getOrNull(focusedIndex)
            val hintAction = if (cur?.id == "bili") "↓ 系統設定" else "↓ 登入／帳號"
            BasicText(
                text = "← → 選擇平台 · OK 進入 · $hintAction",
                style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.48f)),
            )
        }
    }
}

/**
 * Original minimalist geometric vector icons (no official brand trademarks, zero blur).
 */
@Composable
private fun OmniPlatformVectorIcon(
    platformId: String,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val sw = (w * 0.085f).coerceAtLeast(2.4f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (platformId) {
            "bili" -> {
                // Minimalist dual-antenna rounded screen outline
                drawLine(tint, Offset(w * 0.32f, h * 0.14f), Offset(w * 0.44f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.56f, h * 0.28f), strokeWidth = sw, cap = StrokeCap.Round)
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.12f, h * 0.28f),
                    size = Size(w * 0.76f, h * 0.56f),
                    cornerRadius = CornerRadius(w * 0.16f),
                    style = stroke,
                )
                drawLine(tint, Offset(w * 0.34f, h * 0.52f), Offset(w * 0.34f, h * 0.62f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.66f, h * 0.52f), Offset(w * 0.66f, h * 0.62f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            "youtube" -> {
                // Minimalist rounded widescreen play frame
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.10f, h * 0.24f),
                    size = Size(w * 0.80f, h * 0.52f),
                    cornerRadius = CornerRadius(w * 0.16f),
                    style = stroke,
                )
                val tri = Path().apply {
                    moveTo(w * 0.43f, h * 0.39f)
                    lineTo(w * 0.63f, h * 0.50f)
                    lineTo(w * 0.43f, h * 0.61f)
                    close()
                }
                drawPath(tri, tint)
            }
            "douyin" -> {
                // Minimalist dual-bar rhythm wave / abstract musical beat lines
                drawLine(tint, Offset(w * 0.22f, h * 0.44f), Offset(w * 0.22f, h * 0.68f), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.41f, h * 0.22f), Offset(w * 0.41f, h * 0.78f), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.60f, h * 0.34f), Offset(w * 0.60f, h * 0.74f), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.79f, h * 0.26f), Offset(w * 0.79f, h * 0.56f), strokeWidth = sw * 1.05f, cap = StrokeCap.Round)
            }
            else -> {
                // Hongguo: minimalist theater clapperboard / split short-drama film frame
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.14f, h * 0.20f),
                    size = Size(w * 0.72f, h * 0.62f),
                    cornerRadius = CornerRadius(w * 0.12f),
                    style = stroke,
                )
                drawLine(tint, Offset(w * 0.14f, h * 0.38f), Offset(w * 0.86f, h * 0.38f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.36f, h * 0.20f), Offset(w * 0.29f, h * 0.38f), strokeWidth = sw * 0.9f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.64f, h * 0.20f), Offset(w * 0.57f, h * 0.38f), strokeWidth = sw * 0.9f, cap = StrokeCap.Round)
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.36f, h * 0.50f),
                    size = Size(w * 0.28f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.05f),
                    style = stroke,
                )
            }
        }
    }
}
