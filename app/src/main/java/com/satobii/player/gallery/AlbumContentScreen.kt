package com.satobii.player.gallery

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.satobii.player.data.directionLabel
import com.satobii.player.data.filterMediaByQuery
import com.satobii.player.data.formatBytes
import com.satobii.player.data.formatDuration
import com.satobii.player.model.MediaFilter
import com.satobii.player.model.PerformanceMode
import com.satobii.player.model.SortMode
import com.satobii.player.model.VideoEntry
import com.satobii.player.theme.DangerRed
import com.satobii.player.theme.FavoritePink
import com.satobii.player.theme.SurfaceDark
import com.satobii.player.theme.SurfaceElevated
import com.satobii.player.theme.TextMain
import com.satobii.player.theme.TextMuted

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AlbumContentScreen(
    album: String,
    items: List<VideoEntry>,
    favorites: Set<String>,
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
    onToggleFavorite: (VideoEntry) -> Unit,
    onShowInfo: (VideoEntry) -> Unit,
    onMoveItems: (List<VideoEntry>) -> Unit,
    onDeleteItems: (List<VideoEntry>) -> Unit,
    onOpen: (List<VideoEntry>, Int) -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedUris by remember { mutableStateOf<Set<Uri>>(emptySet()) }

    val displayedItems = remember(items, searchQuery) {
        filterMediaByQuery(items, searchQuery)
    }

    val validSelected = remember(displayedItems, selectedUris) {
        val currentSet = displayedItems.map { it.uri }.toSet()
        selectedUris.filter { it in currentSet }.toSet()
    }
    val selectionMode = validSelected.isNotEmpty()
    val selectedEntries = remember(displayedItems, validSelected) {
        displayedItems.filter { it.uri in validSelected }
    }

    BackHandler(enabled = selectionMode) {
        selectedUris = emptySet()
    }

    val toggleSelect: (Uri) -> Unit = { uri ->
        selectedUris = if (uri in selectedUris) selectedUris - uri else selectedUris + uri
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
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
                    selectedUris = if (selectedEntries.size == displayedItems.size) emptySet()
                    else displayedItems.map { it.uri }.toSet()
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
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = DangerRed)
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextMain)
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
                    Text("${displayedItems.size} items", color = TextMuted, fontSize = 12.sp)
                }
                IconButton(onClick = {
                    searchOpen = !searchOpen
                    if (!searchOpen) searchQuery = ""
                }) {
                    Icon(
                        imageVector = if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = "Search media",
                        tint = TextMain
                    )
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
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        containerColor = SurfaceDark
                    ) {
                        DropdownMenuItem(
                            text = { Text("Name ${if (sortMode == SortMode.NAME) directionLabel(ascending) else ""}", color = TextMain) },
                            onClick = { onSort(SortMode.NAME); menuOpen = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Date ${if (sortMode == SortMode.DATE) directionLabel(ascending) else ""}", color = TextMain) },
                            onClick = { onSort(SortMode.DATE); menuOpen = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Size ${if (sortMode == SortMode.SIZE) directionLabel(ascending) else ""}", color = TextMain) },
                            onClick = { onSort(SortMode.SIZE); menuOpen = false }
                        )
                    }
                }
            }
        }

        if (searchOpen && !selectionMode) {
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                singleLine = true,
                placeholder = { Text("Search files…", color = TextMuted) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextMuted) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear", tint = TextMuted)
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterPill("All", filter == MediaFilter.ALL) { onFilter(MediaFilter.ALL) }
            FilterPill("Videos", filter == MediaFilter.VIDEOS) { onFilter(MediaFilter.VIDEOS) }
            FilterPill("Photos", filter == MediaFilter.PHOTOS) { onFilter(MediaFilter.PHOTOS) }
            FilterPill("Favorites", filter == MediaFilter.FAVORITES) { onFilter(MediaFilter.FAVORITES) }
        }
        Spacer(Modifier.height(10.dp))

        if (displayedItems.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    if (searchQuery.isNotBlank()) "No files match \"$searchQuery\"." else "Nothing here.",
                    color = TextMuted
                )
            }
        } else if (gridMode) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                gridItemsIndexed(displayedItems, key = { _, item -> item.uri.toString() }) { index, item ->
                    val isSelected = item.uri in validSelected
                    val isFav = item.uri.toString() in favorites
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
                                    if (selectionMode) toggleSelect(item.uri) else onOpen(displayedItems, index)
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
                        if (isFav && !isSelected) {
                            Icon(
                                imageVector = Icons.Default.Favorite,
                                contentDescription = "Favorite",
                                tint = FavoritePink,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(5.dp)
                                    .size(16.dp)
                            )
                        }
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
                itemsIndexed(displayedItems, key = { _, item -> item.uri.toString() }) { index, item ->
                    val isSelected = item.uri in validSelected
                    val isFav = item.uri.toString() in favorites
                    var rowMenuOpen by remember { mutableStateOf(false) }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) SurfaceElevated else SurfaceDark)
                            .then(
                                if (isSelected) Modifier.border(1.dp, Color.White, RoundedCornerShape(12.dp))
                                else Modifier
                            )
                            .combinedClickable(
                                onClick = {
                                    if (selectionMode) toggleSelect(item.uri) else onOpen(displayedItems, index)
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
                            modifier = Modifier
                                .width(116.dp)
                                .height(68.dp)
                                .clip(RoundedCornerShape(8.dp))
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
                                if (item.isVideo) "${formatDuration(item.duration)} · ${formatBytes(item.size)}"
                                else "Photo · ${formatBytes(item.size)}",
                                color = TextMuted,
                                fontSize = 12.sp
                            )
                        }
                        if (isSelected) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "Selected",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(horizontal = 10.dp)
                                    .size(22.dp)
                            )
                        } else {
                            if (isFav) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = "Favorite",
                                    tint = FavoritePink,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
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
                                        text = { Text(if (isFav) "Remove favorite" else "Add favorite", color = TextMain) },
                                        leadingIcon = {
                                            Icon(
                                                if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = null,
                                                tint = if (isFav) FavoritePink else TextMain
                                            )
                                        },
                                        onClick = {
                                            rowMenuOpen = false
                                            onToggleFavorite(item)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Media info", color = TextMain) },
                                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = TextMain) },
                                        onClick = {
                                            rowMenuOpen = false
                                            onShowInfo(item)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Move to album", color = TextMain) },
                                        leadingIcon = { Icon(Icons.Default.DriveFileMove, contentDescription = null, tint = TextMain) },
                                        onClick = {
                                            rowMenuOpen = false
                                            onMoveItems(listOf(item))
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = DangerRed) },
                                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = DangerRed) },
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
