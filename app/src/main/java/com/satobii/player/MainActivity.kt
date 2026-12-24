package com.satobii.player

import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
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
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.satobii.player.data.MediaRepository
import com.satobii.player.data.PreferencesRepository
import com.satobii.player.data.sortVideos
import com.satobii.player.gallery.AlbumContentScreen
import com.satobii.player.gallery.AlbumScreen
import com.satobii.player.gallery.FolderEditorDialog
import com.satobii.player.gallery.MediaAccessLevel
import com.satobii.player.gallery.MoveToAlbumDialog
import com.satobii.player.gallery.NewAlbumDialog
import com.satobii.player.gallery.PermissionScreen
import com.satobii.player.gallery.ThumbnailCache
import com.satobii.player.gallery.createRealAlbumFolder
import com.satobii.player.gallery.deleteEmptyAlbumFolder
import com.satobii.player.gallery.deleteMediaItems
import com.satobii.player.gallery.displayRelativeFolder
import com.satobii.player.gallery.getMediaAccessLevel
import com.satobii.player.gallery.hasAllFilesAccess
import com.satobii.player.gallery.mediaPermissions
import com.satobii.player.gallery.moveMediaItemsToFolder
import com.satobii.player.gallery.openAllFilesAccessSettings
import com.satobii.player.model.AlbumEntry
import com.satobii.player.model.AlbumGroup
import com.satobii.player.model.AlbumTileData
import com.satobii.player.model.CustomAlbum
import com.satobii.player.model.FAVORITES_ALBUM_ID
import com.satobii.player.model.FolderEditorRequest
import com.satobii.player.model.MediaFilter
import com.satobii.player.model.PerformanceMode
import com.satobii.player.model.PlaybackMode
import com.satobii.player.model.SlideMode
import com.satobii.player.model.SortMode
import com.satobii.player.model.VideoEntry
import com.satobii.player.model.albumSubtitle
import com.satobii.player.model.screenRank
import com.satobii.player.player.MiniPlayerOverlay
import com.satobii.player.player.PhotoViewerScreen
import com.satobii.player.player.VideoPlayerScreen
import com.satobii.player.theme.AstraDarkColorScheme
import com.satobii.player.theme.Bg
import com.satobii.player.theme.DangerRed
import com.satobii.player.theme.SurfaceDark
import com.satobii.player.theme.TextMain
import com.satobii.player.theme.TextMuted
import com.satobii.player.ui.MediaInfoDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val darkBar = AndroidColor.rgb(16, 16, 16)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(darkBar),
            navigationBarStyle = SystemBarStyle.dark(darkBar)
        )
        setContent { AstraApp() }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        ThumbnailCache.trimMemory(level)
    }
}

@Composable
private fun AstraApp() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var accessLevel by remember { mutableStateOf(getMediaAccessLevel(context)) }
    val hasPermission = accessLevel != MediaAccessLevel.NONE

    var albums by remember { mutableStateOf<List<AlbumEntry>>(emptyList()) }
    var allVideos by remember { mutableStateOf<List<VideoEntry>>(emptyList()) }
    var selectedAlbum by remember { mutableStateOf<Long?>(null) }
    var screen by remember { mutableStateOf("albums") }
    var sortMode by remember { mutableStateOf(PreferencesRepository.loadSortMode(context)) }
    var ascending by remember { mutableStateOf(PreferencesRepository.loadSortAsc(context)) }
    var playbackMode by remember { mutableStateOf(PreferencesRepository.loadPlaybackMode(context)) }
    var playbackSpeed by remember { mutableFloatStateOf(PreferencesRepository.loadPlaybackSpeed(context)) }
    var perfMode by remember { mutableStateOf(PreferencesRepository.loadPerfMode(context)) }
    var activeVideos by remember { mutableStateOf<List<VideoEntry>>(emptyList()) }
    var startAt by remember { mutableIntStateOf(0) }
    var activePhotos by remember { mutableStateOf<List<VideoEntry>>(emptyList()) }
    var photoStart by remember { mutableIntStateOf(0) }
    var mediaFilter by remember { mutableStateOf(PreferencesRepository.loadMediaFilter(context)) }
    var gridMode by remember { mutableStateOf(PreferencesRepository.loadGridMode(context)) }
    var slideMode by remember { mutableStateOf(PreferencesRepository.loadSlideMode(context)) }
    var favorites by remember { mutableStateOf(PreferencesRepository.loadFavorites(context)) }

    val gridState = rememberLazyGridState()
    val listState = rememberLazyListState()
    var albumGridMode by remember { mutableStateOf(PreferencesRepository.loadAlbumGrid(context)) }
    val homeGridState = rememberLazyGridState()
    val homeListState = rememberLazyListState()
    val groupGridState = rememberLazyGridState()
    val groupListState = rememberLazyListState()

    var groups by remember { mutableStateOf(PreferencesRepository.loadGroups(context)) }
    var selectedGroupId by remember { mutableStateOf<Long?>(null) }
    var openedFromGroup by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf<FolderEditorRequest?>(null) }
    var tileMenu by remember { mutableStateOf<AlbumTileData?>(null) }
    var infoEntry by remember { mutableStateOf<VideoEntry?>(null) }
    var miniPlayerActive by remember { mutableStateOf(false) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var customAlbums by remember { mutableStateOf<List<CustomAlbum>>(PreferencesRepository.loadCustomAlbums(context)) }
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
        ExoPlayer.Builder(context.applicationContext).build().apply {
            repeatMode = if (playbackMode == PlaybackMode.REPEAT) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_ALL
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }

    // Re-check permissions on resume to handle live revocation or grant in Android Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val updated = getMediaAccessLevel(context)
                if (updated != accessLevel) {
                    accessLevel = updated
                    if (updated != MediaAccessLevel.NONE) {
                        refreshToken++
                    } else {
                        player.pause()
                        miniPlayerActive = false
                        allVideos = emptyList()
                        albums = emptyList()
                        screen = "albums"
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val toggleFavorite: (VideoEntry) -> Unit = { entry ->
        val key = entry.uri.toString()
        val next = if (key in favorites) favorites - key else favorites + key
        favorites = next
        PreferencesRepository.saveFavorites(context, next)
    }

    val removeUrisFromActiveQueues: (Set<Uri>) -> Unit = { removed ->
        if (removed.isNotEmpty()) {
            val removedKeys = removed.map { it.toString() }.toSet()
            val cleanedFavs = favorites - removedKeys
            if (cleanedFavs.size != favorites.size) {
                favorites = cleanedFavs
                PreferencesRepository.saveFavorites(context, cleanedFavs)
            }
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
        val pendingItems = pendingSystemDeleteItems
        pendingSystemDeleteItems = emptyList()
        if (result.resultCode == Activity.RESULT_OK && pendingItems.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val doneUris = pendingItems.map { it.uri }.toSet()
                removeUrisFromActiveQueues(doneUris)
                refreshToken++
                Toast.makeText(context, "Deleted ${doneUris.size} item(s)", Toast.LENGTH_SHORT).show()
            } else {
                // On Android 10 (API 29) RecoverableSecurityException only grants consent; retry deletion now.
                appScope.launch {
                    val res = withContext(Dispatchers.IO) {
                        deleteMediaItems(context, pendingItems)
                    }
                    if (res.deletedUris.isNotEmpty()) {
                        removeUrisFromActiveQueues(res.deletedUris)
                        Toast.makeText(context, "Deleted ${res.deletedUris.size} item(s)", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, res.errorMessage ?: "Could not delete files", Toast.LENGTH_SHORT).show()
                    }
                    refreshToken++
                }
            }
        }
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
                    val msg = if (res.failedCount > 0) {
                        "Moved ${res.movedUris.size}, failed ${res.failedCount}"
                    } else {
                        "Moved ${res.movedUris.size} item(s) to ${target.name}"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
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
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val pi = MediaStore.createDeleteRequest(context.contentResolver, res.pendingUris)
                            systemDeleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                        } else if (res.pendingIntentSender != null) {
                            systemDeleteLauncher.launch(IntentSenderRequest.Builder(res.pendingIntentSender).build())
                        } else {
                            showAllFilesDialog = true
                        }
                    } catch (e: Exception) {
                        pendingSystemDeleteItems = emptyList()
                        Toast.makeText(context, e.message ?: "Could not request delete permission", Toast.LENGTH_SHORT).show()
                    }
                } else if (res.deletedUris.isNotEmpty()) {
                    val msg = if (res.failedCount > 0) {
                        "Deleted ${res.deletedUris.size}, failed ${res.failedCount}"
                    } else {
                        "Deleted ${res.deletedUris.size} item(s)"
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                    refreshToken++
                } else if (res.failedCount > 0) {
                    if (!hasAllFilesAccess(context)) {
                        showAllFilesDialog = true
                    } else {
                        Toast.makeText(context, res.errorMessage ?: "Failed to delete files", Toast.LENGTH_LONG).show()
                    }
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
                val actuallyMoved = res.movedUris
                if (actuallyMoved.isNotEmpty() && res.skippedSameFolderCount < actuallyMoved.size) {
                    removeUrisFromActiveQueues(actuallyMoved)
                }
                if (res.pendingUris.isNotEmpty()) {
                    pendingSystemMoveTarget = targetDir
                    pendingSystemMoveItems = items.filter { it.uri in res.pendingUris }
                    try {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            val pi = MediaStore.createWriteRequest(context.contentResolver, res.pendingUris)
                            systemMoveLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                        } else if (res.pendingIntentSender != null) {
                            systemMoveLauncher.launch(IntentSenderRequest.Builder(res.pendingIntentSender).build())
                        } else {
                            showAllFilesDialog = true
                        }
                    } catch (e: Exception) {
                        pendingSystemMoveTarget = null
                        pendingSystemMoveItems = emptyList()
                        Toast.makeText(context, e.message ?: "Could not request move permission", Toast.LENGTH_SHORT).show()
                    }
                } else if (actuallyMoved.isNotEmpty()) {
                    val movedCount = (actuallyMoved.size - res.skippedSameFolderCount).coerceAtLeast(0)
                    val msg = when {
                        movedCount == 0 && res.skippedSameFolderCount > 0 -> "Already in \"$targetName\""
                        res.failedCount > 0 -> "Moved $movedCount, failed ${res.failedCount}"
                        else -> "Moved $movedCount item(s) to \"$targetName\""
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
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

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            appScope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        val json = PreferencesRepository.exportOrganizationJson(context)
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                        } != null
                    } catch (_: Exception) {
                        false
                    }
                }
                Toast.makeText(
                    context,
                    if (ok) "Backup saved" else "Failed to save backup",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            appScope.launch {
                val result = withContext(Dispatchers.IO) {
                    try {
                        val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                            ?: return@withContext Result.failure(Exception("Could not read file"))
                        PreferencesRepository.importOrganizationJson(context, json)
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                result.onSuccess { restored ->
                    groups = restored.groups
                    favorites = restored.favorites
                    refreshToken++
                    Toast.makeText(
                        context,
                        "Restored ${restored.groups.size} folder(s) & ${restored.favorites.size} favorite(s)",
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Invalid backup file", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val updatePerfMode: (PerformanceMode) -> Unit = { mode ->
        perfMode = mode
        PreferencesRepository.savePerfMode(context, mode)
    }

    val updateSlideMode: (SlideMode) -> Unit = { mode ->
        slideMode = mode
        PreferencesRepository.saveSlideMode(context, mode)
    }

    val updateSpeed: (Float) -> Unit = { speed ->
        playbackSpeed = speed
        PreferencesRepository.savePlaybackSpeed(context, speed)
    }

    val updateGroups: (List<AlbumGroup>) -> Unit = { newGroups ->
        groups = newGroups
        PreferencesRepository.saveGroups(context, newGroups)
    }

    val updateSort: (SortMode) -> Unit = { mode ->
        if (sortMode == mode) {
            ascending = !ascending
        } else {
            sortMode = mode
            ascending = mode == SortMode.NAME
        }
        PreferencesRepository.saveSortSettings(context, sortMode, ascending)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        accessLevel = getMediaAccessLevel(context)
        if (accessLevel != MediaAccessLevel.NONE) refreshToken++
    }

    // Request any missing media permissions when upgrading from older version with partial grants.
    LaunchedEffect(Unit) {
        if (accessLevel == MediaAccessLevel.PARTIAL) {
            val missing = mediaPermissions().filter {
                context.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
            }
            if (missing.isNotEmpty() && Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                permissionLauncher.launch(missing.toTypedArray())
            }
        }
    }

    LaunchedEffect(hasPermission, refreshToken) {
        if (hasPermission) {
            val resolver = context.applicationContext.contentResolver
            val result = withContext(Dispatchers.IO) { MediaRepository.queryMedia(resolver) }
            val loadedCustom = withContext(Dispatchers.IO) { PreferencesRepository.loadCustomAlbums(context) }
            allVideos = result
            customAlbums = loadedCustom
            albums = withContext(Dispatchers.Default) {
                MediaRepository.buildAlbums(result, loadedCustom)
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

    BackHandler(enabled = hasPermission && screen == "player") { leavePlayerToPlaylist() }
    BackHandler(enabled = hasPermission && screen == "photo") { screen = "videos" }
    BackHandler(enabled = hasPermission && screen == "videos") {
        screen = if (openedFromGroup && selectedGroupId != null) "group" else "albums"
    }
    BackHandler(enabled = hasPermission && screen == "group") { screen = "albums" }

    val groupedAlbumIds = remember(groups) { groups.flatMap { it.albumIds }.toSet() }
    val favoriteItems = remember(allVideos, favorites) {
        allVideos.filter { it.uri.toString() in favorites }
    }

    val homeTiles = remember(albums, groups, favoriteItems) {
        val favTile = if (favoriteItems.isNotEmpty()) {
            val cover = favoriteItems.maxByOrNull { it.dateAdded }
            listOf(
                AlbumTileData(
                    key = "virtual_favorites",
                    title = "Favorites",
                    subtitle = "${favoriteItems.size} items",
                    cover = cover?.uri,
                    coverIsVideo = cover?.isVideo ?: false,
                    albumId = FAVORITES_ALBUM_ID,
                    groupId = null,
                    isFavorites = true
                )
            )
        } else emptyList()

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
        favTile + groupTiles + albumTiles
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

    val sortedAlbumMedia by remember(allVideos, selectedAlbum, sortMode, ascending, mediaFilter, favorites) {
        derivedStateOf {
            val scopeItems = if (selectedAlbum == FAVORITES_ALBUM_ID) {
                allVideos.filter { it.uri.toString() in favorites }
            } else {
                allVideos.filter { it.albumId == selectedAlbum }
            }
            val filtered = scopeItems.filter {
                when (mediaFilter) {
                    MediaFilter.ALL -> true
                    MediaFilter.VIDEOS -> it.isVideo
                    MediaFilter.PHOTOS -> !it.isVideo
                    MediaFilter.FAVORITES -> it.uri.toString() in favorites
                }
            }
            sortVideos(filtered, sortMode, ascending)
        }
    }

    MaterialTheme(colorScheme = AstraDarkColorScheme) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Bg)
        ) {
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
                            isPartialAccess = accessLevel == MediaAccessLevel.PARTIAL,
                            onManageMediaAccess = { permissionLauncher.launch(mediaPermissions()) },
                            perfMode = perfMode,
                            gridMode = albumGridMode,
                            gridState = homeGridState,
                            listState = homeListState,
                            onBack = {},
                            onToggleGrid = {
                                albumGridMode = !albumGridMode
                                PreferencesRepository.saveAlbumGrid(context, albumGridMode)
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
                            onExportBackup = { exportBackupLauncher.launch("astra-player-backup.json") },
                            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json")) },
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
                            onLongPress = { tile ->
                                if (!tile.isFavorites) tileMenu = tile
                            }
                        )

                        "group" -> AlbumScreen(
                            title = currentGroup?.name ?: "Folder",
                            subtitle = "${groupTiles.size} albums",
                            tiles = groupTiles,
                            isHome = false,
                            isPartialAccess = false,
                            onManageMediaAccess = {},
                            perfMode = perfMode,
                            gridMode = albumGridMode,
                            gridState = groupGridState,
                            listState = groupListState,
                            onBack = { screen = "albums" },
                            onToggleGrid = {
                                albumGridMode = !albumGridMode
                                PreferencesRepository.saveAlbumGrid(context, albumGridMode)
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
                            onExportBackup = {},
                            onImportBackup = {},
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
                            album = if (selectedAlbum == FAVORITES_ALBUM_ID) "Favorites"
                            else albums.firstOrNull { it.id == selectedAlbum }?.name ?: "Gallery",
                            items = sortedAlbumMedia,
                            favorites = favorites,
                            filter = mediaFilter,
                            onFilter = {
                                mediaFilter = it
                                PreferencesRepository.saveMediaFilter(context, it)
                            },
                            sortMode = sortMode,
                            ascending = ascending,
                            gridMode = gridMode,
                            onToggleGrid = {
                                gridMode = !gridMode
                                PreferencesRepository.saveGridMode(context, gridMode)
                            },
                            perfMode = perfMode,
                            gridState = gridState,
                            listState = listState,
                            onBack = {
                                screen = if (openedFromGroup && selectedGroupId != null) "group" else "albums"
                            },
                            onSort = updateSort,
                            onToggleFavorite = toggleFavorite,
                            onShowInfo = { entry -> infoEntry = entry },
                            onMoveItems = { selected -> itemsPendingMove = selected },
                            onDeleteItems = { selected -> itemsPendingDelete = selected },
                            onOpen = { visibleList, index ->
                                val item = visibleList.getOrNull(index)
                                if (item != null) {
                                    if (item.isVideo) {
                                        val queue = visibleList.filter { it.isVideo }
                                        activeVideos = queue
                                        startAt = queue.indexOfFirst { it.uri == item.uri }.coerceAtLeast(0)
                                        miniPlayerActive = false
                                        screen = "player"
                                    } else {
                                        val queue = visibleList.filter { !it.isVideo }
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
                            perfMode = perfMode,
                            favorites = favorites,
                            onToggleFavorite = toggleFavorite,
                            onShowInfo = { entry -> infoEntry = entry },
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
                            playbackSpeed = playbackSpeed,
                            favorites = favorites,
                            onToggleFavorite = toggleFavorite,
                            onShowInfo = { entry -> infoEntry = entry },
                            onSpeedChange = updateSpeed,
                            onModeChange = {
                                playbackMode = if (playbackMode == PlaybackMode.REPEAT) PlaybackMode.AUTO_NEXT else PlaybackMode.REPEAT
                                PreferencesRepository.savePlaybackMode(context, playbackMode)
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

            // ---- Create / Edit Virtual Folder Dialog ----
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

            // ---- Long-press menu for album / folder ----
            val menuTile = tileMenu
            if (menuTile != null && hasPermission) {
                AlertDialog(
                    onDismissRequest = { tileMenu = null },
                    containerColor = SurfaceDark,
                    title = {
                        Text(menuTile.title, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    text = {
                        Column {
                            if (menuTile.groupId != null) {
                                TextButton(onClick = {
                                    editor = FolderEditorRequest(menuTile.groupId)
                                    tileMenu = null
                                }) { Text("Edit folder") }
                            } else if (menuTile.albumId != null) {
                                val albumId: Long = menuTile.albumId
                                val inFolder = groups.firstOrNull { albumId in it.albumIds }
                                if (inFolder != null) {
                                    TextButton(onClick = {
                                        updateGroups(
                                            groups.map { g ->
                                                if (g.id == inFolder.id) g.copy(albumIds = g.albumIds.filter { it != albumId }) else g
                                            }
                                        )
                                        tileMenu = null
                                    }) { Text("Remove from \"${inFolder.name}\"") }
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
                                    }) { Text("Move to folder \"${g.name}\"") }
                                }
                                TextButton(onClick = {
                                    editor = FolderEditorRequest(null, setOf(albumId))
                                    tileMenu = null
                                }) { Text("New folder with this album") }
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
                                    }) { Text("Delete empty album", color = DangerRed) }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { tileMenu = null }) { Text("Close") }
                    }
                )
            }

            // ---- Create Real Storage Album Dialog ----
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

            // ---- Move Items Dialog ----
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

            // ---- Delete Confirmation Dialog ----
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
                            Text("Delete", color = DangerRed)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { itemsPendingDelete = null }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            // ---- Media Info Panel ----
            val currentInfo = infoEntry
            if (currentInfo != null) {
                MediaInfoDialog(entry = currentInfo, onDismiss = { infoEntry = null })
            }

            // ---- All Files Access Prompt ----
            if (showAllFilesDialog) {
                AlertDialog(
                    onDismissRequest = { showAllFilesDialog = false },
                    containerColor = SurfaceDark,
                    title = { Text("Allow All files access", color = TextMain) },
                    text = {
                        Text(
                            "To create real album folders, move photos & videos between folders, and delete files directly without system popups, please allow All files access for Astra Player.",
                            color = TextMuted
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            showAllFilesDialog = false
                            openAllFilesAccessSettings(context)
                        }) { Text("Open settings") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showAllFilesDialog = false }) { Text("Not now") }
                    }
                )
            }

            // ---- Floating Mini-Player Overlay ----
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
