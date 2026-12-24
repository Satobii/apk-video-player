package com.satobii.player.model

import android.net.Uri

data class VideoEntry(
    val uri: Uri,
    val name: String,
    val album: String,
    val albumId: Long,
    val dateAdded: Long,
    val size: Long,
    val duration: Long,
    val isVideo: Boolean = true,
    val dataPath: String = "",
    val relativePath: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String = ""
)

data class AlbumEntry(
    val id: Long,
    val name: String,
    val count: Int,
    val cover: Uri?,
    val coverIsVideo: Boolean,
    val videoCount: Int,
    val photoCount: Int,
    val folderPath: String = "",
    val isCustomEmpty: Boolean = false,
    val isVirtualFavorites: Boolean = false
)

enum class MediaFilter { ALL, VIDEOS, PHOTOS, FAVORITES }

/** Slide direction for both video and photo pagers. */
enum class SlideMode { VERTICAL, HORIZONTAL }

/** User-created virtual folder that groups albums together without mixing media files. */
data class AlbumGroup(
    val id: Long,
    val name: String,
    val albumIds: List<Long>
)

/** Real storage album folder created by the user so empty albums still appear. */
data class CustomAlbum(
    val id: Long,
    val name: String,
    val path: String
)

/** Unified tile model for the album list (ordinary album, virtual folder, or Favorites). */
data class AlbumTileData(
    val key: String,
    val title: String,
    val subtitle: String,
    val cover: Uri?,
    val coverIsVideo: Boolean,
    val albumId: Long?,
    val groupId: Long?,
    val isFavorites: Boolean = false
)

data class FolderEditorRequest(
    val groupId: Long?,
    val preselect: Set<Long> = emptySet()
)

enum class SortMode { NAME, DATE, SIZE }

enum class PlaybackMode { REPEAT, AUTO_NEXT }

enum class PerformanceMode(
    val label: String,
    val thumbWidth: Int,
    val thumbHeight: Int,
    val animationsEnabled: Boolean,
    val photoMaxDim: Int
) {
    LOW("Low (Fast, No Animation)", 128, 72, false, 1280),
    MEDIUM("Medium (Balanced)", 160, 96, true, 2048),
    HIGH("High (Sharp + Animation)", 320, 192, true, 2560)
}

const val FAVORITES_ALBUM_ID: Long = Long.MIN_VALUE + 42L

fun albumSubtitle(album: AlbumEntry): String {
    val parts = buildList {
        if (album.videoCount > 0) add("${album.videoCount} videos")
        if (album.photoCount > 0) add("${album.photoCount} photos")
    }
    return if (parts.isEmpty()) "0 items" else parts.joinToString(" · ")
}

fun screenRank(screen: String): Int = when (screen) {
    "albums" -> 0
    "group" -> 1
    "videos" -> 2
    else -> 3
}
