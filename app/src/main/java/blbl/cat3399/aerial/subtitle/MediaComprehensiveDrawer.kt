package blbl.cat3399.aerial.subtitle

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.tvInteractive
import blbl.cat3399.omni.rememberOmniPerformanceProfile
import kotlinx.coroutines.delay

enum class ComprehensiveTab(val label: String) {
    QUALITY("清晰度"),
    AUDIO("音質"),
    SUBTITLE("字幕"),
    SPEED("倍速"),
}

data class DrawerOptionItem(
    val id: String,
    val label: String,
    val subtitle: String = "",
    val selected: Boolean = false,
)

/**
 * Zero-GPU-blur 4-tab right-side drawer ("綜合") for 16:9 playback:
 * Tabs: 清晰度 / 音質 / 字幕 / 倍速
 * - D-Pad LEFT/RIGHT switches tabs
 * - D-Pad UP/DOWN navigates options
 * - BACK closes drawer and restores focus to the "綜合" button
 */
@Composable
fun MediaComprehensiveDrawer(
    visible: Boolean,
    qualityOptions: List<DrawerOptionItem>,
    audioOptions: List<DrawerOptionItem>,
    subtitleOptions: List<DrawerOptionItem>,
    subtitleFontSize: SubtitleFontSize,
    subtitleHint: String?,
    speed: Float,
    audioStatus: String?,
    onSelectSpeed: (Float) -> Unit,
    onSelectQuality: (String) -> Unit,
    onSelectAudio: (String) -> Unit,
    onSelectSubtitle: (String?) -> Unit,
    onSelectSubtitleFontSize: (SubtitleFontSize) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val perf = rememberOmniPerformanceProfile()
    val tabs = ComprehensiveTab.entries
    var tabIdx by remember { mutableIntStateOf(0) }
    val firstOptionFocus = remember { FocusRequester() }
    val drawerRootFocus = remember { FocusRequester() }
    val openedAtMs = remember(visible) { SystemClock.uptimeMillis() }

    LaunchedEffect(visible, tabIdx) {
        if (visible) {
            delay(80L)
            val focused = runCatching { firstOptionFocus.requestFocus(); true }.getOrDefault(false)
            if (!focused) {
                runCatching { drawerRootFocus.requestFocus() }
            }
        }
    }

    val slideDuration = if (perf.enableFocusBounce) 160 else 90

    Box(modifier = modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(100)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000)),
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = slideInHorizontally(tween(slideDuration)) { (it * 0.45f).toInt() } + fadeIn(tween(110)),
            exit = slideOutHorizontally(tween(110)) { (it * 0.45f).toInt() } + fadeOut(tween(90)),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(top = 18.dp, bottom = 18.dp, end = 18.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(380.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xF2121318))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .padding(18.dp)
                    .focusRequester(drawerRootFocus)
                    .focusable()
                    .onPreviewKeyEvent { keyEv ->
                        val ev = keyEv.nativeKeyEvent
                        if (ev.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                        when (ev.keyCode) {
                            KeyEvent.KEYCODE_BACK,
                            KeyEvent.KEYCODE_ESCAPE,
                            KeyEvent.KEYCODE_BUTTON_B,
                            -> {
                                if (ev.downTime >= openedAtMs && ev.repeatCount == 0) {
                                    onClose()
                                }
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_LEFT -> {
                                tabIdx = (tabIdx - 1).coerceAtLeast(0)
                                true
                            }
                            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                tabIdx = (tabIdx + 1).coerceAtMost(tabs.lastIndex)
                                true
                            }
                            else -> false
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = "綜合",
                        style = GlassType.Title.copy(color = Color.White, fontWeight = FontWeight.SemiBold),
                    )
                    BasicText(
                        text = "← → 切頁 · 返回關閉",
                        style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.50f)),
                    )
                }

                // 4-tab header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    tabs.forEachIndexed { idx, tab ->
                        val selected = idx == tabIdx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) Color.White.copy(alpha = 0.92f) else Color.Transparent)
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            BasicText(
                                text = tab.label,
                                style = GlassType.Callout.copy(
                                    color = if (selected) Color(0xFF111113) else Color.White.copy(alpha = 0.72f),
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                ),
                                maxLines = 1,
                            )
                        }
                    }
                }

                val activeTab = tabs[tabIdx]
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    when (activeTab) {
                        ComprehensiveTab.QUALITY -> {
                            if (qualityOptions.isEmpty()) {
                                item {
                                    EmptyDrawerHint("目前串流無可切換清晰度")
                                }
                            } else {
                                itemsIndexed(qualityOptions, key = { _, it -> "q_${it.id}" }) { idx, opt ->
                                    DrawerOptionRow(
                                        item = opt,
                                        modifier = if (idx == 0) Modifier.focusRequester(firstOptionFocus) else Modifier,
                                        onClick = { onSelectQuality(opt.id) },
                                    )
                                }
                            }
                        }
                        ComprehensiveTab.AUDIO -> {
                            if (!audioStatus.isNullOrBlank()) {
                                item(key = "audio_status") { EmptyDrawerHint(audioStatus) }
                            }
                            if (audioOptions.isEmpty()) {
                                item {
                                    EmptyDrawerHint("目前串流無可切換音質／音軌")
                                }
                            } else {
                                itemsIndexed(audioOptions, key = { _, it -> "a_${it.id}" }) { idx, opt ->
                                    DrawerOptionRow(
                                        item = opt,
                                        modifier = if (idx == 0) Modifier.focusRequester(firstOptionFocus) else Modifier,
                                        onClick = { onSelectAudio(opt.id) },
                                    )
                                }
                            }
                        }
                        ComprehensiveTab.SPEED -> {
                            itemsIndexed(DRAWER_SPEEDS, key = { _, v -> "spd_$v" }) { idx, v ->
                                DrawerOptionRow(
                                    item = DrawerOptionItem(
                                        id = v.toString(),
                                        label = "${v}x",
                                        subtitle = if (v == 1.0f) "原速直通" else "保真變速",
                                        selected = v == speed,
                                    ),
                                    modifier = if (idx == 0) Modifier.focusRequester(firstOptionFocus) else Modifier,
                                    onClick = { onSelectSpeed(v) },
                                )
                            }
                            if (!audioStatus.isNullOrBlank()) {
                                item(key = "speed_status") { EmptyDrawerHint(audioStatus) }
                            }
                        }
                        ComprehensiveTab.SUBTITLE -> {
                            val noneSelected = subtitleOptions.none { it.selected }
                            item(key = "sub_off") {
                                DrawerOptionRow(
                                    item = DrawerOptionItem(
                                        id = "__off__",
                                        label = "關閉字幕",
                                        selected = noneSelected,
                                    ),
                                    modifier = Modifier.focusRequester(firstOptionFocus),
                                    onClick = { onSelectSubtitle(null) },
                                )
                            }
                            itemsIndexed(subtitleOptions, key = { _, it -> "s_${it.id}" }) { _, opt ->
                                DrawerOptionRow(
                                    item = opt,
                                    onClick = { onSelectSubtitle(opt.id) },
                                )
                            }
                            if (!subtitleHint.isNullOrBlank()) {
                                item(key = "sub_hint") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color.White.copy(alpha = 0.06f))
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                    ) {
                                        BasicText(
                                            text = subtitleHint,
                                            style = GlassType.Caption.copy(color = Color.White.copy(alpha = 0.72f)),
                                        )
                                    }
                                }
                            }
                            item(key = "sub_size_header") {
                                BasicText(
                                    text = "字幕字號",
                                    style = GlassType.Caption.copy(
                                        color = Color.White.copy(alpha = 0.56f),
                                        fontWeight = FontWeight.Medium,
                                    ),
                                    modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                                )
                            }
                            item(key = "sub_size_row") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    SubtitleFontSize.entries.forEach { sz ->
                                        val interaction = remember { MutableInteractionSource() }
                                        val focused by interaction.collectIsFocusedAsState()
                                        val active = sz == subtitleFontSize
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(
                                                    when {
                                                        focused -> Color.White
                                                        active -> GlassPalette.Accent.copy(alpha = 0.30f)
                                                        else -> Color.White.copy(alpha = 0.08f)
                                                    },
                                                )
                                                .tvInteractive(interaction, onClick = { onSelectSubtitleFontSize(sz) })
                                                .padding(vertical = 9.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            BasicText(
                                                text = sz.label,
                                                style = GlassType.Callout.copy(
                                                    color = if (focused) Color(0xFF111113) else Color.White,
                                                    fontWeight = if (active || focused) FontWeight.SemiBold else FontWeight.Normal,
                                                ),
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
}

private val DRAWER_SPEEDS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f)

@Composable
private fun DrawerOptionRow(
    item: DrawerOptionItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val bg = when {
        focused -> Color(0xFFF5F5F7)
        item.selected -> Color.White.copy(alpha = 0.16f)
        else -> Color.White.copy(alpha = 0.06f)
    }
    val fg = if (focused) Color(0xFF111113) else Color.White
    val subFg = if (focused) Color(0xFF44444A) else Color.White.copy(alpha = 0.62f)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(
                width = if (item.selected && !focused) 1.dp else 0.dp,
                color = if (item.selected && !focused) Color.White.copy(alpha = 0.36f) else Color.Transparent,
                shape = RoundedCornerShape(14.dp),
            )
            .tvInteractive(interaction, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = item.label,
                style = GlassType.Callout.copy(
                    color = fg,
                    fontWeight = if (item.selected || focused) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 15.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                BasicText(
                    text = item.subtitle,
                    style = GlassType.Caption.copy(color = subFg),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (item.selected) {
            BasicText(
                text = "✓",
                style = GlassType.Callout.copy(color = if (focused) Color(0xFF111113) else GlassPalette.Accent, fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun EmptyDrawerHint(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 14.dp, vertical = 16.dp),
    ) {
        BasicText(
            text = text,
            style = GlassType.Callout.copy(color = Color.White.copy(alpha = 0.62f)),
        )
    }
}
