package com.satobii.player.player

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.satobii.player.gallery.decodePhoto
import com.satobii.player.gallery.rememberPreviewBitmap
import com.satobii.player.model.PerformanceMode
import com.satobii.player.model.SlideMode
import com.satobii.player.model.VideoEntry
import com.satobii.player.theme.DangerRed
import com.satobii.player.theme.FavoritePink
import com.satobii.player.theme.OverlayDark
import com.satobii.player.theme.TextMain
import com.satobii.player.theme.TextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

fun fitSize(maxW: Dp, maxH: Dp, aspect: Float, sideways: Boolean): Pair<Dp, Dp> {
    val availW = if (sideways) maxH else maxW
    val availH = if (sideways) maxW else maxH
    if (aspect <= 0f || availH.value <= 0f) return availW to availH
    return if (availW.value / availH.value > aspect) {
        (availH * aspect) to availH
    } else {
        availW to (availW / aspect)
    }
}

@Composable
fun PagePreview(uri: Uri, isVideo: Boolean, rotation: Float, maxW: Dp, maxH: Dp) {
    val bmp = rememberPreviewBitmap(uri, isVideo)
    if (bmp != null) {
        val rotDeg = ((rotation.toInt() % 360) + 360) % 360
        val aspect = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
        val (w, h) = fitSize(maxW, maxH, aspect, rotDeg == 90 || rotDeg == 270)
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .requiredSize(w, h)
                .graphicsLayer { rotationZ = rotation }
        )
    }
}

@Composable
fun SlidePager(
    state: PagerState,
    vertical: Boolean,
    modifier: Modifier = Modifier,
    userScrollEnabled: Boolean = true,
    pageSpacing: Dp = 0.dp,
    beyondViewportPageCount: Int = 0,
    pageContent: @Composable PagerScope.(Int) -> Unit
) {
    if (vertical) {
        VerticalPager(
            state = state,
            modifier = modifier,
            userScrollEnabled = userScrollEnabled,
            pageSpacing = pageSpacing,
            beyondViewportPageCount = beyondViewportPageCount,
            pageContent = pageContent
        )
    } else {
        HorizontalPager(
            state = state,
            modifier = modifier,
            userScrollEnabled = userScrollEnabled,
            pageSpacing = pageSpacing,
            beyondViewportPageCount = beyondViewportPageCount,
            pageContent = pageContent
        )
    }
}

private fun clampOffset(offset: Offset, scale: Float, width: Float, height: Float): Offset {
    val maxX = (width * (scale - 1f)) / 2f
    val maxY = (height * (scale - 1f)) / 2f
    return Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
}

@Composable
private fun ZoomablePhoto(
    uri: Uri,
    maxDim: Int,
    onTap: () -> Unit,
    onZoomChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, uri, maxDim) {
        value = withContext(Dispatchers.IO) { decodePhoto(context, uri, maxDim) }
    }
    val preview = rememberPreviewBitmap(uri, false)
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale > 1f) { onZoomChanged(scale > 1f) }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tapPos ->
                        if (scale > 1f) {
                            scale = 1f
                            offset = Offset.Zero
                        } else {
                            val target = 2.5f
                            val center = Offset(size.width / 2f, size.height / 2f)
                            scale = target
                            offset = clampOffset(
                                (tapPos - center) * (1f - target),
                                target,
                                size.width.toFloat(),
                                size.height.toFloat()
                            )
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val newScale = (scale * zoom).coerceIn(1f, 6f)
                            scale = newScale
                            offset = if (newScale <= 1f) {
                                Offset.Zero
                            } else {
                                clampOffset(
                                    offset + pan,
                                    newScale,
                                    size.width.toFloat(),
                                    size.height.toFloat()
                                )
                            }
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val bmp = (bitmap ?: preview)?.takeIf { !it.isRecycled }
        if (bmp != null) {
            val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    }
            )
        } else {
            CircularProgressIndicator(color = TextMain, strokeWidth = 2.dp, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
fun PhotoViewerScreen(
    photos: List<VideoEntry>,
    initialIndex: Int,
    slideMode: SlideMode,
    perfMode: PerformanceMode,
    favorites: Set<String>,
    onToggleFavorite: (VideoEntry) -> Unit,
    onShowInfo: (VideoEntry) -> Unit,
    onMovePhoto: (VideoEntry) -> Unit,
    onDeletePhoto: (VideoEntry) -> Unit,
    onBack: () -> Unit
) {
    val safeInitial = initialIndex.coerceIn(0, (photos.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitial) { photos.size }
    var barsVisible by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    val current = photos.getOrNull(pagerState.currentPage.coerceIn(0, (photos.size - 1).coerceAtLeast(0)))

    LaunchedEffect(pagerState.currentPage) { zoomed = false }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        SlidePager(
            state = pagerState,
            vertical = slideMode == SlideMode.VERTICAL,
            userScrollEnabled = !zoomed,
            pageSpacing = 12.dp,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val photo = photos.getOrNull(page)
            if (photo != null) {
                ZoomablePhoto(
                    uri = photo.uri,
                    maxDim = perfMode.photoMaxDim,
                    onTap = { barsVisible = !barsVisible },
                    onZoomChanged = { z -> if (page == pagerState.currentPage) zoomed = z }
                )
            }
        }

        if (barsVisible && current != null) {
            val isFav = current.uri.toString() in favorites
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(OverlayDark)
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 4.dp, end = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextMain)
                }
                Text(
                    text = current.name,
                    color = TextMain,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                Text(
                    text = "${(pagerState.currentPage + 1).coerceAtMost(photos.size)} / ${photos.size}",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                IconButton(onClick = { onToggleFavorite(current) }) {
                    Icon(
                        imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFav) "Remove favorite" else "Add favorite",
                        tint = if (isFav) FavoritePink else TextMain
                    )
                }
                IconButton(onClick = { onShowInfo(current) }) {
                    Icon(Icons.Default.Info, contentDescription = "Info", tint = TextMain)
                }
                IconButton(onClick = { onMovePhoto(current) }) {
                    Icon(Icons.Default.DriveFileMove, contentDescription = "Move photo", tint = TextMain)
                }
                IconButton(onClick = { onDeletePhoto(current) }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete photo", tint = DangerRed)
                }
            }
        }
    }
}
