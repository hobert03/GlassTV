package blbl.cat3399.omni

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import blbl.cat3399.aerial.glass.BiliAsyncImage
import blbl.cat3399.aerial.glass.GlassBadge
import blbl.cat3399.aerial.glass.GlassGlyph
import blbl.cat3399.aerial.glass.GlassIcon
import blbl.cat3399.aerial.glass.GlassMotion
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassPillButton
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.tvInteractive
import blbl.cat3399.aerial.ui.formatDurationSec

enum class OmniDrawerKind {
    None,
    Comments,
    Episodes,
    Queue,
}

data class OmniCapsuleAction(
    val id: String,
    val icon: GlassIcon,
    val label: String,
    val active: Boolean = false,
    val accent: Color = Color.White,
    val onClick: () -> Unit,
)

/**
 * Opaque black static cover mask shown until ExoPlayer fires `onRenderedFirstFrame`.
 * Prevents black flicker on episode switch; spinner is delayed by 1000ms.
 */
@Composable
fun OmniVerticalCoverOverlay(
    coverUrl: String?,
    isHongguo: Boolean,
    episodeLabel: String?,
    showCover: Boolean,
    showDelayedSpinner: Boolean,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = showCover,
        enter = fadeIn(tween(80)),
        exit = fadeOut(tween(180)),
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (!coverUrl.isNullOrBlank()) {
                OmniStaticAmbientBackdrop(
                    coverUrl = coverUrl,
                    intensity = 0.26f,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (isHongguo && !episodeLabel.isNullOrBlank()) {
                    BasicText(
                        text = episodeLabel,
                        style = GlassType.LargeTitle.copy(
                            color = Color.White,
                            fontSize = 36.sp,
                            fontWeight = FontWeight.W700,
                        ),
                    )
                }
                if (showDelayedSpinner) {
                    BasicText(
                        text = "正在緩衝串流...",
                        style = GlassType.Body.copy(color = Color.White.copy(alpha = 0.78f)),
                    )
                }
            }
        }
    }
}

/**
 * Three-state 9:16 vertical HUD:
 * 1. Preview (4.5s, non-focusable): bottom-left info + thin 3.dp progress bar
 * 2. Immersive: clean video frame
 * 3. Bystander / Focused right glass capsule (`84.dp` wide, `42.dp` corner):
 *    shows automatically on pause without stealing focus; pressing RIGHT/MENU moves focus in.
 */
@Composable
fun OmniThreeStateHud(
    isHongguo: Boolean,
    title: String,
    author: String,
    episodeBadge: String?,
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    previewVisible: Boolean,
    capsuleVisible: Boolean,
    capsuleFocused: Boolean,
    actions: List<OmniCapsuleAction>,
    capsuleFirstFocus: FocusRequester,
    contentPaddingStart: androidx.compose.ui.unit.Dp = 28.dp,
    contentPaddingEnd: androidx.compose.ui.unit.Dp = 112.dp,
    capsuleEndPadding: androidx.compose.ui.unit.Dp = 10.dp,
    modifier: Modifier = Modifier,
) {
    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Box(modifier = modifier.fillMaxSize()) {
        // Bottom-left preview info (non-focusable, never steals UP/DOWN keys)
        AnimatedVisibility(
            visible = previewVisible || !isPlaying,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(240)),
            modifier = Modifier.align(Alignment.BottomStart),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color(0xCC000000),
                        ),
                    )
                    .padding(
                        start = contentPaddingStart,
                        end = contentPaddingEnd,
                        top = 48.dp,
                        bottom = 24.dp,
                    ),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isHongguo && !episodeBadge.isNullOrBlank()) {
                        GlassBadge(
                            text = episodeBadge,
                            bgColor = Color(0xE6FF4D4F),
                            textColor = Color.White,
                        )
                    }
                    if (!isHongguo && author.isNotBlank()) {
                        BasicText(
                            text = "@$author",
                            style = GlassType.Title.copy(color = Color.White, fontWeight = FontWeight.W700),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (title.isNotBlank()) {
                        BasicText(
                            text = title,
                            style = GlassType.Body.copy(color = Color.White.copy(alpha = 0.92f)),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    val hint = if (isHongguo) {
                        "↑↓ 換集 · OK 暫停 · → 操作欄 · 長按 OK 選單"
                    } else {
                        "↑↓ 切條 · OK 暫停 · → 操作欄 · 長按 OK 選單"
                    }
                    BasicText(
                        text = hint,
                        style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.62f)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Bottom full-width 3.dp progress bar (with timestamps when paused/previewing)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
        ) {
            if (!isPlaying && durationMs > 0L) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = contentPaddingStart, end = contentPaddingEnd, top = 4.dp, bottom = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    BasicText(
                        text = formatDurationSec((positionMs / 1000L).toInt()),
                        style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.85f)),
                    )
                    BasicText(
                        text = formatDurationSec((durationMs / 1000L).toInt()),
                        style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.65f)),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (!isPlaying) 5.dp else 3.dp)
                    .background(Color.White.copy(alpha = 0.22f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress)
                        .background(if (isHongguo) Color(0xFFFF4D4F) else Color.White),
                )
            }
        }

        // Right-side liquid glass capsule (80.dp wide, 40.dp corner, vertically centered, symmetric with left nav rail)
        AnimatedVisibility(
            visible = capsuleVisible || !isPlaying,
            enter = slideInHorizontally(tween(190, easing = GlassMotion.EaseOut)) { it / 2 } + fadeIn(tween(160)),
            exit = slideOutHorizontally(tween(180)) { it / 2 } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = capsuleEndPadding),
        ) {
            Column(
                modifier = Modifier
                    .width(80.dp)
                    .clip(RoundedCornerShape(40.dp))
                    .background(Color(0xD916161A))
                    .border(
                        1.dp,
                        if (capsuleFocused) Color.White.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.16f),
                        RoundedCornerShape(40.dp),
                    )
                    .padding(vertical = 12.dp, horizontal = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                actions.forEachIndexed { idx, action ->
                    CapsuleActionItem(
                        action = action,
                        modifier = if (idx == 0) Modifier.focusRequester(capsuleFirstFocus) else Modifier,
                    )
                }
            }
        }
    }
}

@Composable
private fun CapsuleActionItem(
    action: OmniCapsuleAction,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bg = when {
        focused -> Color(0xFFF5F5F7)
        action.active -> action.accent.copy(alpha = 0.24f)
        else -> Color.Transparent
    }
    val fg = when {
        focused -> Color(0xFF111113)
        action.active -> action.accent
        else -> Color.White.copy(alpha = 0.90f)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(bg)
            .tvInteractive(interaction, onClick = action.onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        GlassGlyph(action.icon, fg, size = 22.dp)
        BasicText(
            text = action.label,
            style = GlassType.Badge.copy(color = fg, fontSize = 10.sp),
            maxLines = 1,
        )
    }
}

/**
 * Right-side slide-in Comments drawer (Amor5207 style):
 * width `clamp(340.dp, 44% screen, 424.dp)`, `top/bottom = 10.dp, end = 12.dp`,
 * corner `20.dp`, bg `#EE141A18` + `1.dp` border, slides `0.45*w` in `210ms`.
 */
@Composable
fun OmniCommentsDrawer(
    visible: Boolean,
    comments: List<OmniComment>,
    loading: Boolean,
    errorMsg: String?,
    onLoadMore: () -> Unit,
    onClose: () -> Unit,
    initialFocus: FocusRequester,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val drawerW = (maxWidth * 0.44f).coerceIn(340.dp, 424.dp)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0f to Color(0x12000000),
                            1f to Color(0x80000000),
                        ),
                    ),
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(tween(140, easing = DecelerateEasing)) { (it * 0.45f).toInt() } + fadeIn(tween(120)),
            exit = slideOutHorizontally(tween(120)) { (it * 0.45f).toInt() } + fadeOut(tween(100)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 10.dp, bottom = 10.dp, end = 12.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(drawerW)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xEE141A18))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText("評論 (${comments.size})", style = GlassType.Title.copy(color = Color.White))
                    GlassPillButton(
                        text = "關閉",
                        onClick = onClose,
                        modifier = Modifier.focusRequester(initialFocus),
                    )
                }
                when {
                    loading && comments.isEmpty() -> {
                        BasicText("載入評論中...", style = GlassType.Callout)
                    }
                    errorMsg != null && comments.isEmpty() -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            BasicText(errorMsg, style = GlassType.Callout.copy(color = GlassPalette.Red))
                            if (onRetry != null) {
                                GlassPillButton(
                                    text = "重試載入評論",
                                    selected = true,
                                    accentColor = GlassPalette.Accent,
                                    onClick = onRetry,
                                )
                            }
                        }
                    }
                    comments.isEmpty() -> {
                        BasicText("暫無評論", style = GlassType.Callout)
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            itemsIndexed(comments, key = { idx, c -> "${c.id}_$idx" }) { idx, c ->
                                if (idx >= comments.size - 4) {
                                    LaunchedEffect(comments.size) { onLoadMore() }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Color.White.copy(alpha = 0.06f))
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        BasicText(
                                            text = c.author.ifBlank { "用戶" },
                                            style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.72f)),
                                        )
                                        if (c.likeCount > 0) {
                                            BasicText(
                                                text = "♥ ${c.likeCount}",
                                                style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.56f)),
                                            )
                                        }
                                    }
                                    BasicText(
                                        text = c.content,
                                        style = GlassType.Body.copy(color = Color.White),
                                    )
                                    if (c.timeText.isNotBlank()) {
                                        BasicText(
                                            text = c.timeText,
                                            style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.45f)),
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

/**
 * Hongguo right-side Episode Grid Drawer (GuoDuo-TV style):
 * width `min(470.dp, 48% screen)`, `end = 36.dp, top/bottom = 24.dp`,
 * corner `28.dp`, bg `#EB1C1C1F` + 60% dark scrim, 220ms slide-in.
 * Automatically groups into 100-episode tabs when `episodes.size > 100`.
 * 5-column grid (`52.dp` height, `10.dp` spacing).
 */
@Composable
fun HongguoEpisodeGridDrawer(
    visible: Boolean,
    dramaTitle: String,
    episodes: List<OmniMediaItem>,
    currentEpisodeId: String,
    digitBuffer: String,
    onSelectEpisode: (OmniMediaItem, Int) -> Unit,
    onClose: () -> Unit,
    initialFocus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    val curGlobalIdx = episodes.indexOfFirst { it.id == currentEpisodeId }.coerceAtLeast(0)
    val chunkSize = 100
    val chunkCount = ((episodes.size + chunkSize - 1) / chunkSize).coerceAtLeast(1)
    var activeChunk by remember(visible, curGlobalIdx) {
        mutableIntStateOf((curGlobalIdx / chunkSize).coerceIn(0, chunkCount - 1))
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val drawerW = minOf(470.dp, maxWidth * 0.48f)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000)),
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(tween(150, easing = DecelerateEasing)) { it } + fadeIn(tween(120)),
            exit = slideOutHorizontally(tween(120)) { it } + fadeOut(tween(100)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 36.dp, top = 24.dp, bottom = 24.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(drawerW)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color(0xEB1C1C1F))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val headerText = if (digitBuffer.isNotBlank()) "跳轉集數：$digitBuffer" else "短劇選集 (${episodes.size})"
                    BasicText(headerText, style = GlassType.Title.copy(color = Color.White))
                    GlassPillButton(text = "關閉", onClick = onClose)
                }

                // Current drama mini card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    BasicText(
                        text = "$dramaTitle · 當前第 ${curGlobalIdx + 1} 集",
                        style = GlassType.Callout.copy(color = Color.White.copy(alpha = 0.85f)),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                // 100-episode segment tabs when > 100 episodes
                if (episodes.size > chunkSize) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        itemsIndexed((0 until chunkCount).toList()) { idx, _ ->
                            val start = idx * chunkSize + 1
                            val end = minOf((idx + 1) * chunkSize, episodes.size)
                            OmniTvFocusCapsule(
                                text = "$start-$end",
                                selected = activeChunk == idx,
                                onClick = { activeChunk = idx },
                            )
                        }
                    }
                }

                val sliceStart = activeChunk * chunkSize
                val sliceEnd = minOf(sliceStart + chunkSize, episodes.size)
                val visibleSlice = if (episodes.isNotEmpty() && sliceStart < sliceEnd) {
                    episodes.subList(sliceStart, sliceEnd)
                } else {
                    emptyList()
                }
                val rows = visibleSlice.chunked(5)
                val targetLocalIdx = (curGlobalIdx - sliceStart).takeIf { it in visibleSlice.indices } ?: 0

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    itemsIndexed(rows) { rowIdx, rowEps ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowEps.forEachIndexed { colIdx, ep ->
                                val localIdx = rowIdx * 5 + colIdx
                                val globalIdx = sliceStart + localIdx
                                val isCur = ep.id == currentEpisodeId
                                val interaction = remember { MutableInteractionSource() }
                                val focused by interaction.collectIsFocusedAsState()
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(52.dp)
                                        .then(if (localIdx == targetLocalIdx) Modifier.focusRequester(initialFocus) else Modifier)
                                        .focusProperties {
                                            if (colIdx == 0) left = FocusRequester.Cancel
                                            if (colIdx == rowEps.lastIndex) right = FocusRequester.Cancel
                                        }
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            when {
                                                focused -> Color(0xFFF5F5F7)
                                                isCur -> Color(0xFFFF4D4F)
                                                else -> Color.White.copy(alpha = 0.10f)
                                            },
                                        )
                                        .tvInteractive(interaction, onClick = { onSelectEpisode(ep, globalIdx) }),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BasicText(
                                        text = "${globalIdx + 1}",
                                        style = GlassType.Body.copy(
                                            color = if (focused) Color(0xFF111113) else Color.White,
                                            fontWeight = if (isCur || focused) FontWeight.W700 else FontWeight.W500,
                                        ),
                                        maxLines = 1,
                                    )
                                }
                            }
                            repeat((5 - rowEps.size).coerceAtLeast(0)) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Douyin recommendation queue side drawer for quick jumping.
 */
@Composable
fun DouyinQueueDrawer(
    visible: Boolean,
    queue: List<OmniMediaItem>,
    currentIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onClose: () -> Unit,
    initialFocus: FocusRequester,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val drawerW = (maxWidth * 0.42f).coerceIn(320.dp, 410.dp)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x80000000)),
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(tween(140, easing = DecelerateEasing)) { (it * 0.45f).toInt() } + fadeIn(tween(120)),
            exit = slideOutHorizontally(tween(120)) { (it * 0.45f).toInt() } + fadeOut(tween(100)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 12.dp, bottom = 12.dp, end = 12.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(drawerW)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xEE141418))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText("推薦佇列 (${queue.size})", style = GlassType.Title.copy(color = Color.White))
                    GlassPillButton(text = "關閉", onClick = onClose)
                }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(queue, key = { idx, it -> "${it.id}_$idx" }) { idx, item ->
                        val isCur = idx == currentIndex
                        val interaction = remember { MutableInteractionSource() }
                        val focused by interaction.collectIsFocusedAsState()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (isCur) Modifier.focusRequester(initialFocus) else Modifier)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        focused -> Color(0xFFF5F5F7)
                                        isCur -> Color.White.copy(alpha = 0.18f)
                                        else -> Color.White.copy(alpha = 0.06f)
                                    },
                                )
                                .tvInteractive(interaction, onClick = { onSelectIndex(idx) })
                                .padding(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(58.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xFF222228)),
                            ) {
                                BiliAsyncImage(
                                    url = item.cover,
                                    resizeSuffix = null,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                BasicText(
                                    text = item.title.ifBlank { "影片 ${idx + 1}" },
                                    style = GlassType.Caption.copy(
                                        color = if (focused) Color(0xFF111113) else Color.White,
                                        fontWeight = if (isCur || focused) FontWeight.W600 else FontWeight.W500,
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (item.author.isNotBlank()) {
                                    BasicText(
                                        text = "@${item.author}",
                                        style = GlassType.Badge.copy(
                                            color = if (focused) Color(0xFF55555C) else Color.White.copy(alpha = 0.56f),
                                        ),
                                        maxLines = 1,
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
