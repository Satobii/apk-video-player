package com.satobii.player.data

import android.content.ContentResolver
import android.content.ContentUris
import android.os.Build
import android.provider.MediaStore
import com.satobii.player.model.AlbumEntry
import com.satobii.player.model.CustomAlbum
import com.satobii.player.model.SortMode
import com.satobii.player.model.VideoEntry
import java.io.File
import java.util.Locale

object MediaRepository {

    fun queryMedia(resolver: ContentResolver): List<VideoEntry> {
        val videos = try {
            queryVideos(resolver)
        } catch (_: Exception) {
            emptyList()
        }
        val images = try {
            queryImages(resolver)
        } catch (_: Exception) {
            emptyList()
        }
        return videos + images
    }

    private fun queryVideos(resolver: ContentResolver): List<VideoEntry> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Video.Media.BUCKET_ID)
            add(MediaStore.Video.Media.DATE_ADDED)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.WIDTH)
            add(MediaStore.Video.Media.HEIGHT)
            add(MediaStore.Video.Media.MIME_TYPE)
            @Suppress("DEPRECATION")
            add(MediaStore.Video.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val result = ArrayList<VideoEntry>(256)
        resolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.Video.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val widthCol = cursor.getColumnIndex(MediaStore.Video.Media.WIDTH)
            val heightCol = cursor.getColumnIndex(MediaStore.Video.Media.HEIGHT)
            val mimeCol = cursor.getColumnIndex(MediaStore.Video.Media.MIME_TYPE)
            @Suppress("DEPRECATION")
            val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
            val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)
                result += VideoEntry(
                    uri = uri,
                    name = cursor.getString(nameCol) ?: "Video",
                    album = cursor.getString(albumCol) ?: "Other",
                    albumId = cursor.getLong(bucketIdCol),
                    dateAdded = cursor.getLong(dateCol),
                    size = cursor.getLong(sizeCol),
                    duration = cursor.getLong(durationCol),
                    isVideo = true,
                    dataPath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else "",
                    relativePath = if (relCol >= 0) cursor.getString(relCol) ?: "" else "",
                    width = if (widthCol >= 0) cursor.getInt(widthCol) else 0,
                    height = if (heightCol >= 0) cursor.getInt(heightCol) else 0,
                    mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                )
            }
        }
        return result
    }

    private fun queryImages(resolver: ContentResolver): List<VideoEntry> {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Images.Media._ID)
            add(MediaStore.Images.Media.DISPLAY_NAME)
            add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            add(MediaStore.Images.Media.BUCKET_ID)
            add(MediaStore.Images.Media.DATE_ADDED)
            add(MediaStore.Images.Media.SIZE)
            add(MediaStore.Images.Media.WIDTH)
            add(MediaStore.Images.Media.HEIGHT)
            add(MediaStore.Images.Media.MIME_TYPE)
            @Suppress("DEPRECATION")
            add(MediaStore.Images.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val result = ArrayList<VideoEntry>(256)
        resolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.Images.Media.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
            val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
            val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
            @Suppress("DEPRECATION")
            val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
            val relCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            } else -1

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val uri = ContentUris.withAppendedId(collection, id)
                result += VideoEntry(
                    uri = uri,
                    name = cursor.getString(nameCol) ?: "Photo",
                    album = cursor.getString(albumCol) ?: "Other",
                    albumId = cursor.getLong(bucketIdCol),
                    dateAdded = cursor.getLong(dateCol),
                    size = cursor.getLong(sizeCol),
                    duration = 0L,
                    isVideo = false,
                    dataPath = if (dataCol >= 0) cursor.getString(dataCol) ?: "" else "",
                    relativePath = if (relCol >= 0) cursor.getString(relCol) ?: "" else "",
                    width = if (widthCol >= 0) cursor.getInt(widthCol) else 0,
                    height = if (heightCol >= 0) cursor.getInt(heightCol) else 0,
                    mimeType = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                )
            }
        }
        return result
    }

    fun buildAlbums(
        media: List<VideoEntry>,
        customAlbums: List<CustomAlbum>
    ): List<AlbumEntry> {
        val mediaAlbums = media.groupBy { it.albumId }
            .map { (id, items) ->
                val cover = items.maxByOrNull { it.dateAdded }
                val folderPath = items.firstOrNull { it.dataPath.isNotBlank() }
                    ?.let { File(it.dataPath).parent }
                    .orEmpty()
                AlbumEntry(
                    id = id,
                    name = items.first().album,
                    count = items.size,
                    cover = cover?.uri,
                    coverIsVideo = cover?.isVideo ?: true,
                    videoCount = items.count { it.isVideo },
                    photoCount = items.count { !it.isVideo },
                    folderPath = folderPath,
                    isCustomEmpty = false
                )
            }
        val existingPaths = mediaAlbums.mapNotNull { a ->
            a.folderPath.takeIf { it.isNotBlank() }?.trimEnd('/')?.lowercase(Locale.ROOT)
        }.toSet()

        val emptyCustomEntries = customAlbums.filter { c ->
            c.path.trimEnd('/').lowercase(Locale.ROOT) !in existingPaths
        }.map { c ->
            AlbumEntry(
                id = c.id,
                name = c.name,
                count = 0,
                cover = null,
                coverIsVideo = false,
                videoCount = 0,
                photoCount = 0,
                folderPath = c.path,
                isCustomEmpty = true
            )
        }
        return (mediaAlbums + emptyCustomEntries)
            .sortedBy { it.name.lowercase(Locale.ROOT) }
    }
}

fun sortVideos(videos: List<VideoEntry>, mode: SortMode, ascending: Boolean): List<VideoEntry> {
    val sorted = when (mode) {
        SortMode.NAME -> videos.sortedBy { it.name.lowercase(Locale.ROOT) }
        SortMode.DATE -> videos.sortedBy { it.dateAdded }
        SortMode.SIZE -> videos.sortedBy { it.size }
    }
    return if (ascending) sorted else sorted.reversed()
}

fun filterMediaByQuery(videos: List<VideoEntry>, query: String): List<VideoEntry> {
    val q = query.trim().lowercase(Locale.ROOT)
    if (q.isEmpty()) return videos
    return videos.filter { entry ->
        entry.name.lowercase(Locale.ROOT).contains(q) ||
            entry.album.lowercase(Locale.ROOT).contains(q) ||
            entry.mimeType.lowercase(Locale.ROOT).contains(q)
    }
}

fun directionLabel(ascending: Boolean): String = if (ascending) "↑" else "↓"

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> String.format(Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000L -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
    bytes >= 1_000L -> "${bytes / 1_000L} KB"
    else -> "$bytes B"
}

fun formatDuration(ms: Long): String {
    val total = (ms / 1000L).coerceAtLeast(0L)
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val seconds = total % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
