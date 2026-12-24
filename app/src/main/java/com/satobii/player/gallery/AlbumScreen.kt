package com.satobii.player.gallery

import android.os.Environment
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PhotoAlbum
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.satobii.player.model.AlbumEntry
import com.satobii.player.model.AlbumTileData
import com.satobii.player.model.PerformanceMode
import com.satobii.player.model.SlideMode
import com.satobii.player.theme.Bg
import com.satobii.player.theme.DangerRed
import com.satobii.player.theme.FavoritePink
import com.satobii.player.theme.SurfaceDark
import com.satobii.player.theme.SurfaceElevated
import com.satobii.player.theme.TextMain
import com.satobii.player.theme.TextMuted
import com.satobii.player.theme.ThumbPlaceholder
import com.satobii.player.updater.UpdateDialog
import com.satobii.player.updater.UpdateSession
import com.satobii.player.updater.currentVersionName
import com.satobii.player.updater.fetchLatestRelease
import com.satobii.player.updater.isNewerVersion

@Composable
fun PermissionScreen(onGrant: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("ASTRA PLAYER", color = TextMain, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            "Allow photo & video access to browse your device albums.",
            color = TextMuted,
            fontSize = 14.sp
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onGrant) { Text("Allow access") }
    }
}

@Composable
fun ActionPill(icon: ImageVector, label: String, onClick: () -> Unit) {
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
fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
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
                Modifier
                    .fillMaxSize()
                    .background(ThumbPlaceholder),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (tile.isFavorites) Icons.Default.Favorite else Icons.Default.Folder,
                    contentDescription = null,
                    tint = if (tile.isFavorites) FavoritePink else TextMuted,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        if (tile.groupId != null || tile.isFavorites) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(5.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xAA000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (tile.isFavorites) Icons.Default.Favorite else Icons.Default.Folder,
                    contentDescription = if (tile.isFavorites) "Favorites" else "Folder",
                    tint = if (tile.isFavorites) FavoritePink else TextMain,
                    modifier = Modifier.size(14.dp)
                )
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
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.height(6.dp))
        Text(
            tile.title,
            color = TextMain,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            tile.subtitle,
            color = TextMuted,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceDark)
            .combinedClickable(onClick = onOpen, onLongClick = onLongPress)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TileThumb(
            tile = tile,
            perfMode = perfMode,
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tile.title,
                color = TextMain,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                tile.subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text("›", color = TextMuted, fontSize = 28.sp)
    }
}

@Composable
fun AlbumScreen(
    title: String,
    subtitle: String,
    tiles: List<AlbumTileData>,
    isHome: Boolean,
    isPartialAccess: Boolean,
    onManageMediaAccess: () -> Unit,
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
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpen: (AlbumTileData) -> Unit,
    onLongPress: (AlbumTileData) -> Unit
) {
    var settingsMenuOpen by remember { mutableStateOf(false) }
    var updateOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val appContext = LocalContext.current
    val installedVersion = remember { currentVersionName(appContext) }

    val displayedTiles = remember(tiles, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) tiles
        else tiles.filter { it.title.contains(q, ignoreCase = true) }
    }

    LaunchedEffect(isHome) {
        if (isHome && UpdateSession.claimAutoCheck()) {
            val found = try {
                fetchLatestRelease()?.takeIf { isNewerVersion(it.versionName, installedVersion) }
            } catch (_: Exception) {
                null
            }
            if (found != null) updateOpen = true
        }
    }

    if (updateOpen) UpdateDialog(onDismiss = { updateOpen = false })

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 18.dp)
    ) {
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!isHome) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextMain)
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
            IconButton(onClick = {
                searchOpen = !searchOpen
                if (!searchOpen) searchQuery = ""
            }) {
                Icon(
                    imageVector = if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                    contentDescription = "Search albums",
                    tint = TextMain
                )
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
                            SlideMode.VERTICAL to "Vertical (up / down)",
                            SlideMode.HORIZONTAL to "Horizontal (left / right)"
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
                            text = { Text("Backup album layout", color = TextMain, fontSize = 14.sp) },
                            onClick = {
                                settingsMenuOpen = false
                                onExportBackup()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Restore album layout", color = TextMain, fontSize = 14.sp) },
                            onClick = {
                                settingsMenuOpen = false
                                onImportBackup()
                            }
                        )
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

        if (searchOpen) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = { Text("Search albums…", color = TextMuted) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", tint = TextMuted)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (isHome && isPartialAccess) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Showing selected media only.",
                    color = TextMuted,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onManageMediaAccess,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("Manage access", color = TextMain, fontSize = 12.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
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

        if (displayedTiles.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        searchQuery.isNotBlank() -> "No albums match \"$searchQuery\"."
                        isHome -> "No media found."
                        else -> "This folder is empty. Tap Edit folder to add albums."
                    },
                    color = TextMuted
                )
            }
        } else if (gridMode) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                gridItems(displayedTiles, key = { it.key }) { tile ->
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
                items(displayedTiles, key = { it.key }) { tile ->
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

@Composable
fun FolderEditorDialog(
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
                    label = { Text("Folder name") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("Select albums (${selected.size})", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(4.dp))
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(albums, key = { it.id }) { album ->
                        val toggle = {
                            selected = if (album.id in selected) selected - album.id else selected + album.id
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { toggle() }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = album.id in selected, onCheckedChange = { toggle() })
                            Column(Modifier.weight(1f)) {
                                Text(album.name, color = TextMain, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val other = otherFolderOf[album.id]
                                Text(
                                    if (other != null) "${album.count} items · in folder \"$other\"" else "${album.count} items",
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
                    TextButton(onClick = onDelete) { Text("Delete", color = DangerRed) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
fun NewAlbumDialog(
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
                    label = { Text("Album name") },
                    placeholder = { Text("e.g. Holiday 2026") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("Storage folder location", color = TextMuted, fontSize = 12.sp)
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
fun MoveToAlbumDialog(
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
                        .background(SurfaceElevated)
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
