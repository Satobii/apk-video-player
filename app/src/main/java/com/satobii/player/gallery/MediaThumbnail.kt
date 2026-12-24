package com.satobii.player.gallery

import android.content.ComponentCallbacks2
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.satobii.player.model.PerformanceMode
import com.satobii.player.theme.ThumbPlaceholder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

object ThumbnailCache {
    // Use 1/8 of max heap, clamped to 8MB..64MB to stay smooth without OOM risk.
    private val maxCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 8L)
        .toInt()
        .coerceIn(8 * 1024, 64 * 1024)

    val cache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount / 1024
    }

    // Deduplicate concurrent decodes for the same thumbnail key.
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<Bitmap?>>()

    suspend fun getOrLoad(key: String, loader: () -> Bitmap?): Bitmap? {
        cache.get(key)?.let { return it }

        val newDeferred = CompletableDeferred<Bitmap?>()
        val existing = inFlight.putIfAbsent(key, newDeferred)
        if (existing != null) {
            return try {
                existing.await()
            } catch (_: Exception) {
                null
            }
        }

        return try {
            val loaded = withContext(Dispatchers.IO) {
                cache.get(key) ?: loader()
            }
            if (loaded != null) {
                cache.put(key, loaded)
            }
            newDeferred.complete(loaded)
            loaded
        } catch (t: Throwable) {
            newDeferred.complete(null)
            null
        } finally {
            inFlight.remove(key, newDeferred)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> cache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> cache.trimToSize(maxCacheKb / 4)
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> cache.trimToSize(maxCacheKb / 2)
        }
    }
}

private fun loadRawThumbnail(
    context: Context,
    uri: Uri,
    isVideo: Boolean,
    width: Int,
    height: Int
): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.applicationContext.contentResolver.loadThumbnail(uri, Size(width, height), null)
        } else {
            @Suppress("DEPRECATION")
            val id = ContentUris.parseId(uri)
            @Suppress("DEPRECATION")
            if (isVideo) {
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.applicationContext.contentResolver,
                    id,
                    MediaStore.Video.Thumbnails.MINI_KIND,
                    null
                )
            } else {
                MediaStore.Images.Thumbnails.getThumbnail(
                    context.applicationContext.contentResolver,
                    id,
                    MediaStore.Images.Thumbnails.MINI_KIND,
                    null
                )
            }
        }
    } catch (_: Throwable) {
        null
    }
}

@Composable
fun MediaThumbnail(
    uri: Uri,
    isVideo: Boolean,
    perfMode: PerformanceMode,
    modifier: Modifier = Modifier,
    square: Boolean = false
) {
    val context = LocalContext.current
    val thumbW = if (square) perfMode.thumbWidth * 2 else perfMode.thumbWidth
    val thumbH = if (square) perfMode.thumbWidth * 2 else perfMode.thumbHeight
    val cacheKey = remember(uri, thumbW, thumbH) { "${uri}_${thumbW}x$thumbH" }
    var bitmap by remember(cacheKey) { mutableStateOf(ThumbnailCache.cache.get(cacheKey)) }

    LaunchedEffect(cacheKey) {
        if (bitmap == null) {
            val loaded = ThumbnailCache.getOrLoad(cacheKey) {
                loadRawThumbnail(context, uri, isVideo, thumbW, thumbH)
            }
            if (isActive && loaded != null) {
                bitmap = loaded
            }
        }
    }

    Box(
        modifier.background(ThumbPlaceholder),
        contentAlignment = Alignment.Center
    ) {
        val currentBitmap = bitmap
        if (currentBitmap != null && !currentBitmap.isRecycled) {
            val imageBitmap = remember(currentBitmap) { currentBitmap.asImageBitmap() }
            Image(
                bitmap = imageBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = if (isVideo) Icons.Default.PlayArrow else Icons.Default.ImageIcon,
                contentDescription = null,
                tint = Color(0xFF9E9E9E),
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

/** Larger preview thumbnail so adjacent pager pages are never blank black while sliding. */
@Composable
fun rememberPreviewBitmap(uri: Uri, isVideo: Boolean): Bitmap? {
    val context = LocalContext.current
    val key = remember(uri) { "${uri}_preview" }
    var bmp by remember(key) { mutableStateOf(ThumbnailCache.cache.get(key)) }
    LaunchedEffect(key) {
        if (bmp == null) {
            val loaded = ThumbnailCache.getOrLoad(key) {
                loadRawThumbnail(context, uri, isVideo, 720, 1280)
            }
            if (isActive && loaded != null) {
                bmp = loaded
            }
        }
    }
    return bmp?.takeIf { !it.isRecycled }
}

/**
 * Decode a photo safely with power-of-2 subsampling and EXIF orientation handling.
 * Only recycles the temporary unrotated intermediate bitmap when a distinct rotated copy is produced.
 */
fun decodePhoto(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return try {
        val resolver = context.applicationContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null

        var sample = 1
        while (longest / sample > maxDim) sample *= 2

        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            ?: return null

        val orientation = try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bmp
        }
        val transformed = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
        if (transformed !== bmp) {
            bmp.recycle()
        }
        transformed
    } catch (_: Throwable) {
        null
    }
}
