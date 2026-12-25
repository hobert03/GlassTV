package blbl.cat3399.omni

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import blbl.cat3399.aerial.glass.BiliAsyncImage
import blbl.cat3399.aerial.glass.BiliImageCache
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.tvInteractive
import blbl.cat3399.aerial.ui.AerialPrefs
import blbl.cat3399.aerial.ui.formatDurationSec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal val DecelerateEasing = CubicBezierEasing(0.0f, 0.0f, 0.2f, 1.0f)

enum class OmniAmbientIntensity(val alpha: Float, val label: String) {
    OFF(0f, "關"),
    LOW(0.26f, "暗"),
    MID(0.38f, "中"),
    HIGH(0.50f, "亮");

    fun next(): OmniAmbientIntensity {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

/**
 * Zero-GPU-blur static ambient glow: fetches cover bitmap, downscales on IO to a tiny
 * [targetW]x[targetH] thumbnail, and scales up with [ContentScale.Crop] + darkening scrim.
 */
@Composable
fun OmniStaticAmbientBackdrop(
    coverUrl: String?,
    intensity: Float,
    modifier: Modifier = Modifier,
    targetW: Int = 48,
    targetH: Int = 64,
) {
    var tinyBitmap by remember(coverUrl, targetW, targetH) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(coverUrl, targetW, targetH, intensity > 0f) {
        if (intensity <= 0f || coverUrl.isNullOrBlank()) {
            tinyBitmap = null
            return@LaunchedEffect
        }
        tinyBitmap = withContext(Dispatchers.IO) {
            runCatching {
                val raw = BiliImageCache.loadBitmap(coverUrl, resizeSuffix = null) ?: return@runCatching null
                Bitmap.createScaledBitmap(raw, targetW.coerceAtLeast(8), targetH.coerceAtLeast(8), true)
            }.getOrNull()
        }
    }

    Box(modifier = modifier.background(Color.Black)) {
        val bmp = tinyBitmap
        if (intensity > 0f && bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.Low,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(intensity.coerceIn(0f, 1f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = (1f - intensity * 0.7f).coerceIn(0.42f, 0.92f))),
            )
        }
    }
}

/**
 * tvOS-style top bar capsule pill:
 * - Unselected: transparent with muted gray text
 * - Selected: 20% white glass capsule
 * - Focused: solid #F5F5F7 plate with #111113 dark ink
 * Focus traversal ONLY highlights; confirmation happens strictly on OK click.
 */
@Composable
fun OmniTvFocusCapsule(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFFF5F5F7)
            selected -> Color.White.copy(alpha = 0.20f)
            else -> Color.Transparent
        },
        animationSpec = tween(140),
        label = "omniCapsuleBg",
    )
    val fg by animateColorAsState(
        targetValue = when {
            focused -> Color(0xFF111113)
            selected -> Color.White
            else -> Color(0xFFB5B8C0)
        },
        animationSpec = tween(140),
        label = "omniCapsuleFg",
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .tvInteractive(interaction, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = GlassType.Body.copy(
                color = fg,
                fontWeight = if (selected || focused) FontWeight.W600 else FontWeight.W500,
            ),
            maxLines = 1,
        )
    }
}

/**
 * Hongguo theater Hero Banner (236.dp height):
 * - Low-res 40x54 static cover Crop backdrop + 4-stop left-to-right scrim + bottom 40.dp fade
 * - Left info zone (`start = 48.dp`, leaving poster width + `84.dp` on right)
 * - Right 156x208.dp (3:4) rounded poster frame (`end = 48.dp`)
 */
@Composable
fun HongguoHeroBanner(
    item: OmniMediaItem?,
    modifier: Modifier = Modifier,
    perfProfile: OmniPerformanceProfile = rememberOmniPerformanceProfile(),
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(236.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFF111114)),
    ) {
        if (perfProfile.enableAmbientBackdrop) {
            OmniStaticAmbientBackdrop(
                coverUrl = item?.cover,
                intensity = 0.85f,
                targetW = 40,
                targetH = 54,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // Left-to-right 4-stop darkening gradient: 0xF0 -> 0xD9 -> 0x8C -> 0x40
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color(0xF00D0D10),
                        0.38f to Color(0xD90D0D10),
                        0.70f to Color(0x8C0D0D10),
                        1.0f to Color(0x400D0D10),
                    ),
                ),
        )
        // Bottom 40.dp transition mask
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        1f to Color(0xE60B0B0E),
                    ),
                ),
        )

        if (item != null) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 48.dp, end = 240.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BasicText(
                    text = item.title.ifBlank { "紅果短劇" },
                    style = GlassType.LargeTitle.copy(
                        color = Color.White,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.W700,
                        lineHeight = 36.sp,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val metaParts = buildList {
                    if (item.author.isNotBlank()) add(item.author)
                    if (item.durationSec > 0) add(formatDurationSec(item.durationSec))
                    if (item.progressSec > 0) add("已看至 ${formatDurationSec(item.progressSec)}")
                }
                if (metaParts.isNotEmpty()) {
                    BasicText(
                        text = metaParts.joinToString(" · "),
                        style = GlassType.Callout.copy(
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(4.dp))
                BasicText(
                    text = "按 OK 立即播放 · ↑↓ 切換劇目列",
                    style = GlassType.Caption.copy(
                        color = Color.White.copy(alpha = 0.56f),
                        fontSize = 12.sp,
                    ),
                )
            }

            if (item.cover.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 48.dp)
                        .width(156.dp)
                        .height(208.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF1F1F24))
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp)),
                ) {
                    BiliAsyncImage(
                        url = item.cover,
                        resizeSuffix = null,
                        maxDecodePx = perfProfile.coverMaxDecodePx,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

/**
 * Hongguo horizontal expanding card:
 * - Collapsed: 112x150.dp (~3:4)
 * - Focused: NO scale (`1.0f`), expands in-place to 290x150.dp (`200ms` Decelerate)
 *   with `3.dp` pure white border (`#FFFFFF`).
 * - Optional Top 10 rank number drawn as hollow outlined numeral on the left.
 */
@Composable
fun HongguoNfCard(
    item: OmniMediaItem,
    onClick: () -> Unit,
    onFocused: (OmniMediaItem) -> Unit,
    modifier: Modifier = Modifier,
    focusModifier: Modifier = Modifier,
    rank: Int? = null,
    liteMode: Boolean = false,
    perfProfile: OmniPerformanceProfile = rememberOmniPerformanceProfile(),
) {
    val effectiveLite = liteMode || perfProfile.isLowPowerTier
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val cardWidth by animateDpAsState(
        targetValue = if (focused && !effectiveLite) 290.dp else 112.dp,
        animationSpec = tween(120, easing = DecelerateEasing),
        label = "nfCardWidth",
    )
    val liteScale = 1.0f
    val infoAlpha by animateFloatAsState(
        targetValue = if (focused && !effectiveLite) 1f else 0f,
        animationSpec = tween(110, easing = DecelerateEasing),
        label = "nfInfoAlpha",
    )

    LaunchedEffect(focused) {
        if (focused) onFocused(item)
    }

    val rankSlotWidth = when {
        rank == null -> 0.dp
        rank >= 10 -> 78.dp
        else -> 48.dp
    }

    Row(
        modifier = modifier.height(150.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        if (rank != null) {
            HollowRankNumeral(
                rank = rank,
                modifier = Modifier
                    .width(rankSlotWidth)
                    .height(135.dp),
            )
        }
        Box(
            modifier = focusModifier
                .width(cardWidth)
                .height(150.dp)
                .graphicsLayer {
                    scaleX = liteScale
                    scaleY = liteScale
                }
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF16161B))
                .then(
                    if (focused) {
                        Modifier.border(3.dp, Color.White, RoundedCornerShape(12.dp))
                    } else {
                        Modifier
                    },
                )
                .tvInteractive(interaction, onClick = onClick),
        ) {
            // Left expanded info panel (fades in during 112 -> 290dp expansion)
            if (infoAlpha > 0.02f) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(178.dp)
                        .align(Alignment.CenterStart)
                        .alpha(infoAlpha),
                ) {
                    if (perfProfile.enableAmbientBackdrop) {
                        OmniStaticAmbientBackdrop(
                            coverUrl = item.cover,
                            intensity = 0.50f,
                            targetW = 24,
                            targetH = 32,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        BasicText(
                            text = item.title,
                            style = GlassType.Headline.copy(
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.W700,
                                lineHeight = 20.sp,
                            ),
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (item.author.isNotBlank()) {
                                BasicText(
                                    text = item.author,
                                    style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.72f)),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (item.durationSec > 0) {
                                BasicText(
                                    text = formatDurationSec(item.durationSec),
                                    style = GlassType.Caption.copy(color = Color(0xFFFF6B6D)),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // Right poster (always intact vertical 112x150dp)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(112.dp)
                    .height(150.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF202026)),
            ) {
                BiliAsyncImage(
                    url = item.cover,
                    resizeSuffix = "@240w_320h_1c.webp",
                    maxDecodePx = perfProfile.coverMaxDecodePx,
                    modifier = Modifier.fillMaxSize(),
                )
                val hasProgress = item.durationSec > 0 && item.progressSec > 0
                val badgeBottomPad = if (hasProgress) 12.dp else 8.dp
                if (rank != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = badgeBottomPad)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (rank <= 3) Color(0xE6ED3B45) else Color(0x8C000000))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        BasicText(
                            text = "TOP $rank",
                            style = GlassType.Badge.copy(color = Color.White, fontSize = 9.sp),
                        )
                    }
                } else if (item.durationSec > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 6.dp, bottom = badgeBottomPad)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0x8C000000))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        BasicText(
                            text = formatDurationSec(item.durationSec),
                            style = GlassType.Badge.copy(color = Color.White, fontSize = 9.sp),
                        )
                    }
                }
                if (hasProgress) {
                    val ratio = (item.progressSec.toFloat() / item.durationSec.toFloat()).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(Color.White.copy(alpha = 0.25f)),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(ratio)
                                .background(Color(0xFFFF4D4F)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HollowRankNumeral(rank: Int, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val text = rank.toString()
        val textSize = size.height * 0.90f
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5.dp.toPx()
            color = Color(0xFFB5B8C0).toArgb()
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color(0xFF0E0E12).toArgb()
            this.textSize = textSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val x = size.width - 2.dp.toPx()
        val y = size.height * 0.92f
        drawContext.canvas.nativeCanvas.drawText(text, x, y, fillPaint)
        drawContext.canvas.nativeCanvas.drawText(text, x, y, strokePaint)
    }
}

/**
 * Hongguo grid poster card (`104x130.dp`, 4:5 ratio, 3-line title).
 * Focus scales to `1.08f`, lifts `10.dp` zIndex (`160ms`), `3.dp` pure white border.
 * Top 1-3 rank badges use coral red `#E6ED3B45`.
 */
@Composable
fun HongguoPosterCard(
    item: OmniMediaItem,
    onClick: () -> Unit,
    onFocused: (OmniMediaItem) -> Unit,
    modifier: Modifier = Modifier,
    rank: Int? = null,
    perfProfile: OmniPerformanceProfile = rememberOmniPerformanceProfile(),
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused && perfProfile.enableFocusBounce) 1.08f else 1.0f,
        animationSpec = tween(120, easing = DecelerateEasing),
        label = "posterScale",
    )

    LaunchedEffect(focused) {
        if (focused) onFocused(item)
    }

    Column(
        modifier = modifier
            .zIndex(if (focused) 10f else 0f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                if (focused && perfProfile.enableFocusShadow) shadowElevation = 10.dp.toPx()
            }
            .tvInteractive(interaction, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(4f / 5f)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1E1E24))
                .then(
                    if (focused) {
                        Modifier.border(3.dp, Color.White, RoundedCornerShape(10.dp))
                    } else {
                        Modifier
                    },
                ),
        ) {
            BiliAsyncImage(
                url = item.cover,
                resizeSuffix = "@240w_300h_1c.webp",
                maxDecodePx = perfProfile.coverMaxDecodePx,
                modifier = Modifier.fillMaxSize(),
            )
            if (rank != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (rank <= 3) Color(0xE6ED3B45) else Color(0x8C000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                ) {
                    BasicText(
                        text = rank.toString(),
                        style = GlassType.Badge.copy(color = Color.White, fontSize = 10.sp),
                    )
                }
            }
            val bottomBadgeText = when {
                item.badge.isNotBlank() -> item.badge
                item.progressSec > 0 -> "續播 ${formatDurationSec(item.progressSec)}"
                item.durationSec > 0 -> formatDurationSec(item.durationSec)
                else -> ""
            }
            if (bottomBadgeText.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = 6.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(Color(0xA6000000))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    BasicText(
                        text = bottomBadgeText,
                        style = GlassType.Badge.copy(color = Color.White, fontSize = 9.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        BasicText(
            text = item.title,
            style = GlassType.Caption.copy(
                color = if (focused) Color.White else GlassPalette.Label,
                fontWeight = if (focused) FontWeight.W600 else FontWeight.W500,
                lineHeight = 14.sp,
            ),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Full Hongguo Theater Home feed with Hero Banner, Top 10 expanding row,
 * recommended expanding row, and 6-column poster grid with row snapping.
 */
@Composable
fun HongguoTheaterHomeFeed(
    items: List<OmniMediaItem>,
    loading: Boolean,
    errorMsg: String?,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onPlayItem: (OmniMediaItem, List<OmniMediaItem>) -> Unit,
    topPadding: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    firstRowFocusRequester: FocusRequester = remember { FocusRequester() },
    topBarFocusRequester: FocusRequester? = null,
) {
    val perfProfile = rememberOmniPerformanceProfile()
    val liteMode = perfProfile.isLowPowerTier
    val listState = rememberLazyListState()
    var pendingFocusedItem by remember(items.firstOrNull()?.id) { mutableStateOf(items.firstOrNull()) }
    var focusedItem by remember(items.firstOrNull()?.id) { mutableStateOf(items.firstOrNull()) }
    val rowMemory = remember { mutableStateMapOf<Int, Int>() }

    // Guide initial content focus straight onto Top 10 card 0 once feed arrives (skip if user already focused a row)
    LaunchedEffect(items.isNotEmpty()) {
        if (items.isNotEmpty() && rowMemory.isEmpty()) {
            delay(80L)
            runCatching { firstRowFocusRequester.requestFocus() }
        }
    }

    // 150ms debounce so rapid D-pad holding doesn't thrash Hero Banner image decoding
    LaunchedEffect(pendingFocusedItem) {
        val target = pendingFocusedItem ?: return@LaunchedEffect
        if (focusedItem?.id == target.id) return@LaunchedEffect
        delay(150L)
        focusedItem = target
    }

    when {
        loading && items.isEmpty() -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText("正在載入紅果短劇...", style = GlassType.Body)
            }
        }
        errorMsg != null && items.isEmpty() -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BasicText(errorMsg, style = GlassType.Body)
                    OmniTvFocusCapsule(text = "重試", selected = true, onClick = onRetry)
                }
            }
        }
        items.isEmpty() -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                BasicText("暫無短劇內容", style = GlassType.Body)
            }
        }
        else -> {
            val topTen = remember(items) { items.take(10) }
            val moreRows = remember(items) { items.drop(10).chunked(6) }

            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(top = topPadding, start = 108.dp, end = 4.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                HongguoHeroBanner(
                    item = focusedItem ?: items.firstOrNull(),
                    perfProfile = perfProfile,
                )

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(top = 6.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    // Row 0: Top 10 expanding shelf with hollow outlined rank numerals
                    item(key = "hg_top10", contentType = "hg_top10") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            BasicText(
                                text = "熱門榜 TOP 10",
                                style = GlassType.Headline.copy(color = Color.White),
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                contentPadding = PaddingValues(end = 24.dp),
                            ) {
                                itemsIndexed(
                                    topTen,
                                    key = { idx, it -> "top_${it.stableKey()}_$idx" },
                                    contentType = { _, _ -> "hg_nf_card" },
                                ) { idx, card ->
                                    HongguoNfCard(
                                        item = card,
                                        rank = idx + 1,
                                        liteMode = liteMode,
                                        perfProfile = perfProfile,
                                        onClick = { onPlayItem(card, items) },
                                        onFocused = {
                                            pendingFocusedItem = it
                                            rowMemory[0] = idx
                                        },
                                        focusModifier = Modifier
                                            .then(if (idx == 0) Modifier.focusRequester(firstRowFocusRequester) else Modifier)
                                            .focusProperties {
                                                // Top 10 card 0 allows LEFT to reach sidebar and UP straight back to top bar
                                                if (topBarFocusRequester != null) up = topBarFocusRequester
                                                if (idx == topTen.lastIndex) right = FocusRequester.Cancel
                                            },
                                    )
                                }
                            }
                        }
                    }

                    // Additional 6-column poster rows
                    itemsIndexed(
                        moreRows,
                        key = { rowIdx, _ -> "hg_grid_$rowIdx" },
                        contentType = { _, _ -> "hg_poster_row" },
                    ) { rowIdx, rowItems ->
                        if (rowIdx >= moreRows.size - perfProfile.beyondBoundsItemCount.coerceAtLeast(1)) {
                            LaunchedEffect(items.size) { onLoadMore() }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rowItems.forEachIndexed { colIdx, card ->
                                HongguoPosterCard(
                                    item = card,
                                    perfProfile = perfProfile,
                                    onClick = { onPlayItem(card, items) },
                                    onFocused = {
                                        pendingFocusedItem = it
                                        rowMemory[rowIdx + 1] = colIdx
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .focusProperties {
                                            // Allow LEFT on col 0 to reach the left nav rail; only clamp RIGHT edge.
                                            if (colIdx == rowItems.lastIndex) right = FocusRequester.Cancel
                                        },
                                )
                            }
                            repeat((6 - rowItems.size).coerceAtLeast(0)) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}
