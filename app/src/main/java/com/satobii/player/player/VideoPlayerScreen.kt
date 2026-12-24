package com.satobii.player.player

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.TextureView
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.satobii.player.data.PreferencesRepository
import com.satobii.player.data.formatDuration
import com.satobii.player.model.PerformanceMode
import com.satobii.player.model.PlaybackMode
import com.satobii.player.model.SlideMode
import com.satobii.player.model.VideoEntry
import com.satobii.player.theme.DangerRed
import com.satobii.player.theme.FavoritePink
import com.satobii.player.theme.OverlayDark
import com.satobii.player.theme.SurfaceDark
import com.satobii.player.theme.TextMain
import com.satobii.player.theme.TextMuted
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun MiniPlayerOverlay(
    player: ExoPlayer,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(168.dp)
            .height(98.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Black)
            .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(12.dp))
            .clickable { onExpand() }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                }
            },
            update = { it.player = player }
        )

        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(5.dp)
                .size(24.dp)
                .clip(CircleShape)
                .background(Color(0xAA000000))
                .clickable { onClose() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Close mini player",
                tint = TextMain,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

fun launchFloatingWindow(context: Context, videos: List<VideoEntry>, index: Int, positionMs: Long = 0L) {
    if (!Settings.canDrawOverlays(context)) {
        Toast.makeText(context, "Allow display over other apps, then tap Float again.", Toast.LENGTH_LONG).show()
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
        }
        return
    }
    val intent = Intent(context, FloatingPlayerService::class.java).apply {
        action = FloatingPlayerService.ACTION_START
        putStringArrayListExtra(
            FloatingPlayerService.EXTRA_URIS,
            ArrayList(videos.map { it.uri.toString() })
        )
        putExtra(FloatingPlayerService.EXTRA_INDEX, index)
        putExtra(FloatingPlayerService.EXTRA_POSITION, positionMs)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
    else context.startService(intent)
}

@Composable
fun VideoPlayerScreen(
    videos: List<VideoEntry>,
    initialIndex: Int,
    player: ExoPlayer,
    playbackMode: PlaybackMode,
    perfMode: PerformanceMode,
    playbackSpeed: Float,
    favorites: Set<String>,
    onToggleFavorite: (VideoEntry) -> Unit,
    onShowInfo: (VideoEntry) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onModeChange: () -> Unit,
    slideMode: SlideMode,
    onSlideModeChange: (SlideMode) -> Unit,
    onMoveVideo: (VideoEntry) -> Unit,
    onDeleteVideo: (VideoEntry) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val vertical = slideMode == SlideMode.VERTICAL
    val safeInitial = initialIndex.coerceIn(0, (videos.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitial) { videos.size }
    val coroutineScope = rememberCoroutineScope()
    val activeVideo = videos.getOrNull(pagerState.currentPage)

    val latestVideos by rememberUpdatedState(videos)
    val latestPlaybackMode by rememberUpdatedState(playbackMode)
    val latestActiveVideo by rememberUpdatedState(activeVideo)

    var controlsVisible by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var currentPos by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(activeVideo?.duration?.coerceAtLeast(0L) ?: 0L) }
    var touchTick by remember { mutableIntStateOf(0) }
    val rotations = remember { mutableStateMapOf<Uri, Float>() }
    val activeRotation = activeVideo?.let { rotations[it.uri] ?: 0f } ?: 0f
    var videoSize by remember { mutableStateOf(player.videoSize) }
    var readyIndex by remember { mutableIntStateOf(-1) }
    var currentTracks by remember { mutableStateOf(player.currentTracks) }

    // Error handling with bounded retries (prevents infinite retry loops).
    val retryCounts = remember { mutableStateMapOf<Uri, Int>() }
    var playbackError by remember { mutableStateOf<PlaybackErrorInfo?>(null) }

    // HUD for volume / brightness gestures (active in horizontal mode so vertical swipe never conflicts).
    var hudLabel by remember { mutableStateOf<String?>(null) }
    var hudIsBrightness by remember { mutableStateOf(true) }
    var hudTick by remember { mutableIntStateOf(0) }

    val audioManager = remember {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    val saveCurrentPosition: () -> Unit = {
        val v = latestActiveVideo
        if (v != null) {
            val pos = player.currentPosition.coerceAtLeast(0L)
            val dur = resolveDurationMs(player, v.duration)
            PreferencesRepository.savePlaybackPosition(context, v.uri.toString(), pos, dur)
        }
    }

    // Load saved queue once per videos list change.
    LaunchedEffect(videos) {
        if (videos.isEmpty()) return@LaunchedEffect
        val alreadyLoadedSameQueue = player.mediaItemCount == videos.size &&
            videos.indices.all { idx ->
                player.getMediaItemAt(idx).localConfiguration?.uri == videos[idx].uri
            }
        if (!alreadyLoadedSameQueue) {
            val targetVideo = videos.getOrNull(safeInitial)
            val savedPositions = PreferencesRepository.loadPlaybackPositions(context)
            val resumePos = targetVideo?.let { savedPositions[it.uri.toString()] ?: 0L } ?: 0L
            player.setMediaItems(videos.map { MediaItem.fromUri(it.uri) }, safeInitial, resumePos)
            player.setPlaybackSpeed(playbackSpeed)
            player.prepare()
            playbackError = null
        } else if (player.currentMediaItemIndex == safeInitial && player.playbackState == Player.STATE_READY) {
            readyIndex = safeInitial
        }
        player.playWhenReady = true
        player.play()
    }

    LaunchedEffect(playbackMode) {
        player.repeatMode =
            if (playbackMode == PlaybackMode.REPEAT) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
    }

    LaunchedEffect(playbackSpeed) {
        player.setPlaybackSpeed(playbackSpeed)
    }

    // Pause cleanly when app moves to background and persist playback position.
    DisposableEffect(lifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                saveCurrentPosition()
                player.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            saveCurrentPosition()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Single Player.Listener attached once per player instance.
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                videoSize = size
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
            }

            override fun onRenderedFirstFrame() {
                readyIndex = player.currentMediaItemIndex
                playbackError = null
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentPos = player.currentPosition.coerceAtLeast(0L)
                playbackError = null
                val vids = latestVideos
                val fallback = vids.getOrNull(player.currentMediaItemIndex)?.duration
                    ?: latestActiveVideo?.duration ?: 0L
                duration = resolveDurationMs(player, fallback)
                if (latestPlaybackMode == PlaybackMode.AUTO_NEXT &&
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                ) {
                    val next = player.currentMediaItemIndex
                    if (next in vids.indices && next != pagerState.currentPage) {
                        coroutineScope.launch { pagerState.animateScrollToPage(next) }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val vids = latestVideos
                val fallback = vids.getOrNull(player.currentMediaItemIndex)?.duration
                    ?: latestActiveVideo?.duration ?: 0L
                duration = resolveDurationMs(player, fallback)
                isPlaying = player.isPlaying
                if (playbackState == Player.STATE_READY) {
                    playbackError = null
                    val currentUri = vids.getOrNull(player.currentMediaItemIndex)?.uri
                    if (currentUri != null) retryCounts.remove(currentUri)
                }
                if (playbackState == Player.STATE_ENDED &&
                    latestPlaybackMode == PlaybackMode.AUTO_NEXT
                ) {
                    val nextIndex = (pagerState.currentPage + 1).takeIf { it < vids.size }
                    if (nextIndex != null) {
                        coroutineScope.launch { pagerState.animateScrollToPage(nextIndex) }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val vids = latestVideos
                val page = pagerState.currentPage
                val failedVideo = vids.getOrNull(page)
                val info = classifyPlaybackError(error)
                if (failedVideo == null) {
                    playbackError = info
                    return
                }
                val attempts = retryCounts[failedVideo.uri] ?: 0
                if (shouldRetryPlayback(info, attempts)) {
                    retryCounts[failedVideo.uri] = attempts + 1
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    coroutineScope.launch {
                        delay(500L)
                        if (pagerState.currentPage == page && latestVideos.getOrNull(page)?.uri == failedVideo.uri) {
                            player.seekTo(page, pos)
                            player.prepare()
                            player.playWhenReady = true
                            player.play()
                        }
                    }
                } else {
                    player.playWhenReady = false
                    playbackError = info
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(pagerState.currentPage) {
        controlsVisible = false
        settingsOpen = false
        playbackError = null
    }

    val settledPage = pagerState.settledPage
    LaunchedEffect(settledPage, videos) {
        val targetVideo = videos.getOrNull(settledPage)
        playbackError = null
        if (targetVideo != null && player.mediaItemCount == videos.size) {
            if (player.currentMediaItemIndex != settledPage) {
                // Save previous video position before switching.
                val prevIndex = player.currentMediaItemIndex
                val prevVideo = videos.getOrNull(prevIndex)
                if (prevVideo != null) {
                    val prevPos = player.currentPosition.coerceAtLeast(0L)
                    val prevDur = resolveDurationMs(player, prevVideo.duration)
                    PreferencesRepository.savePlaybackPosition(context, prevVideo.uri.toString(), prevPos, prevDur)
                }
                val savedPositions = PreferencesRepository.loadPlaybackPositions(context)
                val resumePos = savedPositions[targetVideo.uri.toString()] ?: 0L
                currentPos = resumePos
                duration = targetVideo.duration.coerceAtLeast(0L)
                player.seekTo(settledPage, resumePos)
            }
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.playWhenReady = true
            player.play()
        }
    }

    LaunchedEffect(settledPage) {
        delay(1200)
        if (readyIndex != settledPage &&
            player.currentMediaItemIndex == settledPage &&
            player.playbackState == Player.STATE_READY
        ) {
            readyIndex = settledPage
        }
    }

    LaunchedEffect(controlsVisible, settingsOpen, touchTick) {
        if (controlsVisible && !settingsOpen) {
            delay(3500)
            controlsVisible = false
        }
    }

    LaunchedEffect(hudTick) {
        if (hudLabel != null) {
            delay(1000)
            hudLabel = null
        }
    }

    LaunchedEffect(player, controlsVisible, activeVideo?.duration) {
        while (controlsVisible) {
            currentPos = player.currentPosition.coerceAtLeast(0L)
            duration = resolveDurationMs(player, activeVideo?.duration ?: 0L)
            isPlaying = player.isPlaying
            delay(250)
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = {
                        controlsVisible = !controlsVisible
                        if (controlsVisible) touchTick++
                        else settingsOpen = false
                    }
                )
            }
    ) {
        // Real video layer below the pager (tracks pager scroll so transitions stay smooth).
        val liveVideo = videos.getOrNull(settledPage)
        if (liveVideo != null) {
            BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                val liveRotation = rotations[liveVideo.uri] ?: 0f
                val rotDeg = ((liveRotation.toInt() % 360) + 360) % 360
                val vsRotated = videoSize.unappliedRotationDegrees % 180 != 0
                val vw = (if (vsRotated) videoSize.height else videoSize.width).toFloat()
                val vh = (if (vsRotated) videoSize.width else videoSize.height).toFloat()
                val aspect = if (vw > 0f && vh > 0f) (vw * videoSize.pixelWidthHeightRatio) / vh else 0f
                val (boxW, boxH) = fitSize(maxWidth, maxHeight, aspect, rotDeg == 90 || rotDeg == 270)
                val pagePx = with(LocalDensity.current) { (if (vertical) maxHeight else maxWidth).toPx() }

                AndroidView(
                    modifier = Modifier
                        .requiredSize(boxW, boxH)
                        .graphicsLayer {
                            rotationZ = liveRotation
                            val shift = -((pagerState.currentPage - pagerState.settledPage) +
                                pagerState.currentPageOffsetFraction) * pagePx
                            if (vertical) translationY = shift else translationX = shift
                            alpha = if (readyIndex == pagerState.settledPage && playbackError == null) 1f else 0f
                        },
                    factory = { ctx ->
                        TextureView(ctx).also { tv -> player.setVideoTextureView(tv) }
                    },
                    onRelease = { tv -> player.clearVideoTextureView(tv) }
                )
            }
        }

        SlidePager(
            state = pagerState,
            vertical = vertical,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pageVideo = videos.getOrNull(page)
            val liveHere = page == pagerState.settledPage && readyIndex == page && playbackError == null
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .then(if (liveHere) Modifier else Modifier.background(Color.Black)),
                contentAlignment = Alignment.Center
            ) {
                if (pageVideo != null && !liveHere) {
                    PagePreview(
                        uri = pageVideo.uri,
                        isVideo = true,
                        rotation = rotations[pageVideo.uri] ?: 0f,
                        maxW = maxWidth,
                        maxH = maxHeight
                    )
                }
            }
        }

        // Brightness (left) & Volume (right) vertical drag gestures when in horizontal slide mode.
        if (!vertical && playbackError == null) {
            Row(Modifier.fillMaxSize()) {
                var brightnessAccum by remember { mutableFloatStateOf(0f) }
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    val win = activity?.window
                                    val cur = win?.attributes?.screenBrightness ?: -1f
                                    brightnessAccum = if (cur in 0f..1f) cur else 0.5f
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    val win = activity?.window ?: return@detectVerticalDragGestures
                                    val delta = -dragAmount / size.height.coerceAtLeast(1)
                                    brightnessAccum = (brightnessAccum + delta * 1.4f).coerceIn(0.05f, 1f)
                                    val lp = win.attributes
                                    lp.screenBrightness = brightnessAccum
                                    win.attributes = lp
                                    hudIsBrightness = true
                                    hudLabel = "${(brightnessAccum * 100).toInt()}%"
                                    hudTick++
                                }
                            )
                        }
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onVerticalDrag = { _, dragAmount ->
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    val step = if (dragAmount < -18f) 1 else if (dragAmount > 18f) -1 else 0
                                    if (step != 0) {
                                        val nextVol = (curVol + step).coerceIn(0, maxVol)
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                        hudIsBrightness = false
                                        hudLabel = "${(nextVol * 100 / maxVol)}%"
                                        hudTick++
                                    }
                                }
                            )
                        }
                )
            }
        }

        // Centered gesture HUD pill
        val currentHud = hudLabel
        if (currentHud != null) {
            Row(
                Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(50))
                    .background(OverlayDark)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (hudIsBrightness) Icons.Default.Brightness6 else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = null,
                    tint = TextMain,
                    modifier = Modifier.size(20.dp)
                )
                Text(currentHud, color = TextMain, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Error overlay with explicit Retry and Skip controls (no infinite loops).
        val err = playbackError
        if (err != null && activeVideo != null) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark.copy(alpha = 0.94f))
                    .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp))
                    .padding(22.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = DangerRed,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = activeVideo.name,
                        color = TextMain,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = err.userMessage,
                        color = TextMuted,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = {
                            retryCounts.remove(activeVideo.uri)
                            playbackError = null
                            player.seekTo(pagerState.currentPage, 0L)
                            player.prepare()
                            player.playWhenReady = true
                            player.play()
                        }) {
                            Text("Retry", color = TextMain)
                        }
                        if (pagerState.currentPage + 1 < videos.size) {
                            Button(
                                onClick = {
                                    playbackError = null
                                    coroutineScope.launch {
                                        pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TextMain, contentColor = Color.Black)
                            ) {
                                Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Skip")
                            }
                        }
                    }
                }
            }
        }

        // Top overlay bar (clean overlay: hidden until screen is tapped).
        val showTopBar = controlsVisible && activeVideo != null
        val topBarContent: @Composable () -> Unit = {
            if (activeVideo != null) {
                val isFav = activeVideo.uri.toString() in favorites
                val audioOptions = remember(currentTracks) {
                    extractTrackOptions(currentTracks, C.TRACK_TYPE_AUDIO)
                }
                val textOptions = remember(currentTracks) {
                    extractTrackOptions(currentTracks, C.TRACK_TYPE_TEXT)
                }
                val textDisabled = player.trackSelectionParameters.disabledTrackTypes.contains(C.TRACK_TYPE_TEXT)

                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(OverlayDark)
                        .statusBarsPadding()
                        .padding(top = 10.dp, start = 4.dp, end = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        saveCurrentPosition()
                        onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextMain)
                    }
                    Text(
                        text = activeVideo.name,
                        color = TextMain,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                    )
                    IconButton(onClick = {
                        touchTick++
                        onToggleFavorite(activeVideo)
                    }) {
                        Icon(
                            imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = if (isFav) "Remove favorite" else "Add favorite",
                            tint = if (isFav) FavoritePink else TextMain
                        )
                    }
                    IconButton(onClick = {
                        touchTick++
                        saveCurrentPosition()
                        player.pause()
                        launchFloatingWindow(context, videos, pagerState.currentPage, player.currentPosition)
                    }) {
                        Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Float window", tint = TextMain)
                    }
                    IconButton(onClick = {
                        touchTick++
                        onMoveVideo(activeVideo)
                    }) {
                        Icon(Icons.Default.DriveFileMove, contentDescription = "Move video", tint = TextMain)
                    }
                    IconButton(onClick = {
                        touchTick++
                        onDeleteVideo(activeVideo)
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete video", tint = DangerRed)
                    }
                    Box {
                        IconButton(onClick = {
                            settingsOpen = true
                            touchTick++
                        }) {
                            Icon(Icons.Default.Settings, contentDescription = "Player settings", tint = TextMain)
                        }
                        DropdownMenu(
                            expanded = settingsOpen,
                            onDismissRequest = { settingsOpen = false },
                            containerColor = SurfaceDark
                        ) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text("Auto next", color = TextMain, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = playbackMode == PlaybackMode.AUTO_NEXT,
                                    onCheckedChange = {
                                        onModeChange()
                                        settingsOpen = false
                                    }
                                )
                            }
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text("Horizontal swipe", color = TextMain, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = slideMode == SlideMode.HORIZONTAL,
                                    onCheckedChange = { sideways ->
                                        onSlideModeChange(if (sideways) SlideMode.HORIZONTAL else SlideMode.VERTICAL)
                                        settingsOpen = false
                                    }
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                "Playback speed",
                                color = TextMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                            Row(
                                Modifier
                                    .padding(horizontal = 12.dp, vertical = 4.dp)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PLAYBACK_SPEED_OPTIONS.forEach { sp ->
                                    val active = kotlin.math.abs(playbackSpeed - sp) < 0.01f
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(if (active) TextMain else Color(0xFF2E2E2E))
                                            .clickable {
                                                onSpeedChange(sp)
                                                touchTick++
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            formatSpeedLabel(sp),
                                            color = if (active) Color.Black else TextMain,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            if (audioOptions.size > 1) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    "Audio track",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                                audioOptions.forEach { opt ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (opt.selected) "● ${opt.label}" else opt.label,
                                                color = TextMain,
                                                fontSize = 13.sp
                                            )
                                        },
                                        onClick = {
                                            player.trackSelectionParameters = player.trackSelectionParameters
                                                .buildUpon()
                                                .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                                                .addOverride(TrackSelectionOverride(opt.trackGroup, opt.trackIndex))
                                                .build()
                                            settingsOpen = false
                                        }
                                    )
                                }
                            }
                            if (textOptions.isNotEmpty()) {
                                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                                Text(
                                    "Subtitles",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (textDisabled) "● Off" else "Off",
                                            color = TextMain,
                                            fontSize = 13.sp
                                        )
                                    },
                                    onClick = {
                                        player.trackSelectionParameters = player.trackSelectionParameters
                                            .buildUpon()
                                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                                            .build()
                                        settingsOpen = false
                                    }
                                )
                                textOptions.forEach { opt ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (!textDisabled && opt.selected) "● ${opt.label}" else opt.label,
                                                color = TextMain,
                                                fontSize = 13.sp
                                            )
                                        },
                                        onClick = {
                                            player.trackSelectionParameters = player.trackSelectionParameters
                                                .buildUpon()
                                                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                                                .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                                                .addOverride(TrackSelectionOverride(opt.trackGroup, opt.trackIndex))
                                                .build()
                                            settingsOpen = false
                                        }
                                    )
                                }
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                            DropdownMenuItem(
                                text = { Text("Media info", color = TextMain) },
                                leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = TextMain) },
                                onClick = {
                                    settingsOpen = false
                                    onShowInfo(activeVideo)
                                }
                            )
                        }
                    }
                }
            }
        }

        if (perfMode.animationsEnabled) {
            AnimatedVisibility(
                visible = showTopBar,
                enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { -it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { -it / 2 },
                modifier = Modifier.align(Alignment.TopStart)
            ) {
                topBarContent()
            }
        } else if (showTopBar) {
            Box(Modifier.align(Alignment.TopStart)) {
                topBarContent()
            }
        }

        // Bottom control bar.
        val showBottomBar = controlsVisible && activeVideo != null
        val bottomBarContent: @Composable () -> Unit = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(OverlayDark)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                val effectiveDuration = if (duration > 0L) duration else (activeVideo?.duration?.coerceAtLeast(0L) ?: 0L)
                val safeDuration = effectiveDuration.coerceAtLeast(1L)
                val progress = (currentPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                Slider(
                    value = progress,
                    onValueChange = { fraction ->
                        touchTick++
                        val target = (fraction * safeDuration).toLong()
                        currentPos = target
                        player.seekTo(target)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = TextMain,
                        activeTrackColor = TextMain,
                        inactiveTrackColor = Color(0x55FFFFFF)
                    )
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(formatDuration(currentPos), color = TextMuted, fontSize = 12.sp)
                    Text(
                        if (kotlin.math.abs(playbackSpeed - 1.0f) >= 0.01f) formatSpeedLabel(playbackSpeed) else "",
                        color = TextMuted,
                        fontSize = 12.sp
                    )
                    Text(formatDuration(effectiveDuration), color = TextMuted, fontSize = 12.sp)
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = {
                        touchTick++
                        val target = (player.currentPosition - 5000L).coerceAtLeast(0L)
                        player.seekTo(target)
                        currentPos = target
                    }) {
                        Icon(
                            Icons.Default.Replay5,
                            contentDescription = "Back 5s",
                            tint = TextMain,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = {
                        touchTick++
                        if (player.isPlaying) player.pause() else player.play()
                    }) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = TextMain,
                            modifier = Modifier.size(40.dp)
                        )
                    }
                    IconButton(onClick = {
                        touchTick++
                        val maxPos = if (effectiveDuration > 0L) effectiveDuration else player.currentPosition + 5000L
                        val target = (player.currentPosition + 5000L).coerceAtMost(maxPos)
                        player.seekTo(target)
                        currentPos = target
                    }) {
                        Icon(
                            Icons.Default.Forward5,
                            contentDescription = "Forward 5s",
                            tint = TextMain,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = {
                        touchTick++
                        val currentUri = activeVideo?.uri
                        if (currentUri != null) {
                            val currentDeg = rotations[currentUri] ?: 0f
                            rotations[currentUri] = (currentDeg + 90f) % 360f
                        }
                    }) {
                        Icon(
                            Icons.Default.RotateRight,
                            contentDescription = "Rotate video (${activeRotation.toInt()}°)",
                            tint = TextMain,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }

        if (perfMode.animationsEnabled) {
            AnimatedVisibility(
                visible = showBottomBar,
                enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 2 },
                modifier = Modifier.align(Alignment.BottomStart)
            ) {
                bottomBarContent()
            }
        } else if (showBottomBar) {
            Box(Modifier.align(Alignment.BottomStart)) {
                bottomBarContent()
            }
        }
    }
}
