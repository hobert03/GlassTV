package blbl.cat3399.omni

import android.net.Uri
import android.os.SystemClock
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import blbl.cat3399.aerial.glass.GlassIcon
import blbl.cat3399.aerial.glass.GlassPalette
import blbl.cat3399.aerial.glass.GlassPillButton
import blbl.cat3399.aerial.glass.GlassType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * myDV-style immersive 9:16 vertical feed player for Douyin Home tab.
 *
 * Strictly enforces:
 * - Single ExoPlayer instance reused across all feed switches (short-video LoadControl 6s/14s/400ms/1000ms low-power, 8s/20s/400ms/1200ms default)
 * - `closePlay(oldSessionId)` + monotonic `switchToken` before every switch
 * - Metadata-only prefetch when <= 3 items remain in queue
 * - Zero GPU realtime blur (tiny static cover ambient backdrop)
 * - D-Pad anti-misclick 4 principles (350ms switch cooldown, ignore repeatCount > 0,
 *   drawer openedAtMs guard, short/long OK separation, focus restore before hide)
 * - DPAD_LEFT / BACK (when no drawer/capsule is open) smoothly returns focus to left nav rail
 */
@OptIn(UnstableApi::class)
@Composable
fun OmniDouyinFeedPlayer(
    omniReady: Boolean,
    omniStarting: Boolean,
    omniError: String?,
    onRetryOmni: () -> Unit,
    onExitToNavRail: () -> Unit,
    onOpenChannel: (authorId: String, authorName: String) -> Unit,
    modifier: Modifier = Modifier,
    mode: String = "douyin",
    feedLabel: String = if (mode == "youtube") "YouTube Shorts" else "抖音推薦流",
    customFeedLoader: (suspend (cursor: String) -> Pair<List<OmniMediaItem>, String>)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val client = remember(context) { OmniCoreClient(context) }

    val stageFocus = remember { FocusRequester() }
    val capsuleFirstFocus = remember { FocusRequester() }
    val drawerFocus = remember { FocusRequester() }

    var queue by remember { mutableStateOf<List<OmniMediaItem>>(emptyList()) }
    var nextCursor by remember { mutableStateOf("") }
    var feedLoading by remember { mutableStateOf(false) }
    var feedLoadingMore by remember { mutableStateOf(false) }
    var feedError by remember { mutableStateOf<String?>(null) }

    var currentIndex by remember { mutableIntStateOf(0) }
    var activeSessionId by remember { mutableStateOf<String?>(null) }
    var switchToken by remember { mutableLongStateOf(0L) }
    var activeAuthorId by remember { mutableStateOf("") }

    var firstFrameRendered by remember { mutableStateOf(false) }
    var showDelayedSpinner by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var streamError by remember { mutableStateOf<String?>(null) }
    var toastMsg by remember { mutableStateOf<String?>(null) }

    var omniAmbient by remember { mutableStateOf(OmniAmbientIntensity.OFF) }
    var autoNext by remember { mutableStateOf(true) }
    var previewVisible by remember { mutableStateOf(true) }
    var previewTick by remember { mutableLongStateOf(0L) }
    var capsuleVisible by remember { mutableStateOf(false) }
    var capsuleFocused by remember { mutableStateOf(false) }
    var capsuleTick by remember { mutableLongStateOf(0L) }
    var drawer by remember { mutableStateOf(OmniDrawerKind.None) }
    var drawerOpenedAtMs by remember { mutableLongStateOf(0L) }
    var lastSwitchAtMs by remember { mutableLongStateOf(0L) }
    var okLongFired by remember { mutableStateOf(false) }
    var playJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var preResolveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var retriedExpiredToken by remember { mutableLongStateOf(-1L) }

    var comments by remember { mutableStateOf<List<OmniComment>>(emptyList()) }
    var commentsCursor by remember { mutableStateOf("") }
    var commentsLoading by remember { mutableStateOf(false) }
    var commentsError by remember { mutableStateOf<String?>(null) }

    val currentItem = queue.getOrNull(currentIndex)

    fun showToast(msg: String) {
        toastMsg = msg
    }

    val perfProfile = rememberOmniPerformanceProfile()
    val exoPlayer = remember(context, perfProfile.isLowPowerTier) {
        val loadControl = if (perfProfile.isLowPowerTier) {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(4_000, 12_000, 250, 800)
                .setBackBuffer(2_000, false)
                .build()
        } else {
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(6_000, 16_000, 300, 1_000)
                .setBackBuffer(4_000, false)
                .build()
        }
        ExoPlayer.Builder(context.applicationContext)
            .setLoadControl(loadControl)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true,
            )
            .build()
    }

    fun flushYouTubeShortWatchtime(item: OmniMediaItem?, playing: Boolean, finished: Boolean = false) {
        if (mode != "youtube" || item == null || item.id.isBlank()) return
        val posSec = (exoPlayer.currentPosition / 1000.0).coerceAtLeast(0.0)
        val durSec = (exoPlayer.duration / 1000.0).coerceAtLeast(0.0)
        if (posSec <= 0.5 && !finished) return
        val vid = item.id
        blbl.cat3399.BlblApp.launchIo {
            runCatching {
                client.reportYouTubeWatchtime(
                    videoId = vid,
                    positionSec = posSec,
                    durationSec = durSec,
                    playing = playing,
                    finished = finished,
                )
            }
        }
    }

    fun closeCurrentSession(itemSnapshot: OmniMediaItem? = currentItem, finished: Boolean = false) {
        val prev = activeSessionId
        val item = itemSnapshot
        val posSec = (exoPlayer.currentPosition / 1000L).toInt().coerceAtLeast(0)
        val durSec = (exoPlayer.duration / 1000L).toInt().coerceAtLeast(0)
        activeSessionId = null
        if (mode == "youtube") {
            flushYouTubeShortWatchtime(item = item, playing = false, finished = finished)
        }
        if (!prev.isNullOrBlank()) {
            blbl.cat3399.BlblApp.launchIo {
                if (item != null && posSec > 0) {
                    runCatching {
                        client.reportPlayProgress(prev, item, posSec, durSec, finished = finished, flush = true)
                    }
                }
                runCatching { client.closePlay(prev) }
            }
        }
    }

    fun loadMoreMetadataIfNeeded() {
        if (feedLoadingMore || feedLoading || nextCursor.isBlank()) return
        feedLoadingMore = true
        val cursorSnap = nextCursor
        scope.launch {
            runCatching {
                customFeedLoader?.invoke(cursorSnap)
                    ?: client.getFeed(mode = mode, channelId = "recommend", cursor = cursorSnap)
            }
                .onSuccess { (fetched, next) ->
                    queue = (queue + fetched).distinctBy { it.stableKey() }
                    nextCursor = next
                }
            feedLoadingMore = false
        }
    }

    fun playItemAt(index: Int, bypassCache: Boolean = false) {
        val target = queue.getOrNull(index) ?: return
        val prevItem = currentItem
        val myToken = switchToken + 1L
        switchToken = myToken
        playJob?.cancel()
        preResolveJob?.cancel()
        closeCurrentSession(itemSnapshot = prevItem, finished = false)
        // Stop old playback immediately to eliminate residual audio while resolving next item.
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        currentIndex = index
        activeAuthorId = target.authorId
        firstFrameRendered = false
        showDelayedSpinner = false
        streamError = null
        drawer = OmniDrawerKind.None
        comments = emptyList()
        commentsCursor = ""
        commentsError = null
        previewVisible = true
        previewTick = SystemClock.uptimeMillis()
        capsuleFocused = false

        runCatching { OmniHistoryStore.recordWatch(context, target) }

        if (queue.size - 1 - index <= 3) {
            loadMoreMetadataIfNeeded()
        }

        // Pre-resolve N+1 and N+2 stream URLs in background (strictly single ExoPlayer instance).
        if (mode == "douyin" || mode == "hongguo") {
            val nextTargets = listOfNotNull(queue.getOrNull(index + 1), queue.getOrNull(index + 2))
                .filter { it.id.isNotBlank() && it.id != target.id }
            if (nextTargets.isNotEmpty()) {
                preResolveJob = scope.launch {
                    for (nextItem in nextTargets) {
                        if (!OmniFastSwitchGuard.isTokenCurrent(myToken, switchToken)) break
                        runCatching { client.preResolve(source = mode, id = nextItem.id) }
                    }
                }
            }
        }

        playJob = scope.launch {
            if (bypassCache) {
                client.invalidatePlayCache(mode, target.id)
            }
            runCatching { client.play(mode, target.id) }
                .onSuccess { session ->
                    if (!OmniFastSwitchGuard.isTokenCurrent(myToken, switchToken)) {
                        if (session.sessionId.isNotBlank()) {
                            runCatching { client.closePlay(session.sessionId) }
                        }
                        return@onSuccess
                    }
                    activeSessionId = session.sessionId
                    if (session.authorId.isNotBlank()) {
                        activeAuthorId = session.authorId
                    }
                    if (session.streamUrl.isBlank()) {
                        streamError = "未取得可播放串流位址"
                        return@onSuccess
                    }
                    val mediaSource = OmniMediaSourceFactory.create(session)
                    exoPlayer.setMediaSource(mediaSource)
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                }
                .onFailure { err ->
                    if (!OmniFastSwitchGuard.isTokenCurrent(myToken, switchToken)) return@onFailure
                    streamError = "載入失敗：${err.message}"
                }
        }
    }

    fun switchBy(delta: Int) {
        if (queue.isEmpty()) return
        val nextIdx = (currentIndex + delta).coerceIn(0, queue.lastIndex)
        if (nextIdx == currentIndex) {
            showToast(if (delta > 0) "已滑至目前佇列尾端，正在載入更多..." else "已經是第一條影片")
            if (delta > 0) loadMoreMetadataIfNeeded()
            return
        }
        playItemAt(nextIdx)
    }

    fun loadInitialFeed() {
        if (!omniReady || feedLoading) return
        feedLoading = true
        feedError = null
        scope.launch {
            runCatching {
                customFeedLoader?.invoke("")
                    ?: client.getFeed(mode = mode, channelId = "recommend", cursor = "")
            }
                .onSuccess { (fetched, next) ->
                    queue = fetched.distinctBy { it.stableKey() }
                    nextCursor = next
                    if (fetched.isEmpty()) {
                        feedError = "暫無$feedLabel 內容"
                    } else {
                        playItemAt(0)
                    }
                }
                .onFailure { err ->
                    feedError = err.message ?: "載入$feedLabel 失敗"
                }
            feedLoading = false
        }
    }

    fun loadComments(reset: Boolean) {
        val item = currentItem ?: return
        if (commentsLoading) return
        if (!reset && commentsCursor.isBlank()) return
        val myToken = switchToken
        val mediaSnap = item.id
        val cursor = if (reset) "" else commentsCursor
        commentsLoading = true
        if (reset) {
            comments = emptyList()
            commentsError = null
        }
        scope.launch {
            runCatching { client.getComments(mode, mediaSnap, cursor) }
                .onSuccess { (list, next) ->
                    if (myToken != switchToken || mediaSnap != currentItem?.id) return@onSuccess
                    comments = if (reset) list else (comments + list).distinctBy { it.id }
                    commentsCursor = next
                    commentsError = null
                }
                .onFailure { err ->
                    if (myToken != switchToken || mediaSnap != currentItem?.id) return@onFailure
                    if (reset) commentsError = err.message ?: "評論載入失敗"
                }
            if (myToken == switchToken) {
                commentsLoading = false
            }
        }
    }

    fun openDrawer(kind: OmniDrawerKind) {
        drawerOpenedAtMs = SystemClock.uptimeMillis()
        drawer = kind
        capsuleFocused = false
        if (kind == OmniDrawerKind.Comments && comments.isEmpty()) {
            loadComments(reset = true)
        }
    }

    fun closeDrawer() {
        if (capsuleVisible || !isPlaying) {
            runCatching { capsuleFirstFocus.requestFocus() }
        } else {
            runCatching { stageFocus.requestFocus() }
        }
        drawer = OmniDrawerKind.None
    }

    // Load recommend feed immediately once Omni core is ready
    LaunchedEffect(omniReady) {
        if (omniReady && queue.isEmpty()) {
            loadInitialFeed()
        }
    }

    // Grab focus on stage once mounted
    LaunchedEffect(queue.isNotEmpty()) {
        if (queue.isNotEmpty()) {
            delay(80L)
            runCatching { stageFocus.requestFocus() }
        }
    }

    // Pause player when activity stops/pauses, clean up on dispose
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing && mode == "youtube") {
                    flushYouTubeShortWatchtime(item = currentItem, playing = false, finished = false)
                }
            }

            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
                showDelayedSpinner = false
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                } else if (state == Player.STATE_ENDED) {
                    if (mode == "youtube") {
                        flushYouTubeShortWatchtime(item = currentItem, playing = false, finished = true)
                    }
                    if (autoNext) {
                        switchBy(+1)
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val item = currentItem
                if (item != null &&
                    OmniPlaybackErrorPolicy.isRetryable(error) &&
                    retriedExpiredToken != switchToken
                ) {
                    retriedExpiredToken = switchToken
                    showToast("連結已過期，正在重新解析...")
                    playItemAt(currentIndex, bypassCache = true)
                    return
                }
                streamError = "播放失敗：${error.errorCodeName}"
                showDelayedSpinner = false
            }
        }
        exoPlayer.addListener(listener)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeListener(listener)
            closeCurrentSession()
            exoPlayer.release()
        }
    }

    // Position ticker
    LaunchedEffect(exoPlayer) {
        while (true) {
            positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            durationMs = exoPlayer.duration.coerceAtLeast(0L)
            delay(400L)
        }
    }

    // Delayed loading indicator (1000ms)
    LaunchedEffect(firstFrameRendered, switchToken) {
        if (firstFrameRendered) {
            showDelayedSpinner = false
            return@LaunchedEffect
        }
        delay(1000L)
        if (!firstFrameRendered) showDelayedSpinner = true
    }

    // Auto-hide preview HUD after 4.5s
    LaunchedEffect(previewTick, isPlaying) {
        if (previewVisible && isPlaying) {
            delay(4500L)
            previewVisible = false
        }
    }

    // Auto-hide right capsule after 5s
    LaunchedEffect(capsuleVisible, capsuleFocused, capsuleTick, drawer, isPlaying) {
        if (capsuleVisible && drawer == OmniDrawerKind.None && isPlaying) {
            delay(5000L)
            capsuleVisible = false
            capsuleFocused = false
        }
    }

    LaunchedEffect(drawer) {
        if (drawer != OmniDrawerKind.None) {
            delay(100L)
            runCatching { drawerFocus.requestFocus() }
        }
    }

    LaunchedEffect(capsuleFocused) {
        if (capsuleFocused && drawer == OmniDrawerKind.None) {
            delay(80L)
            runCatching { capsuleFirstFocus.requestFocus() }
        }
    }

    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(2200L)
            toastMsg = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(stageFocus)
            .focusable()
            .onPreviewKeyEvent { keyEv ->
                val event = keyEv.nativeKeyEvent
                val now = SystemClock.uptimeMillis()

                // BACK / ESCAPE / BUTTON_B handling with anti-passthrough
                if (event.keyCode == KeyEvent.KEYCODE_BACK ||
                    event.keyCode == KeyEvent.KEYCODE_ESCAPE ||
                    event.keyCode == KeyEvent.KEYCODE_BUTTON_B
                ) {
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        if (drawer != OmniDrawerKind.None) {
                            if (event.downTime >= drawerOpenedAtMs && event.repeatCount == 0) {
                                closeDrawer()
                            }
                            return@onPreviewKeyEvent true
                        }
                        if (capsuleVisible || capsuleFocused) {
                            capsuleVisible = false
                            capsuleFocused = false
                            runCatching { stageFocus.requestFocus() }
                            return@onPreviewKeyEvent true
                        }
                        if (event.repeatCount == 0) {
                            onExitToNavRail()
                        }
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                // OK short vs long press separation (short fires strictly on ACTION_UP)
                if (event.keyCode == KeyEvent.KEYCODE_DPAD_CENTER || event.keyCode == KeyEvent.KEYCODE_ENTER) {
                    if (drawer == OmniDrawerKind.None && !capsuleFocused && queue.isNotEmpty()) {
                        if (event.action == KeyEvent.ACTION_DOWN) {
                            if (event.repeatCount == 0) {
                                okLongFired = false
                            } else if (!okLongFired) {
                                okLongFired = true
                                capsuleVisible = true
                                capsuleFocused = true
                                capsuleTick = now
                            }
                            return@onPreviewKeyEvent true
                        } else if (event.action == KeyEvent.ACTION_UP) {
                            if (!okLongFired && !event.isCanceled) {
                                if (exoPlayer.isPlaying) {
                                    exoPlayer.pause()
                                } else {
                                    exoPlayer.play()
                                }
                                previewVisible = true
                                previewTick = now
                            }
                            return@onPreviewKeyEvent true
                        }
                    }
                    return@onPreviewKeyEvent false
                }

                if (event.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false

                // Drawer owns focus
                if (drawer != OmniDrawerKind.None) {
                    if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT && drawer == OmniDrawerKind.Comments) {
                        closeDrawer()
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                // MENU opens & focuses right capsule
                if (event.keyCode == KeyEvent.KEYCODE_MENU) {
                    capsuleVisible = true
                    capsuleFocused = true
                    capsuleTick = now
                    return@onPreviewKeyEvent true
                }

                // Right capsule owns focus
                if (capsuleFocused) {
                    capsuleTick = now
                    if (event.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                        capsuleFocused = false
                        runCatching { stageFocus.requestFocus() }
                        return@onPreviewKeyEvent true
                    }
                    return@onPreviewKeyEvent false
                }

                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (event.repeatCount > 0 || !OmniFastSwitchGuard.canSwitch(lastSwitchAtMs, now)) {
                            return@onPreviewKeyEvent true
                        }
                        lastSwitchAtMs = now
                        val delta = if (event.keyCode == KeyEvent.KEYCODE_DPAD_DOWN) +1 else -1
                        switchBy(delta)
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        capsuleVisible = true
                        capsuleFocused = true
                        capsuleTick = now
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        onExitToNavRail()
                        true
                    }
                    else -> false
                }
            },
    ) {
        when {
            omniStarting -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BasicText("正在啟動聚合核心...", style = GlassType.Body.copy(color = Color.White))
                }
            }
            omniError != null -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        BasicText(omniError, style = GlassType.Headline.copy(color = Color.White))
                        GlassPillButton(text = "重試", selected = true, accentColor = GlassPalette.Accent, onClick = onRetryOmni)
                    }
                }
            }
            feedLoading && queue.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    BasicText("正在載入$feedLabel...", style = GlassType.Body.copy(color = Color.White))
                }
            }
            feedError != null && queue.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        BasicText(feedError.orEmpty(), style = GlassType.Headline.copy(color = Color.White))
                        GlassPillButton(text = "重試", selected = true, accentColor = GlassPalette.Accent, onClick = { loadInitialFeed() })
                    }
                }
            }
            else -> {
                // Zero-GPU-blur static ambient glow backdrop
                if (omniAmbient.alpha > 0f && !currentItem?.cover.isNullOrBlank()) {
                    OmniStaticAmbientBackdrop(
                        coverUrl = currentItem?.cover,
                        intensity = omniAmbient.alpha,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                // Single ExoPlayer hardware surface
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            player = exoPlayer
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) view.player = exoPlayer
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Cover mask until first frame renders
                OmniVerticalCoverOverlay(
                    coverUrl = currentItem?.cover,
                    isHongguo = false,
                    episodeLabel = null,
                    showCover = !firstFrameRendered && streamError == null,
                    showDelayedSpinner = showDelayedSpinner,
                )

                // Right-side capsule actions
                val actions = buildList {
                    if (activeAuthorId.isNotBlank() || !currentItem?.author.isNullOrBlank()) {
                        add(
                            OmniCapsuleAction("author", GlassIcon.Person, "作者") {
                                val aId = activeAuthorId.ifBlank { currentItem?.authorId.orEmpty() }
                                val aName = currentItem?.author.orEmpty()
                                closeCurrentSession()
                                exoPlayer.pause()
                                onOpenChannel(aId, aName)
                            },
                        )
                    }
                    add(
                        OmniCapsuleAction("comments", GlassIcon.Subtitle, "評論") {
                            openDrawer(OmniDrawerKind.Comments)
                        },
                    )
                    if (queue.size > 1) {
                        add(
                            OmniCapsuleAction("queue", GlassIcon.List, "佇列") {
                                openDrawer(OmniDrawerKind.Queue)
                            },
                        )
                    }
                    add(
                        OmniCapsuleAction(
                            id = "ambient",
                            icon = GlassIcon.Quality,
                            label = "氛圍${omniAmbient.label}",
                            active = omniAmbient != OmniAmbientIntensity.OFF,
                        ) {
                            omniAmbient = omniAmbient.next()
                            showToast("氛圍光：${omniAmbient.label}")
                        },
                    )
                    add(
                        OmniCapsuleAction(
                            id = "autonext",
                            icon = GlassIcon.SkipNext,
                            label = if (autoNext) "連播開" else "連播關",
                            active = autoNext,
                        ) {
                            autoNext = !autoNext
                            showToast(if (autoNext) "已開啟自動連播" else "已關閉自動連播")
                        },
                    )
                }

                // 3-state HUD (112.dp symmetric horizontal clearance: 10.dp edge + 80.dp capsule + 22.dp safe gap)
                OmniThreeStateHud(
                    isHongguo = false,
                    title = currentItem?.title.orEmpty(),
                    author = currentItem?.author.orEmpty(),
                    episodeBadge = null,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    previewVisible = previewVisible && drawer == OmniDrawerKind.None,
                    capsuleVisible = capsuleVisible && drawer == OmniDrawerKind.None,
                    capsuleFocused = capsuleFocused,
                    actions = actions,
                    capsuleFirstFocus = capsuleFirstFocus,
                    contentPaddingStart = 112.dp,
                    contentPaddingEnd = 112.dp,
                    capsuleEndPadding = 10.dp,
                )

                // Comments drawer
                OmniCommentsDrawer(
                    visible = drawer == OmniDrawerKind.Comments,
                    comments = comments,
                    loading = commentsLoading,
                    errorMsg = commentsError,
                    onLoadMore = { loadComments(reset = false) },
                    onClose = { closeDrawer() },
                    initialFocus = drawerFocus,
                    onRetry = { loadComments(reset = true) },
                )

                // Queue drawer
                DouyinQueueDrawer(
                    visible = drawer == OmniDrawerKind.Queue,
                    queue = queue,
                    currentIndex = currentIndex,
                    onSelectIndex = { idx ->
                        closeDrawer()
                        playItemAt(idx)
                    },
                    onClose = { closeDrawer() },
                    initialFocus = drawerFocus,
                )

                // Stream error prompt
                if (streamError != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xDD18181D))
                            .padding(horizontal = 24.dp, vertical = 18.dp),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            BasicText(streamError.orEmpty(), style = GlassType.Body.copy(color = GlassPalette.Red))
                            GlassPillButton(text = "重試", selected = true, onClick = { playItemAt(currentIndex) })
                        }
                    }
                }

                // Subtle toast
                if (!toastMsg.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 28.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(Color(0xCC16161A))
                            .padding(horizontal = 18.dp, vertical = 8.dp),
                    ) {
                        BasicText(toastMsg.orEmpty(), style = GlassType.Caption.copy(color = Color.White))
                    }
                }
            }
        }
    }
}
