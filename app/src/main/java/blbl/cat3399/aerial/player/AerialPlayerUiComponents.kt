@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package blbl.cat3399.aerial.player

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import blbl.cat3399.aerial.audio.AerialDolbyRenderersFactory
import blbl.cat3399.aerial.audio.ChipsetProfile
import blbl.cat3399.aerial.audio.DolbyDecoderMode
import blbl.cat3399.aerial.audio.DolbyVisionPolicy
import blbl.cat3399.core.device.DeviceProfileEngine
import blbl.cat3399.player.hdr.DisplayHdrCapabilityTier
import blbl.cat3399.player.hdr.HdrCompatEngine
import blbl.cat3399.player.hdr.HdrDeviceProfile
import blbl.cat3399.player.hdr.HdrModePolicy
import blbl.cat3399.player.hdr.VideoStreamDescriptor
import blbl.cat3399.ui.foundation.TvFocusBoundary
import blbl.cat3399.ui.foundation.TvOverlayHost
import blbl.cat3399.ui.foundation.tvFocusGroup
import blbl.cat3399.ui.theme.BiliGlassBackdropBox
import blbl.cat3399.ui.theme.BiliGlassTokens
import blbl.cat3399.ui.theme.LocalBiliGlassVisualConfig
import blbl.cat3399.aerial.glass.BiliAsyncImage
import blbl.cat3399.aerial.glass.GlassBadge
import blbl.cat3399.aerial.glass.GlassGlyph
import blbl.cat3399.aerial.glass.GlassIcon
import blbl.cat3399.aerial.glass.GlassIconButton
import blbl.cat3399.aerial.glass.GlassMotion
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassPillButton
import blbl.cat3399.aerial.glass.GlassSurface
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.liquidGlassSurface
import blbl.cat3399.aerial.subtitle.DrawerOptionItem
import blbl.cat3399.aerial.audio.AudioDspPolicy
import blbl.cat3399.aerial.subtitle.MediaComprehensiveDrawer
import blbl.cat3399.aerial.subtitle.SubtitleCue
import blbl.cat3399.aerial.subtitle.SubtitleEngine
import blbl.cat3399.aerial.subtitle.SubtitleFontSize
import blbl.cat3399.aerial.subtitle.SubtitleOverlay
import blbl.cat3399.aerial.subtitle.SubtitleTrackOption
import blbl.cat3399.aerial.ui.AerialMainActivity
import blbl.cat3399.aerial.ui.AerialPrefs
import blbl.cat3399.aerial.ui.LocaleHelper
import blbl.cat3399.aerial.ui.formatBiliTimestamp
import blbl.cat3399.aerial.ui.formatDurationSec
import blbl.cat3399.core.api.BiliApi
import blbl.cat3399.core.log.AppLog
import blbl.cat3399.core.model.VideoCard
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.core.ui.Immersive
import blbl.cat3399.feature.player.danmaku.DanmakuConfig
import blbl.cat3399.feature.player.danmaku.DanmakuFontWeight
import blbl.cat3399.feature.player.danmaku.DanmakuLaneDensity
import blbl.cat3399.feature.player.danmaku.DanmakuView
import blbl.cat3399.omni.DouyinQueueDrawer
import blbl.cat3399.omni.HongguoEpisodeGridDrawer
import blbl.cat3399.omni.OmniAmbientIntensity
import blbl.cat3399.omni.OmniAudioTrack
import blbl.cat3399.omni.OmniCapsuleAction
import blbl.cat3399.omni.OmniComment
import blbl.cat3399.omni.OmniCommentsDrawer
import blbl.cat3399.omni.OmniCoreClient
import blbl.cat3399.omni.OmniMediaSourceFactory
import blbl.cat3399.omni.OmniDrawerKind
import blbl.cat3399.omni.OmniHistoryStore
import blbl.cat3399.omni.OmniMediaItem
import blbl.cat3399.omni.OmniPlaylistInfo
import blbl.cat3399.omni.OmniQuality
import blbl.cat3399.omni.OmniStaticAmbientBackdrop
import blbl.cat3399.omni.OmniThreeStateHud
import blbl.cat3399.omni.OmniVerticalCoverOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


/** Single mutually-exclusive drawer state (replaces scattered per-drawer booleans). */
internal enum class ActivePlayerDrawer { NONE, COMPREHENSIVE, COMMENTS, PLAYLIST }

internal enum class PlayerDrawerTab(val label: String) {
    Audio("音質選擇"),
    Quality("畫質選擇"),
    Display("畫面 / 彈幕"),
    Season("合集"),
    Parts("選集 / 推薦"),
    Comments("評論"),
    Diag("晶片與診斷"),
}

internal data class PlayerCommentItem(
    val rpid: Long,
    val uname: String,
    val message: String,
    val ctime: Long,
    val like: Int,
    val rcount: Int,
    val location: String,
)


@Composable
internal fun ErgonomicSeekBar(
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    accentColor: Color,
    onSeekRelative: (Long) -> Unit,
    onSeekAbsolute: (Long) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val trackHeight by animateDpAsState(if (focused) 10.dp else 6.dp, tween(140), label = "seekH")
    var trackWidthPx by remember { mutableStateOf(1) }

    val bufFrac = if (durationMs > 0L) (bufferedMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val playFrac = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .focusable(interactionSource = interaction)
            .onPreviewKeyEvent { ev ->
                if (ev.type == KeyEventType.KeyDown) {
                    when (ev.key) {
                        Key.DirectionLeft -> {
                            onSeekRelative(-10_000L)
                            true
                        }
                        Key.DirectionRight -> {
                            onSeekRelative(10_000L)
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BasicText(
            text = formatDurationSec((positionMs / 1000L).toInt()),
            style = GlassType.Caption.copy(color = if (focused) accentColor else GlassPalette.Label),
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(24.dp)
                .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                .pointerInput(durationMs) {
                    detectTapGestures { offset ->
                        if (durationMs > 0L) {
                            val ratio = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            onSeekAbsolute((durationMs * ratio).toLong())
                        }
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0x28182438)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bufFrac)
                        .fillMaxHeight()
                        .background(Color(0x46182438)),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(playFrac)
                        .fillMaxHeight()
                        .background(accentColor),
                )
            }
            if (focused) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(playFrac.coerceAtLeast(0.01f)),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .liquidGlassSurface(corner = 999.dp, fillColor = Color.White, focused = true, accentBorder = accentColor),
                    )
                }
            }
        }
        BasicText(
            text = formatDurationSec((durationMs / 1000L).toInt()),
            style = GlassType.Caption,
        )
    }
}

@Composable
internal fun RelatedVideoRow(card: VideoCard, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val softWhite = Color(0xFFF2F4F8)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (focused) GlassPalette.Accent.copy(alpha = 0.24f)
                else Color(0xB8141720),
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
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(width = 108.dp, height = 60.dp)
                .clip(RoundedCornerShape(10.dp)),
        ) {
            BiliAsyncImage(
                url = card.coverUrl,
                resizeSuffix = "@320w_180h_1c.webp",
                modifier = Modifier.fillMaxSize(),
            )
            val dur = formatDurationSec(card.durationSec)
            if (dur.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.68f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                ) {
                    BasicText(dur, style = GlassType.Badge.copy(color = Color.White))
                }
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = card.title,
                style = GlassType.Body.copy(
                    color = if (focused) GlassPalette.Accent else softWhite,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.ownerName.isNotBlank()) {
                BasicText(
                    text = card.ownerName,
                    style = GlassType.Caption.copy(color = Color(0xCCCDD5E3)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun PlayerCommentsDrawerContent(
    aid: Long,
    drawerTabFocus: FocusRequester,
    sourceMode: String = "bili",
    omniMediaId: String = "",
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val isOmni = sourceMode in listOf("youtube", "douyin", "hongguo")
    val omniClient = remember(context) { OmniCoreClient(context) }
    val contentKey = if (isOmni) "$sourceMode:$omniMediaId" else "bili:$aid"
    val scope = rememberCoroutineScope()
    var sortHot by remember(contentKey) { mutableStateOf(true) }
    var items by remember(contentKey) { mutableStateOf<List<PlayerCommentItem>>(emptyList()) }
    var page by remember(contentKey) { mutableStateOf(1) }
    var omniCursor by remember(contentKey) { mutableStateOf("") }
    var hasMore by remember(contentKey) { mutableStateOf(true) }
    var isLoading by remember(contentKey) { mutableStateOf(false) }
    var errorMsg by remember(contentKey) { mutableStateOf<String?>(null) }

    var activeRoot by remember(contentKey) { mutableStateOf<PlayerCommentItem?>(null) }
    var subReplies by remember(contentKey) { mutableStateOf<List<PlayerCommentItem>>(emptyList()) }
    var subLoading by remember(contentKey) { mutableStateOf(false) }

    fun parseCommentArray(arr: org.json.JSONArray?): List<PlayerCommentItem> {
        if (arr == null) return emptyList()
        val out = mutableListOf<PlayerCommentItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val rpid = obj.optLong("rpid", 0L)
            if (rpid <= 0L) continue
            val member = obj.optJSONObject("member")
            val content = obj.optJSONObject("content")
            val rc = obj.optJSONObject("reply_control")
            out += PlayerCommentItem(
                rpid = rpid,
                uname = member?.optString("uname", "用戶").orEmpty().ifBlank { "用戶" },
                message = content?.optString("message", "").orEmpty(),
                ctime = obj.optLong("ctime", 0L),
                like = obj.optInt("like", 0),
                rcount = obj.optInt("rcount", 0),
                location = rc?.optString("location", "").orEmpty(),
            )
        }
        return out
    }

    fun loadComments(reset: Boolean, hot: Boolean = sortHot) {
        if (isLoading) return
        if (!isOmni && aid <= 0L) return
        if (isOmni && omniMediaId.isBlank()) return
        if (!reset && !hasMore) return
        val nextPn = if (reset) 1 else page + 1
        isLoading = true
        errorMsg = null
        if (reset) {
            items = emptyList()
            page = 1
            omniCursor = ""
            hasMore = true
        }
        scope.launch {
            if (isOmni) {
                runCatching {
                    omniClient.getComments(sourceMode, omniMediaId, if (reset) "" else omniCursor)
                }.onSuccess { (list, next) ->
                    val parsed = list.mapIndexed { idx, c ->
                        PlayerCommentItem(
                            rpid = c.id.toLongOrNull() ?: (items.size + idx + 1).toLong(),
                            uname = c.author.ifBlank { "用戶" },
                            message = c.content,
                            ctime = 0L,
                            like = c.likeCount.toInt(),
                            rcount = 0,
                            location = c.timeText,
                        )
                    }
                    items = if (reset) parsed else (items + parsed).distinctBy { it.rpid }
                    omniCursor = next
                    hasMore = next.isNotBlank() && parsed.isNotEmpty()
                }.onFailure { err ->
                    errorMsg = err.message ?: "評論載入失敗或暫不支援"
                    hasMore = false
                }
            } else {
                runCatching {
                    BiliApi.commentPage(
                        type = 1,
                        oid = aid,
                        sort = if (hot) 1 else 0,
                        pn = nextPn,
                        ps = 20,
                        noHot = 1,
                    )
                }.onSuccess { data ->
                    val parsed = parseCommentArray(data.optJSONArray("replies"))
                    items = if (reset) parsed else (items + parsed).distinctBy { it.rpid }
                    page = nextPn
                    hasMore = parsed.size >= 15
                }.onFailure { err ->
                    errorMsg = err.message ?: "評論載入失敗或已關閉"
                    hasMore = false
                }
            }
            isLoading = false
        }
    }

    fun loadSubReplies(root: PlayerCommentItem) {
        activeRoot = root
        subReplies = emptyList()
        subLoading = true
        scope.launch {
            runCatching {
                BiliApi.commentRepliesPage(type = 1, oid = aid, rootRpid = root.rpid, pn = 1, ps = 10)
            }.onSuccess { data ->
                subReplies = parseCommentArray(data.optJSONArray("replies"))
            }
            subLoading = false
        }
    }

    LaunchedEffect(contentKey, sortHot) {
        if (isOmni) {
            if (omniMediaId.isNotBlank()) loadComments(reset = true, hot = sortHot)
        } else if (aid > 0L) {
            loadComments(reset = true, hot = sortHot)
        }
    }

    val isDark = LocalBiliGlassVisualConfig.current.m3Tonal.isDark
    val fgPrimary = if (isDark) Color(0xFFF2F4F8) else Color(0xFF14181F)
    val fgMuted = if (isDark) Color(0xCCCDD5E3) else Color(0x99384252)
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val root = activeRoot
        if (root != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GlassPillButton(
                    text = "返回評論列表",
                    selected = false,
                    accentColor = GlassPalette.Accent,
                    modifier = Modifier.focusProperties { up = drawerTabFocus },
                    onClick = { activeRoot = null },
                )
                BasicText("樓中樓回覆", style = GlassType.Headline.copy(color = fgPrimary))
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "root_${root.rpid}", contentType = "comment_root") {
                    PlayerCommentCard(item = root, isRoot = true, onClick = {})
                }
                if (subLoading) {
                    item(contentType = "loading") {
                        BasicText("正在載入回覆...", style = GlassType.Caption.copy(color = fgMuted))
                    }
                } else if (subReplies.isEmpty()) {
                    item(contentType = "empty") {
                        BasicText("暫無更多回覆", style = GlassType.Caption.copy(color = fgMuted))
                    }
                } else {
                    itemsIndexed(
                        subReplies,
                        key = { _, c -> "sub_${c.rpid}" },
                        contentType = { _, _ -> "comment_sub" },
                    ) { _, c ->
                        PlayerCommentCard(item = c, isRoot = false, onClick = {})
                    }
                }
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassPillButton(
                    text = "熱門",
                    selected = sortHot,
                    accentColor = GlassPalette.Accent,
                    onClick = { if (!sortHot) sortHot = true },
                )
                GlassPillButton(
                    text = "最新",
                    selected = !sortHot,
                    accentColor = GlassPalette.Accent,
                    onClick = { if (sortHot) sortHot = false },
                )
            }
            if (!isOmni && aid <= 0L) {
                BasicText("無法取得評論（缺少影片 AID）", style = GlassType.Callout.copy(color = fgMuted))
            } else if (items.isEmpty() && isLoading) {
                BasicText("正在載入評論...", style = GlassType.Callout.copy(color = fgMuted))
            } else if (items.isEmpty() && errorMsg != null) {
                BasicText(errorMsg.orEmpty(), style = GlassType.Callout.copy(color = fgMuted))
            } else if (items.isEmpty()) {
                BasicText("暫無評論", style = GlassType.Callout.copy(color = fgMuted))
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items,
                        key = { _, c -> c.rpid },
                        contentType = { _, _ -> "comment_item" },
                    ) { idx, c ->
                        if (idx >= items.lastIndex - 3 && hasMore && !isLoading) {
                            LaunchedEffect(idx, items.size) { loadComments(reset = false) }
                        }
                        PlayerCommentCard(
                            item = c,
                            isRoot = false,
                            onClick = { if (c.rcount > 0) loadSubReplies(c) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerCommentCard(
    item: PlayerCommentItem,
    isRoot: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val ts = formatBiliTimestamp(item.ctime)
    val metaLine = buildString {
        append(item.uname)
        if (ts.isNotEmpty()) append(" · $ts")
        if (item.location.isNotBlank()) append(" · ${item.location}")
    }
    val isDark = LocalBiliGlassVisualConfig.current.m3Tonal.isDark
    val fgPrimary = if (isDark) Color(0xFFF2F4F8) else Color(0xFF14181F)
    val fgMuted = if (isDark) Color(0xCCCDD5E3) else Color(0x99384252)
    val fgSubtle = if (isDark) Color(0x99B8C2D4) else Color(0x804A5568)
    val cardBgRoot = if (isDark) Color(0xCC1E2430) else Color(0xE8E6EBF2)
    val cardBgNormal = if (isDark) Color(0xB8141720) else Color(0xDCF7F9FC)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    focused -> GlassPalette.Accent.copy(alpha = 0.24f)
                    isRoot -> cardBgRoot
                    else -> cardBgNormal
                },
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        BasicText(
            text = metaLine,
            style = GlassType.Caption.copy(color = fgMuted),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        BasicText(
            text = item.message,
            style = GlassType.Body.copy(color = fgPrimary),
            softWrap = true,
        )
        BasicText(
            text = buildString {
                append("讚 ${item.like}")
                if (item.rcount > 0) append(" · ${item.rcount} 條回覆 ›")
            },
            style = GlassType.Caption.copy(color = if (focused) GlassPalette.Accent else fgSubtle),
        )
    }
}
