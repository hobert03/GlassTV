package blbl.cat3399.omni

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import blbl.cat3399.aerial.glass.BiliAsyncImage
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassPillButton
import blbl.cat3399.aerial.glass.GlassType
import blbl.cat3399.aerial.glass.tvInteractive
import kotlinx.coroutines.launch

/**
 * YouTube Shorts 6-column 9:16 vertical card grid page.
 *
 * Intentionally avoids auto-playing on focus/mount so moving past "Shorts" on the left
 * nav rail never triggers accidental playback. Clicking a card launches Track B
 * (`OmniPlayerOverlay`) with the loaded Shorts list as a continuous UP/DOWN swipe queue.
 *
 * Note: `tvcore_go` currently has no dedicated `channel=shorts` tab in `mode_youtube.go`,
 * so we extract `isVertical` Shorts from `home` feed and supplement via `search("shorts")`.
 */
@Composable
fun OmniShortsPage(
    omniReady: Boolean,
    omniStarting: Boolean = false,
    omniError: String? = null,
    onRetryOmni: () -> Unit = {},
    onExitToNavRail: () -> Unit = {},
    onOpenChannel: (authorId: String, authorName: String) -> Unit = { _, _ -> },
    onPlayOmniVideo: (OmniMediaItem, List<OmniMediaItem>) -> Unit = { _, _ -> },
    onCoverFocused: (String?) -> Unit = {},
) {
    val context = LocalContext.current
    val client = remember(context) { OmniCoreClient(context) }

    OmniDouyinFeedPlayer(
        omniReady = omniReady,
        omniStarting = omniStarting,
        omniError = omniError,
        onRetryOmni = onRetryOmni,
        onExitToNavRail = onExitToNavRail,
        onOpenChannel = onOpenChannel,
        mode = "youtube",
        feedLabel = "YouTube Shorts",
        customFeedLoader = { cursor ->
            val collected = mutableListOf<OmniMediaItem>()
            if (cursor.isBlank()) {
                runCatching { client.getFeed("youtube", "home", "") }
                    .onSuccess { (homeItems, _) ->
                        collected += homeItems.filter { it.isVertical || it.aspect == "9:16" }
                    }
            }
            val (searchItems, next) = client.search("youtube", "shorts", cursor)
            val verticalOnly = searchItems.filter { it.isVertical || it.aspect == "9:16" }
            collected += (if (verticalOnly.isNotEmpty()) verticalOnly else searchItems)
                .map { it.copy(isVertical = true, aspect = "9:16") }
            collected.distinctBy { it.stableKey() } to next
        },
    )
}

@Composable
internal fun OmniShortGridCard(
    item: OmniMediaItem,
    onClick: () -> Unit,
    onFocused: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val perf = rememberOmniPerformanceProfile()
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    LaunchedEffect(focused) {
        if (focused) onFocused?.invoke()
    }
    Column(
        modifier = modifier
            .graphicsLayer {
                val s = if (focused && perf.enableFocusBounce) 1.04f else 1f
                scaleX = s
                scaleY = s
            }
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF1A1A20))
            .then(
                if (focused) Modifier.border(2.5.dp, Color.White, RoundedCornerShape(14.dp))
                else Modifier,
            )
            .tvInteractive(interaction, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(9f / 16f),
        ) {
            BiliAsyncImage(
                url = item.cover,
                resizeSuffix = null,
                maxDecodePx = perf.coverMaxDecodePx,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            1f to Color(0xDD000000),
                        ),
                    )
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    BasicText(
                        text = item.title,
                        style = GlassType.Caption.copy(color = Color.White, fontWeight = FontWeight.W600),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val meta = item.subtitle.ifBlank { item.author }
                    if (meta.isNotBlank()) {
                        BasicText(
                            text = meta,
                            style = GlassType.Badge.copy(color = Color.White.copy(alpha = 0.72f)),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
