package com.satobii.player

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.result.IntentSenderRequest
import android.util.LruCache
import android.util.Size
import android.view.TextureView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Forward5
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image as ImageIcon
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay5
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

private val Bg = Color(0xFF101010)
private val SurfaceDark = Color(0xFF1D1D1D)
private val ThumbPlaceholder = Color(0xFF3A3A3A)
private val TextMain = Color(0xFFF4F4F4)
private val TextMuted = Color(0xFF9B9B9B)

private const val PREFS_NAME = "astra_player_prefs"
private const val KEY_PERF_MODE = "perf_mode"
private const val KEY_SORT_MODE = "sort_mode"
private const val KEY_SORT_ASC = "sort_asc"
private const val KEY_GRID_MODE = "grid_mode"
private const val KEY_ALBUM_GRID = "album_grid_mode"
private const val KEY_GROUPS = "album_groups"
private const val KEY_PLAYBACK_MODE = "playback_mode"
private const val KEY_MEDIA_FILTER = "media_filter"
private const val KEY_SLIDE_MODE = "slide_mode"

private object ThumbnailCache {
    private val maxCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 5L).toInt().coerceAtLeast(8192)
    val cache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }
}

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
    val relativePath: String = ""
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
    val isCustomEmpty: Boolean = false
)

enum class MediaFilter { ALL, VIDEOS, PHOTOS }

/** Arah slide untuk video DAN gambar. */
enum class SlideMode { VERTICAL, HORIZONTAL }

/** Folder buatan user: kumpulan album. Video/gambar tak bercampur, album je yang dikumpul. */
data class AlbumGroup(val id: Long, val name: String, val albumIds: List<Long>)

/** Data satu tile di skrin album (boleh jadi album biasa atau folder). */
data class AlbumTileData(
    val key: String,
    val title: String,
    val subtitle: String,
    val cover: Uri?,
    val coverIsVideo: Boolean,
    val albumId: Long?,
    val groupId: Long?
)

data class FolderEditorRequest(val groupId: Long?, val preselect: Set<Long> = emptySet())

private fun albumSubtitle(album: AlbumEntry): String {
    val parts = buildList {
        if (album.videoCount > 0) add("${album.videoCount} videos")
        if (album.photoCount > 0) add("${album.photoCount} photos")
    }
    return if (parts.isEmpty()) "0 items" else parts.joinToString(" · ")
}

private fun screenRank(screen: String): Int = when (screen) {
    "albums" -> 0
    "group" -> 1
    "videos" -> 2
    else -> 3
}

enum class SortMode { NAME, DATE, SIZE }
enum class PlaybackMode { REPEAT, AUTO_NEXT }
enum class PerformanceMode(val label: String, val thumbWidth: Int, val thumbHeight: Int, val animationsEnabled: Boolean) {
    LOW("Low (Fast, No Animation)", 128, 72, false),
    MEDIUM("Medium (Balanced)", 160, 96, true),
    HIGH("High (Sharp + Animation)", 320, 192, true)
}

private fun loadSavedPerfMode(context: Context): PerformanceMode {
    val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_PERF_MODE, PerformanceMode.MEDIUM.name)
    return PerformanceMode.entries.firstOrNull { it.name == saved } ?: PerformanceMode.MEDIUM
}

private fun savePerfMode(context: Context, mode: PerformanceMode) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_PERF_MODE, mode.name)
        .apply()
}

private fun loadSavedSortMode(context: Context): SortMode {
    val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_SORT_MODE, SortMode.DATE.name)
    return SortMode.entries.firstOrNull { it.name == saved } ?: SortMode.DATE
}

private fun loadSavedSortAsc(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(KEY_SORT_ASC, false)
}

private fun loadSavedGridMode(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(KEY_GRID_MODE, true)
}

private fun saveGridMode(context: Context, grid: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_GRID_MODE, grid)
        .apply()
}

private fun loadSavedPlaybackMode(context: Context): PlaybackMode {
    val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_PLAYBACK_MODE, PlaybackMode.REPEAT.name)
    return PlaybackMode.entries.firstOrNull { it.name == saved } ?: PlaybackMode.REPEAT
}

private fun savePlaybackMode(context: Context, mode: PlaybackMode) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_PLAYBACK_MODE, mode.name)
        .apply()
}

private fun loadSavedSlideMode(context: Context): SlideMode {
    val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_SLIDE_MODE, SlideMode.VERTICAL.name)
    return SlideMode.entries.firstOrNull { it.name == saved } ?: SlideMode.VERTICAL
}

private fun saveSlideMode(context: Context, mode: SlideMode) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_SLIDE_MODE, mode.name)
        .apply()
}

private fun loadSavedMediaFilter(context: Context): MediaFilter {
    val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_MEDIA_FILTER, MediaFilter.ALL.name)
    return MediaFilter.entries.firstOrNull { it.name == saved } ?: MediaFilter.ALL
}

private fun saveMediaFilter(context: Context, filter: MediaFilter) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_MEDIA_FILTER, filter.name)
        .apply()
}

private fun loadSavedAlbumGrid(context: Context): Boolean {
    return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getBoolean(KEY_ALBUM_GRID, true)
}

private fun saveAlbumGrid(context: Context, grid: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putBoolean(KEY_ALBUM_GRID, grid)
        .apply()
}

private fun loadGroups(context: Context): List<AlbumGroup> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_GROUPS, null) ?: return emptyList()
    return try {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val ids = o.getJSONArray("albums")
            AlbumGroup(
                id = o.getLong("id"),
                name = o.getString("name"),
                albumIds = (0 until ids.length()).map { ids.getLong(it) }
            )
        }
    } catch (_: Exception) {
        emptyList()
    }
}

private fun saveGroups(context: Context, groups: List<AlbumGroup>) {
    val arr = JSONArray()
    groups.forEach { g ->
        arr.put(
            JSONObject()
                .put("id", g.id)
                .put("name", g.name)
                .put("albums", JSONArray(g.albumIds))
        )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_GROUPS, arr.toString())
        .apply()
}

private fun mediaPermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 33) {
        arrayOf(Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_IMAGES)
    } else {
        arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

private fun hasAnyMediaPermission(context: Context): Boolean =
    mediaPermissions().any { context.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

private fun saveSortSettings(context: Context, mode: SortMode, ascending: Boolean) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_SORT_MODE, mode.name)
        .putBoolean(KEY_SORT_ASC, ascending)
        .apply()
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(16, 16, 16)
        window.navigationBarColor = android.graphics.Color.rgb(16, 16, 16)
        AppHolder.resolver = contentResolver
        setContent { AstraApp() }
    }
}

@Composable
private fun AstraApp() {
    val context = LocalContext.current
    var hasPermission by remember { mutableStateOf(hasAnyMediaPermission(context)) }
    var albums by remember { mutableStateOf<List<AlbumEntry>>(emptyList()) }
    var allVideos by remember { mutableStateOf<List<VideoEntry>>(emptyList()) }
    var selectedAlbum by remember { mutableStateOf<Long?>(null) }
    var screen by remember { mutableStateOf("albums") }
    var sortMode by remember { mutableStateOf(loadSavedSortMode(context)) }
    var ascending by remember { mutableStateOf(loadSavedSortAsc(context)) }
    var playbackMode by remember { mutableStateOf(loadSavedPlaybackMode(context)) }
    var perfMode by remember { mutableStateOf(loadSavedPerfMode(context)) }
    var activeVideos by remember { mutableStateOf<List<VideoEntry>>(emptyList()) }
    var startAt by remember { mutableIntStateOf(0) }
    var activePhotos by remember { mutableStateOf<List<VideoEntry>>(emptyList()) }
    var photoStart by remember { mutableIntStateOf(0) }
    var mediaFilter by remember { mutableStateOf(loadSavedMediaFilter(context)) }
    var gridMode by remember { mutableStateOf(loadSavedGridMode(context)) }
    var slideMode by remember { mutableStateOf(loadSavedSlideMode(context)) }
    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    var albumGridMode by remember { mutableStateOf(loadSavedAlbumGrid(context)) }
    val homeGridState = rememberLazyGridState()
    val homeListState = rememberLazyListState()
    val groupGridState = rememberLazyGridState()
    val groupListState = rememberLazyListState()
    var groups by remember { mutableStateOf(loadGroups(context)) }
    var selectedGroupId by remember { mutableStateOf<Long?>(null) }
    var openedFromGroup by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf<FolderEditorRequest?>(null) }
    var tileMenu by remember { mutableStateOf<AlbumTileData?>(null) }
    var miniPlayerActive by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var customAlbums by remember { mutableStateOf(loadCustomAlbums(context)) }
    var showNewAlbumDialog by remember { mutableStateOf(false) }
    var newAlbumAddToGroupId by remember { mutableStateOf<Long?>(null) }
    var newAlbumThenMoveItems by remember { mutableStateOf<List<VideoEntry>?>(null) }
    var itemsPendingMove by remember { mutableStateOf<List<VideoEntry>?>(null) }
    var itemsPendingDelete by remember { mutableStateOf<List<VideoEntry>?>(null) }
    var showAllFilesDialog by remember { mutableStateOf(false) }
    var pendingSystemMoveTarget by remember { mutableStateOf<File?>(null) }
    var pendingSystemMoveItems by remember { mutableStateOf<List<VideoEntry>>(emptyList()) }
    var pendingSystemDeleteItems by remember { mutableStateOf<List<VideoEntry>>(emptyList()) }
    val appScope = rememberCoroutineScope()

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    val removeUrisFromActiveQueues: (Set<Uri>) -> Unit = { removed ->
        if (removed.isNotEmpty()) {
            allVideos = allVideos.filter { it.uri !in removed }
            val nextPhotos = activePhotos.filter { it.uri !in removed }
            val nextVideos = activeVideos.filter { it.uri !in removed }
            if (screen == "photo") {
                if (nextPhotos.isEmpty()) {
                    activePhotos = emptyList()
                    screen = "videos"
                } else {
                    photoStart = photoStart.coerceIn(0, nextPhotos.lastIndex)
                    activePhotos = nextPhotos
                }
            } else {
                activePhotos = nextPhotos
            }
            if (screen == "player") {
                if (nextVideos.isEmpty()) {
                    activeVideos = emptyList()
                    miniPlayerActive = false
                    player.stop()
                    screen = "videos"
                } else {
                    startAt = startAt.coerceIn(0, nextVideos.lastIndex)
                    activeVideos = nextVideos
                }
            } else {
                activeVideos = nextVideos
            }
        }
    }

    val systemDeleteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val doneUris = pendingSystemDeleteItems.map { it.uri }.toSet()
            removeUrisFromActiveQueues(doneUris)
            refreshToken++
            Toast.makeText(context, "Deleted ${doneUris.size} item(s)", Toast.LENGTH_SHORT).show()
        }
        pendingSystemDeleteItems = emptyList()
    }

    val systemMoveLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val target = pendingSystemMoveTarget
        val itemsToMove = pendingSystemMoveItems
        pendingSystemMoveTarget = null
        pendingSystemMoveItems = emptyList()
        if (result.resultCode == Activity.RESULT_OK && target != null && itemsToMove.isNotEmpty()) {
            appScope.launch {
                val res = withContext(Dispatchers.IO) {
                    moveMediaItemsToFolder(context, itemsToMove, target)
                }
                if (res.movedUris.isNotEmpty()) {
                    removeUrisFromActiveQueues(res.movedUris)
                    Toast.makeText(context, "Moved ${res.movedUris.size} item(s) to ${target.name}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, res.errorMessage ?: "Could not move files", Toast.LENGTH_SHORT).show()
                }
                refreshToken++
            }
        }
    }

    val executeDelete: (List<VideoEntry>) -> Unit = { items ->
        if (items.isNotEmpty()) {
            if (screen == "player") player.pause()
            appScope.launch {
                val res = withContext(Dispatchers.IO) {
                    deleteMediaItems(context, items)
                }
                if (res.deletedUris.isNotEmpty()) {
                    removeUrisFromActiveQueues(res.deletedUris)
                }
                if (res.pendingUris.isNotEmpty()) {
                    pendingSystemDeleteItems = items.filter { it.uri in res.pendingUris }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val pi = MediaStore.createDeleteRequest(context.contentResolver, res.pendingUris)
                        systemDeleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } else if (res.pendingIntentSender != null) {
                        systemDeleteLauncher.launch(IntentSenderRequest.Builder(res.pendingIntentSender).build())
                    } else {
                        showAllFilesDialog = true
                    }
                } else if (res.deletedUris.isNotEmpty()) {
                    Toast.makeText(context, "Deleted ${res.deletedUris.size} item(s)", Toast.LENGTH_SHORT).show()
                    refreshToken++
                } else if (res.failedCount > 0) {
                    showAllFilesDialog = true
                }
            }
        }
    }

    val executeMove: (List<VideoEntry>, File, String) -> Unit = { items, targetDir, targetName ->
        if (items.isNotEmpty()) {
            if (screen == "player") player.pause()
            appScope.launch {
                val res = withContext(Dispatchers.IO) {
                    moveMediaItemsToFolder(context, items, targetDir)
                }
                if (res.movedUris.isNotEmpty()) {
                    removeUrisFromActiveQueues(res.movedUris)
                }
                if (res.pendingUris.isNotEmpty()) {
                    pendingSystemMoveTarget = targetDir
                    pendingSystemMoveItems = items.filter { it.uri in res.pendingUris }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        val pi = MediaStore.createWriteRequest(context.contentResolver, res.pendingUris)
                        systemMoveLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } else if (res.pendingIntentSender != null) {
                        systemMoveLauncher.launch(IntentSenderRequest.Builder(res.pendingIntentSender).build())
                    } else {
                        showAllFilesDialog = true
                    }
                } else if (res.movedUris.isNotEmpty()) {
                    Toast.makeText(context, "Moved ${res.movedUris.size} item(s) to \"$targetName\"", Toast.LENGTH_SHORT).show()
                    refreshToken++
                } else if (res.failedCount > 0) {
                    if (!hasAllFilesAccess(context)) {
                        showAllFilesDialog = true
                    } else {
                        Toast.makeText(context, res.errorMessage ?: "Failed to move files", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    val updatePerfMode: (PerformanceMode) -> Unit = { mode ->
        perfMode = mode
        savePerfMode(context, mode)
    }

    val updateSlideMode: (SlideMode) -> Unit = { mode ->
        slideMode = mode
        saveSlideMode(context, mode)
    }

    val updateGroups: (List<AlbumGroup>) -> Unit = { newGroups ->
        groups = newGroups
        saveGroups(context, newGroups)
    }

    val updateSort: (SortMode) -> Unit = { mode ->
        if (sortMode == mode) {
            ascending = !ascending
        } else {
            sortMode = mode
            ascending = mode == SortMode.NAME
        }
        saveSortSettings(context, sortMode, ascending)
    }


    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hasPermission = hasAnyMediaPermission(context)
        if (hasPermission) refreshToken++
    }

    // Kalau app lama dah ada permission video je, minta permission gambar sekali.
    LaunchedEffect(Unit) {
        val missing = mediaPermissions().filter {
            context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (hasPermission && missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    LaunchedEffect(hasPermission, refreshToken) {
        if (hasPermission) {
            val result = withContext(Dispatchers.IO) { queryMedia() }
            val loadedCustom = withContext(Dispatchers.IO) { loadCustomAlbums(context) }
            allVideos = result
            customAlbums = loadedCustom
            albums = withContext(Dispatchers.Default) {
                val mediaAlbums = result.groupBy { it.albumId }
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
                val emptyCustomEntries = loadedCustom.filter { c ->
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
                (mediaAlbums + emptyCustomEntries)
                    .sortedBy { it.name.lowercase(Locale.ROOT) }
            }
        }
    }

    val leavePlayerToPlaylist = {
        miniPlayerActive = activeVideos.isNotEmpty()
        screen = "videos"
    }

    val closeMiniPlayer = {
        miniPlayerActive = false
        player.pause()
    }

    BackHandler(enabled = hasPermission && screen == "player") {
        leavePlayerToPlaylist()
    }

    BackHandler(enabled = hasPermission && screen == "photo") {
        screen = "videos"
    }

    BackHandler(enabled = hasPermission && screen == "videos") {
        screen = if (openedFromGroup && selectedGroupId != null) "group" else "albums"
    }

    BackHandler(enabled = hasPermission && screen == "group") {
        screen = "albums"
    }

    val groupedAlbumIds = remember(groups) { groups.flatMap { it.albumIds }.toSet() }

    val homeTiles = remember(albums, groups) {
        val groupTiles = groups.map { g ->
            val members = g.albumIds.mapNotNull { id -> albums.firstOrNull { it.id == id } }
            val first = members.firstOrNull()
            AlbumTileData(
                key = "g_${g.id}",
                title = g.name,
                subtitle = "${members.size} albums · ${members.sumOf { it.count }} items",
                cover = first?.cover,
                coverIsVideo = first?.coverIsVideo ?: true,
                albumId = null,
                groupId = g.id
            )
        }
        val albumTiles = albums.filter { it.id !in groupedAlbumIds }.map { a ->
            AlbumTileData(
                key = "a_${a.id}",
                title = a.name,
                subtitle = albumSubtitle(a),
                cover = a.cover,
                coverIsVideo = a.coverIsVideo,
                albumId = a.id,
                groupId = null
            )
        }
        groupTiles + albumTiles
    }

    val currentGroup = groups.firstOrNull { it.id == selectedGroupId }
    val groupTiles = remember(albums, currentGroup) {
        (currentGroup?.albumIds ?: emptyList()).mapNotNull { id -> albums.firstOrNull { it.id == id } }
            .map { a ->
                AlbumTileData(
                    key = "a_${a.id}",
                    title = a.name,
                    subtitle = albumSubtitle(a),
                    cover = a.cover,
                    coverIsVideo = a.coverIsVideo,
                    albumId = a.id,
                    groupId = null
                )
            }
    }

    val sortedAlbumMedia by remember(allVideos, selectedAlbum, sortMode, ascending, mediaFilter) {
        derivedStateOf {
            val base = allVideos.filter {
                it.albumId == selectedAlbum && when (mediaFilter) {
                    MediaFilter.ALL -> true
                    MediaFilter.VIDEOS -> it.isVideo
                    MediaFilter.PHOTOS -> !it.isVideo
                }
            }
            sortVideos(base, sortMode, ascending)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Bg,
            surface = SurfaceDark,
            primary = Color.White,
            onBackground = TextMain,
            onSurface = TextMain
        )
    ) {
        Box(Modifier.fillMaxSize().background(Bg)) {
            if (!hasPermission) {
                PermissionScreen {
                    permissionLauncher.launch(mediaPermissions())
                }
            } else {
                val renderScreenContent: @Composable (String) -> Unit = { currentScreen ->
                    when (currentScreen) {
                        "albums" -> AlbumScreen(
                            title = "ASTRA PLAYER",
                            subtitle = "${allVideos.size} items · ${albums.size} albums",
                            tiles = homeTiles,
                            isHome = true,
                            perfMode = perfMode,
                            gridMode = albumGridMode,
                            gridState = homeGridState,
                            listState = homeListState,
                            onBack = {},
                            onToggleGrid = {
                                albumGridMode = !albumGridMode
                                saveAlbumGrid(context, albumGridMode)
                            },
                            onSelectPerfMode = updatePerfMode,
                            slideMode = slideMode,
                            onSelectSlideMode = updateSlideMode,
                            onRefresh = { refreshToken++ },
                            onNewAlbum = {
                                newAlbumAddToGroupId = null
                                newAlbumThenMoveItems = null
                                showNewAlbumDialog = true
                            },
                            onNewFolder = { editor = FolderEditorRequest(null) },
                            onEditFolder = {},
                            onOpen = { tile ->
                                if (tile.groupId != null) {
                                    selectedGroupId = tile.groupId
                                    groupGridState.requestScrollToItem(0)
                                    groupListState.requestScrollToItem(0)
                                    screen = "group"
                                } else if (tile.albumId != null) {
                                    selectedAlbum = tile.albumId
                                    openedFromGroup = false
                                    gridState.requestScrollToItem(0)
                                    listState.requestScrollToItem(0)
                                    screen = "videos"
                                }
                            },
                            onLongPress = { tile -> tileMenu = tile }
                        )

                        "group" -> AlbumScreen(
                            title = currentGroup?.name ?: "Folder",
                            subtitle = "${groupTiles.size} albums",
                            tiles = groupTiles,
                            isHome = false,
                            perfMode = perfMode,
                            gridMode = albumGridMode,
                            gridState = groupGridState,
                            listState = groupListState,
                            onBack = { screen = "albums" },
                            onToggleGrid = {
                                albumGridMode = !albumGridMode
                                saveAlbumGrid(context, albumGridMode)
                            },
                            onSelectPerfMode = updatePerfMode,
                            slideMode = slideMode,
                            onSelectSlideMode = updateSlideMode,
                            onRefresh = { refreshToken++ },
                            onNewAlbum = {
                                newAlbumAddToGroupId = selectedGroupId
                                newAlbumThenMoveItems = null
                                showNewAlbumDialog = true
                            },
                            onNewFolder = {},
                            onEditFolder = { editor = FolderEditorRequest(selectedGroupId) },
                            onOpen = { tile ->
                                if (tile.albumId != null) {
                                    selectedAlbum = tile.albumId
                                    openedFromGroup = true
                                    gridState.requestScrollToItem(0)
                                    listState.requestScrollToItem(0)
                                    screen = "videos"
                                }
                            },
                            onLongPress = { tile -> tileMenu = tile }
                        )

                        "videos" -> AlbumContentScreen(
                            album = albums.firstOrNull { it.id == selectedAlbum }?.name ?: "Gallery",
                            items = sortedAlbumMedia,
                            filter = mediaFilter,
                            onFilter = {
                                mediaFilter = it
                                saveMediaFilter(context, it)
                            },
                            sortMode = sortMode,
                            ascending = ascending,
                            gridMode = gridMode,
                            onToggleGrid = {
                                gridMode = !gridMode
                                saveGridMode(context, gridMode)
                            },
                            perfMode = perfMode,
                            gridState = gridState,
                            listState = listState,
                            onBack = { screen = if (openedFromGroup && selectedGroupId != null) "group" else "albums" },
                            onSort = updateSort,
                            onMoveItems = { selected -> itemsPendingMove = selected },
                            onDeleteItems = { selected -> itemsPendingDelete = selected },
                            onOpen = { index ->
                                val item = sortedAlbumMedia.getOrNull(index)
                                if (item != null) {
                                    if (item.isVideo) {
                                        val queue = sortedAlbumMedia.filter { it.isVideo }
                                        activeVideos = queue
                                        startAt = queue.indexOfFirst { it.uri == item.uri }.coerceAtLeast(0)
                                        miniPlayerActive = false
                                        screen = "player"
                                    } else {
                                        val queue = sortedAlbumMedia.filter { !it.isVideo }
                                        activePhotos = queue
                                        photoStart = queue.indexOfFirst { it.uri == item.uri }.coerceAtLeast(0)
                                        screen = "photo"
                                    }
                                }
                            }
                        )

                        "photo" -> PhotoViewerScreen(
                            photos = activePhotos,
                            initialIndex = photoStart,
                            slideMode = slideMode,
                            onMovePhoto = { photo -> itemsPendingMove = listOf(photo) },
                            onDeletePhoto = { photo -> itemsPendingDelete = listOf(photo) },
                            onBack = { screen = "videos" }
                        )

                        "player" -> VideoPlayerScreen(
                            videos = activeVideos,
                            initialIndex = startAt,
                            player = player,
                            playbackMode = playbackMode,
                            perfMode = perfMode,
                            onModeChange = {
                                playbackMode = if (playbackMode == PlaybackMode.REPEAT) PlaybackMode.AUTO_NEXT else PlaybackMode.REPEAT
                                savePlaybackMode(context, playbackMode)
                            },
                            slideMode = slideMode,
                            onSlideModeChange = updateSlideMode,
                            onMoveVideo = { video ->
                                player.pause()
                                itemsPendingMove = listOf(video)
                            },
                            onDeleteVideo = { video ->
                                player.pause()
                                itemsPendingDelete = listOf(video)
                            },
                            onBack = leavePlayerToPlaylist
                        )
                    }
                }

                if (perfMode.animationsEnabled && screen != "player" && screen != "photo") {
                    AnimatedContent(
                        targetState = screen,
                        transitionSpec = {
                            val goingForward = screenRank(targetState) > screenRank(initialState)
                            if (goingForward) {
                                (fadeIn(tween(180)) + slideInHorizontally(tween(220)) { it / 7 }) togetherWith
                                    (fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { -it / 9 })
                            } else {
                                (fadeIn(tween(180)) + slideInHorizontally(tween(220)) { -it / 7 }) togetherWith
                                    (fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { it / 9 })
                            }
                        },
                        label = "screen_transition"
                    ) { currentScreen ->
                        renderScreenContent(currentScreen)
                    }
                } else {
                    renderScreenContent(screen)
                }
            }

            // ---- Dialog buat / edit folder ----
            val req = editor
            if (req != null && hasPermission) {
                val existing = groups.firstOrNull { it.id == req.groupId }
                val otherFolderOf = remember(groups, existing?.id) {
                    val map = mutableMapOf<Long, String>()
                    groups.filter { it.id != existing?.id }.forEach { g ->
                        g.albumIds.forEach { id -> map[id] = g.name }
                    }
                    map.toMap()
                }
                FolderEditorDialog(
                    title = if (existing == null) "New folder" else "Edit folder",
                    initialName = existing?.name ?: "",
                    albums = albums,
                    initialSelected = existing?.albumIds?.toSet() ?: req.preselect,
                    otherFolderOf = otherFolderOf,
                    onDismiss = { editor = null },
                    onConfirm = { rawName, selectedIds ->
                        val cleaned = rawName.trim().ifEmpty { "New folder" }
                        val updated = if (existing == null) {
                            groups.map { g -> g.copy(albumIds = g.albumIds.filter { it !in selectedIds }) } +
                                AlbumGroup(System.currentTimeMillis(), cleaned, selectedIds.toList())
                        } else {
                            groups.map { g ->
                                if (g.id == existing.id) g.copy(name = cleaned, albumIds = selectedIds.toList())
                                else g.copy(albumIds = g.albumIds.filter { it !in selectedIds })
                            }
                        }
                        updateGroups(updated)
                        editor = null
                    },
                    onDelete = if (existing != null) {
                        {
                            updateGroups(groups.filter { it.id != existing.id })
                            editor = null
                            if (selectedGroupId == existing.id) {
                                selectedGroupId = null
                                screen = "albums"
                            }
                        }
                    } else null
                )
            }

            // ---- Menu tekan lama pada album / folder ----
            val menuTile = tileMenu
            if (menuTile != null && hasPermission) {
                AlertDialog(
                    onDismissRequest = { tileMenu = null },
                    containerColor = SurfaceDark,
                    title = { Text(menuTile.title, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    text = {
                        Column {
                            if (menuTile.groupId != null) {
                                TextButton(onClick = {
                                    editor = FolderEditorRequest(menuTile.groupId)
                                    tileMenu = null
                                }) { Text("Edit folder") }
                            } else if (menuTile.albumId != null) {
                                val albumId: Long = menuTile.albumId!!
                                val inFolder = groups.firstOrNull { albumId in it.albumIds }
                                if (inFolder != null) {
                                    TextButton(onClick = {
                                        updateGroups(
                                            groups.map { g ->
                                                if (g.id == inFolder.id) g.copy(albumIds = g.albumIds.filter { it != albumId }) else g
                                            }
                                        )
                                        tileMenu = null
                                    }) { Text("Keluarkan dari folder \"${inFolder.name}\"") }
                                }
                                groups.filter { it.id != inFolder?.id }.forEach { g ->
                                    TextButton(onClick = {
                                        updateGroups(
                                            groups.map { x ->
                                                if (x.id == g.id) x.copy(albumIds = x.albumIds.filter { it != albumId } + albumId)
                                                else x.copy(albumIds = x.albumIds.filter { it != albumId })
                                            }
                                        )
                                        tileMenu = null
                                    }) { Text("Masuk ke \"${g.name}\"") }
                                }
                                TextButton(onClick = {
                                    editor = FolderEditorRequest(null, setOf(albumId))
                                    tileMenu = null
                                }) { Text("Folder baru dengan album ni") }
                                val matchedAlbum = albums.firstOrNull { it.id == albumId }
                                if (matchedAlbum != null && matchedAlbum.isCustomEmpty && matchedAlbum.folderPath.isNotBlank()) {
                                    TextButton(onClick = {
                                        val deleted = deleteEmptyAlbumFolder(context, matchedAlbum.folderPath)
                                        if (deleted) {
                                            updateGroups(groups.map { g -> g.copy(albumIds = g.albumIds.filter { it != albumId }) })
                                            Toast.makeText(context, "Deleted empty album \"${matchedAlbum.name}\"", Toast.LENGTH_SHORT).show()
                                            refreshToken++
                                        } else {
                                            Toast.makeText(context, "Folder not empty or could not be deleted", Toast.LENGTH_SHORT).show()
                                        }
                                        tileMenu = null
                                    }) { Text("Delete empty album", color = Color(0xFFFF6B6B)) }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { tileMenu = null }) { Text("Close") }
                    }
                )
            }

            // ---- Dialog buat album baru (folder asli di File Explorer) ----
            if (showNewAlbumDialog && hasPermission) {
                NewAlbumDialog(
                    hasAllAccess = hasAllFilesAccess(context),
                    onOpenAllFilesAccess = { openAllFilesAccessSettings(context) },
                    onDismiss = {
                        showNewAlbumDialog = false
                        newAlbumAddToGroupId = null
                        newAlbumThenMoveItems = null
                    },
                    onCreate = { rawName, baseSubDir ->
                        val groupToAdd = newAlbumAddToGroupId
                        val moveAfter = newAlbumThenMoveItems
                        showNewAlbumDialog = false
                        newAlbumAddToGroupId = null
                        newAlbumThenMoveItems = null
                        appScope.launch {
                            val result = withContext(Dispatchers.IO) {
                                createRealAlbumFolder(context, rawName, baseSubDir)
                            }
                            result.onSuccess { created ->
                                if (groupToAdd != null) {
                                    updateGroups(
                                        groups.map { g ->
                                            if (g.id == groupToAdd) g.copy(albumIds = (g.albumIds + created.id).distinct())
                                            else g
                                        }
                                    )
                                }
                                Toast.makeText(
                                    context,
                                    "Album created: ${displayRelativeFolder(created.path)}",
                                    Toast.LENGTH_SHORT
                                ).show()
                                refreshToken++
                                if (!moveAfter.isNullOrEmpty()) {
                                    executeMove(moveAfter, File(created.path), created.name)
                                }
                            }.onFailure { err ->
                                if (!hasAllFilesAccess(context)) {
                                    showAllFilesDialog = true
                                } else {
                                    Toast.makeText(context, err.message ?: "Failed to create album", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                )
            }

            // ---- Dialog cut / pindah foto & video ke album lain ----
            val moveList = itemsPendingMove
            if (moveList != null && hasPermission) {
                val sourceAlbumIds = moveList.map { it.albumId }.toSet()
                val destinationAlbums = albums.filter { a ->
                    a.folderPath.isNotBlank() && !(sourceAlbumIds.size == 1 && a.id in sourceAlbumIds)
                }
                MoveToAlbumDialog(
                    itemCount = moveList.size,
                    albums = destinationAlbums,
                    onDismiss = { itemsPendingMove = null },
                    onCreateNewAlbum = {
                        itemsPendingMove = null
                        newAlbumAddToGroupId = null
                        newAlbumThenMoveItems = moveList
                        showNewAlbumDialog = true
                    },
                    onSelectAlbum = { target ->
                        itemsPendingMove = null
                        executeMove(moveList, File(target.folderPath), target.name)
                    }
                )
            }

            // ---- Dialog konfirmasi padam foto / video ----
            val deleteList = itemsPendingDelete
            if (deleteList != null && hasPermission) {
                AlertDialog(
                    onDismissRequest = { itemsPendingDelete = null },
                    containerColor = SurfaceDark,
                    title = {
                        Text(
                            if (deleteList.size == 1) "Delete item?" else "Delete ${deleteList.size} items?",
                            color = TextMain
                        )
                    },
                    text = {
                        Text(
                            if (deleteList.size == 1) {
                                "\"${deleteList.first().name}\" will be permanently deleted from your device."
                            } else {
                                "${deleteList.size} selected items will be permanently deleted from your device."
                            },
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            itemsPendingDelete = null
                            executeDelete(deleteList)
                        }) {
                            Text("Delete", color = Color(0xFFFF6B6B))
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { itemsPendingDelete = null }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            // ---- Dialog minta All Files Access ----
            if (showAllFilesDialog) {
                AlertDialog(
                    onDismissRequest = { showAllFilesDialog = false },
                    containerColor = SurfaceDark,
                    title = { Text("Allow All files access", color = TextMain) },
                    text = {
                        Text(
                            "To create real album folders, cut/move photos & videos between folders, and delete files directly without system popups, please allow All files access for Astra Player.",
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showAllFilesDialog = false
                            openAllFilesAccessSettings(context)
                        }) {
                            Text("Open settings")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showAllFilesDialog = false }) {
                            Text("Not now")
                        }
                    }
                )
            }

            val showMini = hasPermission && screen != "player" && miniPlayerActive
            if (perfMode.animationsEnabled) {
                AnimatedVisibility(
                    visible = showMini,
                    enter = fadeIn(tween(180)) + scaleIn(
                        initialScale = 0.88f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)
                    ) + slideInVertically(tween(200)) { it / 3 },
                    exit = fadeOut(tween(140)) + scaleOut(targetScale = 0.9f, animationSpec = tween(140)) + slideOutVertically(tween(160)) { it / 3 },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 14.dp, bottom = 76.dp)
                ) {
                    MiniPlayerOverlay(
                        player = player,
                        onExpand = {
                            val currentIdx = player.currentMediaItemIndex.coerceIn(0, (activeVideos.size - 1).coerceAtLeast(0))
                            startAt = currentIdx
                            miniPlayerActive = false
                            screen = "player"
                        },
                        onClose = closeMiniPlayer
                    )
                }
            } else if (showMini) {
                MiniPlayerOverlay(
                    player = player,
                    onExpand = {
                        val currentIdx = player.currentMediaItemIndex.coerceIn(0, (activeVideos.size - 1).coerceAtLeast(0))
                        startAt = currentIdx
                        miniPlayerActive = false
                        screen = "player"
                    },
                    onClose = closeMiniPlayer,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .navigationBarsPadding()
                        .padding(end = 14.dp, bottom = 76.dp)
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerOverlay(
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

@Composable
private fun PermissionScreen(onGrant: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("ASTRA PLAYER", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text("Allow photo & video access to show your phone albums.", color = TextMuted)
        Spacer(Modifier.height(20.dp))
        Button(onClick = onGrant) { Text("Allow access") }
    }
}

@Composable
private fun ActionPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(SurfaceDark)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = TextMain, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = TextMain, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun TileThumb(tile: AlbumTileData, perfMode: PerformanceMode, modifier: Modifier) {
    Box(modifier) {
        val cover = tile.cover
        if (cover != null) {
            MediaThumbnail(
                uri = cover,
                isVideo = tile.coverIsVideo,
                perfMode = perfMode,
                modifier = Modifier.fillMaxSize(),
                square = true
            )
        } else {
            Box(
                Modifier.fillMaxSize().background(ThumbPlaceholder),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Folder, contentDescription = null, tint = TextMuted, modifier = Modifier.size(30.dp))
            }
        }
        if (tile.groupId != null) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xAA000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Folder, contentDescription = "Folder", tint = TextMain, modifier = Modifier.size(14.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumGridTile(
    tile: AlbumTileData,
    perfMode: PerformanceMode,
    onOpen: () -> Unit,
    onLongPress: () -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
    ) {
        TileThumb(
            tile = tile,
            perfMode = perfMode,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.height(6.dp))
        Text(
            tile.title,
            color = TextMain,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(tile.subtitle, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumListRow(
    tile: AlbumTileData,
    perfMode: PerformanceMode,
    onOpen: () -> Unit,
    onLongPress: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceDark)
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TileThumb(
            tile = tile,
            perfMode = perfMode,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(tile.title, color = TextMain, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(tile.subtitle, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("›", color = TextMuted, fontSize = 28.sp)
    }
}

/**
 * Skrin senarai album. Dipakai untuk home (isHome = true) dan untuk dalam folder (isHome = false).
 */
@Composable
private fun AlbumScreen(
    title: String,
    subtitle: String,
    tiles: List<AlbumTileData>,
    isHome: Boolean,
    perfMode: PerformanceMode,
    gridMode: Boolean,
    gridState: LazyGridState,
    listState: LazyListState,
    onBack: () -> Unit,
    onToggleGrid: () -> Unit,
    onSelectPerfMode: (PerformanceMode) -> Unit,
    slideMode: SlideMode,
    onSelectSlideMode: (SlideMode) -> Unit,
    onRefresh: () -> Unit,
    onNewAlbum: () -> Unit,
    onNewFolder: () -> Unit,
    onEditFolder: () -> Unit,
    onOpen: (AlbumTileData) -> Unit,
    onLongPress: (AlbumTileData) -> Unit
) {
    var settingsMenuOpen by remember { mutableStateOf(false) }
    var updateOpen by remember { mutableStateOf(false) }
    val appContext = LocalContext.current
    val installedVersion = remember { currentVersionName(appContext) }

    LaunchedEffect(isHome) {
        if (isHome && !UpdateSession.autoChecked) {
            UpdateSession.autoChecked = true
            val found = try {
                fetchLatestRelease()?.takeIf { isNewerVersion(it.versionName, installedVersion) }
            } catch (_: Exception) {
                null
            }
            if (found != null) updateOpen = true
        }
    }

    if (updateOpen) UpdateDialog(onDismiss = { updateOpen = false })

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 18.dp)) {
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isHome) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextMain)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = TextMain,
                    fontWeight = FontWeight.Bold,
                    fontSize = 21.sp,
                    letterSpacing = if (isHome) 1.sp else 0.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(subtitle, color = TextMuted, fontSize = 12.sp)
            }
            if (isHome) {
                Box {
                    IconButton(onClick = { settingsMenuOpen = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings", tint = TextMain)
                    }
                    DropdownMenu(
                        expanded = settingsMenuOpen,
                        onDismissRequest = { settingsMenuOpen = false },
                        containerColor = SurfaceDark
                    ) {
                        Text(
                            "Performance",
                            color = TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                        PerformanceMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(mode.label, color = TextMain, fontSize = 14.sp) },
                                trailingIcon = {
                                    if (perfMode == mode) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = TextMain)
                                    }
                                },
                                onClick = {
                                    onSelectPerfMode(mode)
                                    settingsMenuOpen = false
                                }
                            )
                        }
                        Text(
                            "Slide direction (video & photo)",
                            color = TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 6.dp)
                        )
                        listOf(
                            SlideMode.VERTICAL to "Ke bawah / atas",
                            SlideMode.HORIZONTAL to "Ketepi (kiri / kanan)"
                        ).forEach { (mode, label) ->
                            DropdownMenuItem(
                                text = { Text(label, color = TextMain, fontSize = 14.sp) },
                                trailingIcon = {
                                    if (slideMode == mode) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = TextMain)
                                    }
                                },
                                onClick = {
                                    onSelectSlideMode(mode)
                                    settingsMenuOpen = false
                                }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (hasAllFilesAccess(appContext)) "All files access: Allowed" else "Allow All files access",
                                    color = TextMain,
                                    fontSize = 14.sp
                                )
                            },
                            onClick = {
                                settingsMenuOpen = false
                                openAllFilesAccessSettings(appContext)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("App updates (v$installedVersion)", color = TextMain, fontSize = 14.sp) },
                            onClick = {
                                settingsMenuOpen = false
                                updateOpen = true
                            }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ActionPill(
                icon = if (gridMode) Icons.Default.ViewList else Icons.Default.GridView,
                label = if (gridMode) "List" else "Grid",
                onClick = onToggleGrid
            )
            ActionPill(Icons.Default.PhotoAlbum, "New album", onNewAlbum)
            if (isHome) {
                ActionPill(Icons.Default.CreateNewFolder, "New folder", onNewFolder)
                ActionPill(Icons.Default.Refresh, "Refresh", onRefresh)
            } else {
                ActionPill(Icons.Default.Edit, "Edit folder", onEditFolder)
            }
        }
        Spacer(Modifier.height(14.dp))

        if (tiles.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(if (isHome) "No videos found." else "Folder ni kosong. Tekan Edit folder untuk tambah album.", color = TextMuted)
            }
        } else if (gridMode) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                gridItems(tiles, key = { it.key }) { tile ->
                    AlbumGridTile(
                        tile = tile,
                        perfMode = perfMode,
                        onOpen = { onOpen(tile) },
                        onLongPress = { onLongPress(tile) }
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(9.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(tiles, key = { it.key }) { tile ->
                    AlbumListRow(
                        tile = tile,
                        perfMode = perfMode,
                        onOpen = { onOpen(tile) },
                        onLongPress = { onLongPress(tile) }
                    )
                }
            }
        }
    }
}

/**
 * Dialog untuk buat / edit folder (kumpulan album).
 * otherFolderOf: albumId -> nama folder lain yang dah ada album tu (kalau dipilih, album akan dipindahkan).
 */
@Composable
private fun FolderEditorDialog(
    title: String,
    initialName: String,
    albums: List<AlbumEntry>,
    initialSelected: Set<Long>,
    otherFolderOf: Map<Long, String>,
    onDismiss: () -> Unit,
    onConfirm: (String, Set<Long>) -> Unit,
    onDelete: (() -> Unit)?
) {
    var name by remember { mutableStateOf(initialName) }
    var selected by remember { mutableStateOf(initialSelected) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text(title, color = TextMain) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Nama folder") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("Pilih album (${selected.size})", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(albums, key = { it.id }) { album ->
                        val toggle = {
                            selected = if (album.id in selected) selected - album.id else selected + album.id
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable { toggle() }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = album.id in selected, onCheckedChange = { toggle() })
                            Column(Modifier.weight(1f)) {
                                Text(album.name, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val other = otherFolderOf[album.id]
                                Text(
                                    if (other != null) "${album.count} items · dalam folder \"$other\"" else "${album.count} items",
                                    color = TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, selected) }) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) { Text("Delete", color = Color(0xFFFF6B6B)) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun NewAlbumDialog(
    hasAllAccess: Boolean,
    onOpenAllFilesAccess: () -> Unit,
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    val locations = remember {
        listOf(
            "Pictures" to Environment.DIRECTORY_PICTURES,
            "DCIM" to Environment.DIRECTORY_DCIM,
            "Movies" to Environment.DIRECTORY_MOVIES
        )
    }
    var selectedLocation by remember { mutableIntStateOf(0) }
    val previewName = sanitizeFolderName(name).ifEmpty { "AlbumName" }
    val previewLocation = locations[selectedLocation].first

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = { Text("New album", color = TextMain) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Nama album") },
                    placeholder = { Text("Contoh: Holiday 2026") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("Lokasi folder sebenar", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    locations.forEachIndexed { idx, (label, _) ->
                        FilterPill(label = label, selected = selectedLocation == idx) {
                            selectedLocation = idx
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Path: $previewLocation/$previewName",
                    color = TextMuted,
                    fontSize = 12.sp
                )
                if (!hasAllAccess) {
                    Spacer(Modifier.height(10.dp))
                    TextButton(
                        onClick = onOpenAllFilesAccess,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text("Allow All files access for full folder support", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = sanitizeFolderName(name).isNotEmpty(),
                onClick = { onCreate(name, locations[selectedLocation].second) }
            ) {
                Text("Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun MoveToAlbumDialog(
    itemCount: Int,
    albums: List<AlbumEntry>,
    onDismiss: () -> Unit,
    onCreateNewAlbum: () -> Unit,
    onSelectAlbum: (AlbumEntry) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Text(
                if (itemCount == 1) "Move to album" else "Move $itemCount items to album",
                color = TextMain
            )
        },
        text = {
            Column {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF2B2B2B))
                        .clickable { onCreateNewAlbum() }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = TextMain, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Create new album", color = TextMain, fontWeight = FontWeight.Medium)
                }
                Spacer(Modifier.height(10.dp))
                if (albums.isEmpty()) {
                    Text(
                        "No other albums yet. Tap Create new album above.",
                        color = TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        items(albums, key = { it.id }) { album ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectAlbum(album) }
                                    .padding(horizontal = 6.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Folder,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        album.name,
                                        color = TextMain,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        fontSize = 15.sp
                                    )
                                    val rel = displayRelativeFolder(album.folderPath)
                                    Text(
                                        if (rel.isNotBlank()) "${album.count} items · $rel" else "${album.count} items",
                                        color = TextMuted,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun MediaThumbnail(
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
            val loaded = withContext(Dispatchers.IO) {
                try {
                    if (Build.VERSION.SDK_INT >= 29) {
                        context.contentResolver.loadThumbnail(uri, Size(thumbW, thumbH), null)
                    } else {
                        @Suppress("DEPRECATION")
                        if (isVideo) {
                            MediaStore.Video.Thumbnails.getThumbnail(
                                context.contentResolver,
                                ContentUris.parseId(uri),
                                MediaStore.Video.Thumbnails.MINI_KIND,
                                null
                            )
                        } else {
                            MediaStore.Images.Thumbnails.getThumbnail(
                                context.contentResolver,
                                ContentUris.parseId(uri),
                                MediaStore.Images.Thumbnails.MINI_KIND,
                                null
                            )
                        }
                    }
                } catch (_: Exception) {
                    null
                }
            }
            if (loaded != null) {
                ThumbnailCache.cache.put(cacheKey, loaded)
                bitmap = loaded
            }
        }
    }

    Box(
        modifier.background(ThumbPlaceholder),
        contentAlignment = Alignment.Center
    ) {
        val currentBitmap = bitmap
        if (currentBitmap != null) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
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

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) TextMain else SurfaceDark)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Text(
            label,
            color = if (selected) Bg else TextMain,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumContentScreen(
    album: String,
    items: List<VideoEntry>,
    filter: MediaFilter,
    onFilter: (MediaFilter) -> Unit,
    sortMode: SortMode,
    ascending: Boolean,
    gridMode: Boolean,
    onToggleGrid: () -> Unit,
    perfMode: PerformanceMode,
    gridState: LazyGridState,
    listState: LazyListState,
    onBack: () -> Unit,
    onSort: (SortMode) -> Unit,
    onMoveItems: (List<VideoEntry>) -> Unit,
    onDeleteItems: (List<VideoEntry>) -> Unit,
    onOpen: (Int) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var selectedUris by remember { mutableStateOf<Set<Uri>>(emptySet()) }
    val validSelected = remember(items, selectedUris) {
        val currentSet = items.map { it.uri }.toSet()
        selectedUris.filter { it in currentSet }.toSet()
    }
    val selectionMode = validSelected.isNotEmpty()
    val selectedEntries = remember(items, validSelected) {
        items.filter { it.uri in validSelected }
    }

    BackHandler(enabled = selectionMode) {
        selectedUris = emptySet()
    }

    val toggleSelect: (Uri) -> Unit = { uri ->
        selectedUris = if (uri in selectedUris) selectedUris - uri else selectedUris + uri
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(14.dp))
        if (selectionMode) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { selectedUris = emptySet() }) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel selection", tint = TextMain)
                }
                Text(
                    "${selectedEntries.size} selected",
                    color = TextMain,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = {
                    selectedUris = if (selectedEntries.size == items.size) emptySet()
                    else items.map { it.uri }.toSet()
                }) {
                    Icon(Icons.Default.SelectAll, contentDescription = "Select all", tint = TextMain)
                }
                IconButton(onClick = {
                    val toMove = selectedEntries
                    selectedUris = emptySet()
                    onMoveItems(toMove)
                }) {
                    Icon(Icons.Default.DriveFileMove, contentDescription = "Move to album", tint = TextMain)
                }
                IconButton(onClick = {
                    val toDelete = selectedEntries
                    selectedUris = emptySet()
                    onDeleteItems(toDelete)
                }) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFFF6B6B))
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextMain)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        album,
                        color = TextMain,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("${items.size} items", color = TextMuted, fontSize = 12.sp)
                }
                IconButton(onClick = onToggleGrid) {
                    Icon(
                        imageVector = if (gridMode) Icons.Default.ViewList else Icons.Default.GridView,
                        contentDescription = if (gridMode) "List view" else "Grid view",
                        tint = TextMain
                    )
                }
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Default.Sort, contentDescription = "Sort", tint = TextMain)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Name ${if (sortMode == SortMode.NAME) directionLabel(ascending) else ""}") },
                            onClick = { onSort(SortMode.NAME); menuOpen = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Date ${if (sortMode == SortMode.DATE) directionLabel(ascending) else ""}") },
                            onClick = { onSort(SortMode.DATE); menuOpen = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Size ${if (sortMode == SortMode.SIZE) directionLabel(ascending) else ""}") },
                            onClick = { onSort(SortMode.SIZE); menuOpen = false }
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterPill("All", filter == MediaFilter.ALL) { onFilter(MediaFilter.ALL) }
            FilterPill("Videos", filter == MediaFilter.VIDEOS) { onFilter(MediaFilter.VIDEOS) }
            FilterPill("Photos", filter == MediaFilter.PHOTOS) { onFilter(MediaFilter.PHOTOS) }
        }
        Spacer(Modifier.height(10.dp))

        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Nothing here.", color = TextMuted)
            }
        } else if (gridMode) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                gridItemsIndexed(items, key = { _, item -> item.uri.toString() }) { index, item ->
                    val isSelected = item.uri in validSelected
                    Box(
                        Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .then(
                                if (isSelected) Modifier.border(2.dp, Color.White, RoundedCornerShape(4.dp))
                                else Modifier
                            )
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) toggleSelect(item.uri) else onOpen(index)
                                },
                                onLongClick = { toggleSelect(item.uri) }
                            )
                    ) {
                        MediaThumbnail(
                            uri = item.uri,
                            isVideo = item.isVideo,
                            perfMode = perfMode,
                            modifier = Modifier.fillMaxSize(),
                            square = true
                        )
                        if (isSelected) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .background(Color(0x55000000))
                            )
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Selected",
                                tint = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(5.dp)
                                    .size(20.dp)
                            )
                        }
                        if (item.isVideo) {
                            Row(
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                                    .background(Color(0x99000000), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = TextMain,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(formatDuration(item.duration), color = TextMain, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                itemsIndexed(items, key = { _, item -> item.uri.toString() }) { index, item ->
                    val isSelected = item.uri in validSelected
                    var rowMenuOpen by remember { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) Color(0xFF2D2D2D) else SurfaceDark)
                            .then(
                                if (isSelected) Modifier.border(1.dp, Color.White, RoundedCornerShape(12.dp))
                                else Modifier
                            )
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) toggleSelect(item.uri) else onOpen(index)
                                },
                                onLongClick = { toggleSelect(item.uri) }
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MediaThumbnail(
                            uri = item.uri,
                            isVideo = item.isVideo,
                            perfMode = perfMode,
                            modifier = Modifier.width(116.dp).height(68.dp).clip(RoundedCornerShape(8.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                item.name,
                                color = TextMain,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (item.isVideo) formatDuration(item.duration) else "Photo · ${formatBytes(item.size)}",
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Selected",
                                tint = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp).size(22.dp)
                            )
                        } else {
                            Box {
                                IconButton(onClick = { rowMenuOpen = true }) {
                                    Icon(
                                        Icons.Default.MoreVert,
                                        contentDescription = "Options",
                                        tint = TextMuted
                                    )
                                }
                                DropdownMenu(
                                    expanded = rowMenuOpen,
                                    onDismissRequest = { rowMenuOpen = false },
                                    containerColor = SurfaceDark
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Move to album", color = TextMain) },
                                        leadingIcon = { Icon(Icons.Default.DriveFileMove, contentDescription = null, tint = TextMain) },
                                        onClick = {
                                            rowMenuOpen = false
                                            onMoveItems(listOf(item))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = Color(0xFFFF6B6B)) },
                                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFF6B6B)) },
                                        onClick = {
                                            rowMenuOpen = false
                                            onDeleteItems(listOf(item))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Select", color = TextMain) },
                                        leadingIcon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = TextMain) },
                                        onClick = {
                                            rowMenuOpen = false
                                            toggleSelect(item.uri)
                                        }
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

private fun fitSize(maxW: Dp, maxH: Dp, aspect: Float, sideways: Boolean): Pair<Dp, Dp> {
    // Kalau rotate 90/270, ruang yang ada ditukar (lebar <-> tinggi)
    val availW = if (sideways) maxH else maxW
    val availH = if (sideways) maxW else maxH
    if (aspect <= 0f) return availW to availH
    return if (availW.value / availH.value > aspect) {
        (availH * aspect) to availH
    } else {
        availW to (availW / aspect)
    }
}

private fun loadPreviewBitmap(context: Context, uri: Uri, isVideo: Boolean): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= 29) {
            context.contentResolver.loadThumbnail(uri, Size(720, 1280), null)
        } else {
            @Suppress("DEPRECATION")
            if (isVideo) {
                MediaStore.Video.Thumbnails.getThumbnail(
                    context.contentResolver, ContentUris.parseId(uri), MediaStore.Video.Thumbnails.MINI_KIND, null
                )
            } else {
                MediaStore.Images.Thumbnails.getThumbnail(
                    context.contentResolver, ContentUris.parseId(uri), MediaStore.Images.Thumbnails.MINI_KIND, null
                )
            }
        }
    } catch (_: Throwable) {
        null
    }
}

/** Gambar pratonton (thumbnail besar) supaya page seterusnya tak kosong / hitam masa slide. */
@Composable
private fun rememberPreviewBitmap(uri: Uri, isVideo: Boolean): Bitmap? {
    val context = LocalContext.current
    val key = remember(uri) { "${uri}_preview" }
    var bmp by remember(key) { mutableStateOf(ThumbnailCache.cache.get(key)) }
    LaunchedEffect(key) {
        if (bmp == null) {
            val loaded = withContext(Dispatchers.IO) { loadPreviewBitmap(context, uri, isVideo) }
            if (loaded != null) {
                ThumbnailCache.cache.put(key, loaded)
                bmp = loaded
            }
        }
    }
    return bmp
}

@Composable
private fun PagePreview(uri: Uri, isVideo: Boolean, rotation: Float, maxW: Dp, maxH: Dp) {
    val bmp = rememberPreviewBitmap(uri, isVideo)
    if (bmp != null) {
        val rotDeg = ((rotation.toInt() % 360) + 360) % 360
        val aspect = bmp.width.toFloat() / bmp.height.toFloat()
        val (w, h) = fitSize(maxW, maxH, aspect, rotDeg == 90 || rotDeg == 270)
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        Image(
            bitmap = imageBitmap,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.requiredSize(w, h).graphicsLayer { rotationZ = rotation }
        )
    }
}

/** Pager yang boleh tukar arah: vertical (ke bawah/atas) atau horizontal (ketepi). */
@Composable
private fun SlidePager(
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

private fun decodePhoto(context: Context, uri: Uri, maxDim: Int): Bitmap? {
    return try {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null

        var sample = 1
        while (longest / sample > maxDim) sample *= 2

        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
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
        Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
    } catch (_: Throwable) {
        null
    }
}

@Composable
private fun ZoomablePhoto(
    uri: Uri,
    onTap: () -> Unit,
    onZoomChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, uri) {
        value = withContext(Dispatchers.IO) { decodePhoto(context, uri, 2048) }
    }
    val preview = rememberPreviewBitmap(uri, false)
    var scale by remember(uri) { mutableFloatStateOf(1f) }
    var offset by remember(uri) { mutableStateOf(Offset.Zero) }

    LaunchedEffect(scale > 1f) { onZoomChanged(scale > 1f) }

    Box(
        Modifier
            .fillMaxSize()
            // Tap / double tap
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
            // Pinch zoom + pan (cuma consume bila zoom / 2 jari, supaya swipe antara gambar masih jalan)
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
        val bmp = bitmap ?: preview
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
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
private fun PhotoViewerScreen(
    photos: List<VideoEntry>,
    initialIndex: Int,
    slideMode: SlideMode,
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
                    onTap = { barsVisible = !barsVisible },
                    onZoomChanged = { z -> if (page == pagerState.currentPage) zoomed = z }
                )
            }
        }

        if (barsVisible && current != null) {
            Row(
                Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .background(Color(0x99000000))
                    .statusBarsPadding()
                    .padding(top = 12.dp, start = 8.dp, end = 16.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextMain)
                }
                Text(
                    text = current.name,
                    color = TextMain,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                )
                Text(
                    text = "${(pagerState.currentPage + 1).coerceAtMost(photos.size)} / ${photos.size}",
                    color = TextMuted,
                    fontSize = 13.sp
                )
                IconButton(onClick = { onMovePhoto(current) }) {
                    Icon(
                        Icons.Default.DriveFileMove,
                        contentDescription = "Move photo to album",
                        tint = TextMain
                    )
                }
                IconButton(onClick = { onDeletePhoto(current) }) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete photo",
                        tint = Color(0xFFFF6B6B)
                    )
                }
            }
        }
    }
}

private fun resolveDurationMs(player: ExoPlayer, fallbackDurationMs: Long): Long {
    val playerDur = player.duration
    return when {
        playerDur != C.TIME_UNSET && playerDur > 0L -> playerDur
        fallbackDurationMs > 0L -> fallbackDurationMs
        else -> 0L
    }
}

@Composable
private fun VideoPlayerScreen(
    videos: List<VideoEntry>,
    initialIndex: Int,
    player: ExoPlayer,
    playbackMode: PlaybackMode,
    perfMode: PerformanceMode,
    onModeChange: () -> Unit,
    slideMode: SlideMode,
    onSlideModeChange: (SlideMode) -> Unit,
    onMoveVideo: (VideoEntry) -> Unit,
    onDeleteVideo: (VideoEntry) -> Unit,
    onBack: () -> Unit
) {
    val vertical = slideMode == SlideMode.VERTICAL
    val safeInitial = initialIndex.coerceIn(0, (videos.size - 1).coerceAtLeast(0))
    val pagerState = rememberPagerState(initialPage = safeInitial) { videos.size }
    val coroutineScope = rememberCoroutineScope()
    val activeVideo = videos.getOrNull(pagerState.currentPage)

    var controlsVisible by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(player.isPlaying) }
    var currentPos by remember { mutableLongStateOf(0L) }
    var duration by remember { mutableLongStateOf(activeVideo?.duration?.coerceAtLeast(0L) ?: 0L) }
    var touchTick by remember { mutableIntStateOf(0) }
    val rotations = remember { mutableStateMapOf<Uri, Float>() }
    val activeRotation = activeVideo?.let { rotations[it.uri] ?: 0f } ?: 0f
    var videoSize by remember { mutableStateOf(player.videoSize) }
    // index video yang frame pertamanya dah dirender (supaya tak nampak frame lama / hitam masa slide)
    var readyIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(videos) {
        if (videos.isEmpty()) return@LaunchedEffect
        val alreadyLoadedSameQueue = player.mediaItemCount == videos.size &&
            videos.indices.all { idx -> player.getMediaItemAt(idx).localConfiguration?.uri == videos[idx].uri }
        if (!alreadyLoadedSameQueue) {
            player.setMediaItems(videos.map { MediaItem.fromUri(it.uri) }, safeInitial, 0L)
            player.prepare()
        } else if (player.currentMediaItemIndex == safeInitial && player.playbackState == Player.STATE_READY) {
            readyIndex = safeInitial
        }
        player.playWhenReady = true
        player.play()
    }

    LaunchedEffect(playbackMode) {
        player.repeatMode = if (playbackMode == PlaybackMode.REPEAT) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
    }

    DisposableEffect(player, playbackMode, activeVideo?.duration) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                videoSize = size
            }

            override fun onRenderedFirstFrame() {
                readyIndex = player.currentMediaItemIndex
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                currentPos = 0L
                val fallback = videos.getOrNull(player.currentMediaItemIndex)?.duration ?: activeVideo?.duration ?: 0L
                duration = resolveDurationMs(player, fallback)
                if (playbackMode == PlaybackMode.AUTO_NEXT && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                    val next = player.currentMediaItemIndex
                    if (next in videos.indices && next != pagerState.currentPage) {
                        coroutineScope.launch { pagerState.animateScrollToPage(next) }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val fallback = videos.getOrNull(player.currentMediaItemIndex)?.duration ?: activeVideo?.duration ?: 0L
                duration = resolveDurationMs(player, fallback)
                isPlaying = player.isPlaying
                if (playbackState == Player.STATE_ENDED && playbackMode == PlaybackMode.AUTO_NEXT) {
                    val nextIndex = (pagerState.currentPage + 1).takeIf { it < videos.size }
                    if (nextIndex != null) {
                        coroutineScope.launch { pagerState.animateScrollToPage(nextIndex) }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val targetPage = pagerState.currentPage
                val pos = player.currentPosition.coerceAtLeast(0L)
                if (targetPage in videos.indices) {
                    player.seekTo(targetPage, pos)
                    player.prepare()
                    player.playWhenReady = true
                    player.play()
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(pagerState.currentPage) {
        controlsVisible = false
        settingsOpen = false
    }

    // Tukar video HANYA bila slide dah settle, supaya video lama tak "lompat" tengah-tengah slide.
    val settledPage = pagerState.settledPage
    LaunchedEffect(settledPage, videos) {
        val targetVideo = videos.getOrNull(settledPage)
        currentPos = 0L
        duration = targetVideo?.duration?.coerceAtLeast(0L) ?: 0L
        if (targetVideo != null && player.mediaItemCount == videos.size) {
            if (player.currentMediaItemIndex != settledPage) {
                player.seekTo(settledPage, 0L)
            }
            if (player.playbackState == Player.STATE_IDLE) {
                player.prepare()
            }
            player.playWhenReady = true
            player.play()
        }
    }

    // Jaga-jaga kalau event frame pertama tak sampai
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

    LaunchedEffect(player, controlsVisible, activeVideo?.duration) {
        while (controlsVisible) {
            currentPos = player.currentPosition.coerceAtLeast(0L)
            duration = resolveDurationMs(player, activeVideo?.duration ?: 0L)
            isPlaying = player.isPlaying
            delay(250)
        }
    }

    Box(
        Modifier.fillMaxSize()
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
        // Lapisan video sebenar (di bawah pager). Ia ikut gerakan pager supaya nampak macam slide.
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
                            alpha = if (readyIndex == pagerState.settledPage) 1f else 0f
                        },
                    factory = { ctx ->
                        TextureView(ctx).also { tv -> player.setVideoTextureView(tv) }
                    },
                    onRelease = { tv -> player.clearVideoTextureView(tv) }
                )
            }
        }

        // Pager di atas: page yang tengah main transparent (nampak video di bawah),
        // page lain tunjuk thumbnail (tak hitam kosong).
        SlidePager(
            state = pagerState,
            vertical = vertical,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pageVideo = videos.getOrNull(page)
            val liveHere = page == pagerState.settledPage && readyIndex == page
            BoxWithConstraints(
                Modifier.fillMaxSize().then(if (liveHere) Modifier else Modifier.background(Color.Black)),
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

        val showTopBar = controlsVisible && activeVideo != null
        val topBarContent: @Composable () -> Unit = {
            if (activeVideo != null) {
                Row(
                    Modifier.fillMaxWidth()
                        .background(Color(0x99000000))
                        .statusBarsPadding()
                        .padding(top = 12.dp, start = 8.dp, end = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = TextMain)
                    }
                    Text(
                        text = activeVideo.name,
                        color = TextMain,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp)
                    )
                    IconButton(onClick = {
                        touchTick++
                        onMoveVideo(activeVideo)
                    }) {
                        Icon(Icons.Default.DriveFileMove, contentDescription = "Move video to album", tint = TextMain)
                    }
                    IconButton(onClick = {
                        touchTick++
                        onDeleteVideo(activeVideo)
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete video", tint = Color(0xFFFF6B6B))
                    }
                    Box {
                        IconButton(onClick = {
                            settingsOpen = true
                            touchTick++
                        }) {
                            Icon(Icons.Default.Settings, contentDescription = "Settings", tint = TextMain)
                        }
                        DropdownMenu(expanded = settingsOpen, onDismissRequest = { settingsOpen = false }) {
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text("Auto next", color = TextMain)
                                Switch(
                                    checked = playbackMode == PlaybackMode.AUTO_NEXT,
                                    onCheckedChange = {
                                        onModeChange()
                                        settingsOpen = false
                                    }
                                )
                            }
                            Row(
                                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Text("Slide ketepi", color = TextMain)
                                Switch(
                                    checked = slideMode == SlideMode.HORIZONTAL,
                                    onCheckedChange = { sideways ->
                                        onSlideModeChange(if (sideways) SlideMode.HORIZONTAL else SlideMode.VERTICAL)
                                        settingsOpen = false
                                    }
                                )
                            }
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

        val showBottomBar = controlsVisible && activeVideo != null
        val bottomBarContent: @Composable () -> Unit = {
            Column(
                Modifier.fillMaxWidth()
                    .background(Color(0xAA000000))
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

private fun launchFloatingWindow(context: Context, videos: List<VideoEntry>, index: Int) {
    if (!Settings.canDrawOverlays(context)) {
        Toast.makeText(context, "Allow display over other apps, then tap Float again.", Toast.LENGTH_LONG).show()
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return
    }
    val intent = Intent(context, FloatingPlayerService::class.java).apply {
        action = FloatingPlayerService.ACTION_START
        putStringArrayListExtra(
            FloatingPlayerService.EXTRA_URIS,
            ArrayList(videos.map { it.uri.toString() })
        )
        putExtra(FloatingPlayerService.EXTRA_INDEX, index)
    }
    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
    else context.startService(intent)
}

private fun queryMedia(): List<VideoEntry> {
    val resolver = AppHolder.resolver ?: return emptyList()
    val videos = try { queryVideos(resolver) } catch (_: Exception) { emptyList() }
    val images = try { queryImages(resolver) } catch (_: Exception) { emptyList() }
    return videos + images
}

private fun queryVideos(resolver: android.content.ContentResolver): List<VideoEntry> {
    val collection = if (Build.VERSION.SDK_INT >= 29) MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    else MediaStore.Video.Media.EXTERNAL_CONTENT_URI

    val projection = buildList {
        add(MediaStore.Video.Media._ID)
        add(MediaStore.Video.Media.DISPLAY_NAME)
        add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
        add(MediaStore.Video.Media.BUCKET_ID)
        add(MediaStore.Video.Media.DATE_ADDED)
        add(MediaStore.Video.Media.SIZE)
        add(MediaStore.Video.Media.DURATION)
        @Suppress("DEPRECATION")
        add(MediaStore.Video.Media.DATA)
        if (Build.VERSION.SDK_INT >= 29) add(MediaStore.Video.Media.RELATIVE_PATH)
    }.toTypedArray()
    val result = mutableListOf<VideoEntry>()
    resolver.query(collection, projection, null, null, null)?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
        val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
        val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.BUCKET_ID)
        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
        val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
        @Suppress("DEPRECATION")
        val dataCol = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
        val relCol = if (Build.VERSION.SDK_INT >= 29) cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH) else -1
        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val uri = ContentUris.withAppendedId(collection, id)
            result += VideoEntry(
                uri,
                cursor.getString(nameCol) ?: "Video",
                cursor.getString(albumCol) ?: "Other",
                cursor.getLong(bucketIdCol),
                cursor.getLong(dateCol),
                cursor.getLong(sizeCol),
                cursor.getLong(durationCol),
                true,
                if (dataCol >= 0) cursor.getString(dataCol) ?: "" else "",
                if (relCol >= 0) cursor.getString(relCol) ?: "" else ""
            )
        }
    }
    return result
}

private fun queryImages(resolver: android.content.ContentResolver): List<VideoEntry> {
    val collection = if (Build.VERSION.SDK_INT >= 29) MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    else MediaStore.Images.Media.EXTERNAL_CONTENT_URI

    val projection = buildList {
        add(MediaStore.Images.Media._ID)
        add(MediaStore.Images.Media.DISPLAY_NAME)
        add(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        add(MediaStore.Images.Media.BUCKET_ID)
        add(MediaStore.Images.Media.DATE_ADDED)
        add(MediaStore.Images.Media.SIZE)
        @Suppress("DEPRECATION")
        add(MediaStore.Images.Media.DATA)
        if (Build.VERSION.SDK_INT >= 29) add(MediaStore.Images.Media.RELATIVE_PATH)
    }.toTypedArray()
    val result = mutableListOf<VideoEntry>()
    resolver.query(collection, projection, null, null, null)?.use { cursor ->
        val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
        val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
        val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        val bucketIdCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
        val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
        val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
        @Suppress("DEPRECATION")
        val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
        val relCol = if (Build.VERSION.SDK_INT >= 29) cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH) else -1
        while (cursor.moveToNext()) {
            val id = cursor.getLong(idCol)
            val uri = ContentUris.withAppendedId(collection, id)
            result += VideoEntry(
                uri,
                cursor.getString(nameCol) ?: "Photo",
                cursor.getString(albumCol) ?: "Other",
                cursor.getLong(bucketIdCol),
                cursor.getLong(dateCol),
                cursor.getLong(sizeCol),
                0L,
                false,
                if (dataCol >= 0) cursor.getString(dataCol) ?: "" else "",
                if (relCol >= 0) cursor.getString(relCol) ?: "" else ""
            )
        }
    }
    return result
}

private object AppHolder {
    var resolver: android.content.ContentResolver? = null
}

private fun sortVideos(videos: List<VideoEntry>, mode: SortMode, ascending: Boolean): List<VideoEntry> {
    val sorted = when (mode) {
        SortMode.NAME -> videos.sortedBy { it.name.lowercase(Locale.ROOT) }
        SortMode.DATE -> videos.sortedBy { it.dateAdded }
        SortMode.SIZE -> videos.sortedBy { it.size }
    }
    return if (ascending) sorted else sorted.reversed()
}

private fun directionLabel(ascending: Boolean) = if (ascending) "↑" else "↓"
private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format(Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
    bytes >= 1_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
    else -> "${bytes / 1_000} KB"
}
private fun formatDuration(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0L)
    return "%02d:%02d".format(total / 60, total % 60)
}
