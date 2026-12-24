package com.satobii.player.data

import android.content.Context
import android.content.SharedPreferences
import com.satobii.player.model.AlbumGroup
import com.satobii.player.model.CustomAlbum
import com.satobii.player.model.MediaFilter
import com.satobii.player.model.PerformanceMode
import com.satobii.player.model.PlaybackMode
import com.satobii.player.model.SlideMode
import com.satobii.player.model.SortMode
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

object PreferencesRepository {
    private const val PREFS_NAME = "astra_player_prefs"
    private const val KEY_PERF_MODE = "perf_mode"
    private const val KEY_SORT_MODE = "sort_mode"
    private const val KEY_SORT_ASC = "sort_asc"
    private const val KEY_GRID_MODE = "grid_mode"
    private const val KEY_ALBUM_GRID = "album_grid_mode"
    private const val KEY_GROUPS = "album_groups"
    private const val KEY_CUSTOM_ALBUMS = "custom_albums"
    private const val KEY_PLAYBACK_MODE = "playback_mode"
    private const val KEY_MEDIA_FILTER = "media_filter"
    private const val KEY_SLIDE_MODE = "slide_mode"
    private const val KEY_FAVORITES = "favorite_uris"
    private const val KEY_PLAYBACK_POSITIONS = "playback_positions"
    private const val KEY_PLAYBACK_SPEED = "playback_speed"
    private const val MAX_SAVED_POSITIONS = 200

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadPerfMode(context: Context): PerformanceMode {
        val saved = prefs(context).getString(KEY_PERF_MODE, PerformanceMode.MEDIUM.name)
        return PerformanceMode.entries.firstOrNull { it.name == saved } ?: PerformanceMode.MEDIUM
    }

    fun savePerfMode(context: Context, mode: PerformanceMode) {
        prefs(context).edit().putString(KEY_PERF_MODE, mode.name).apply()
    }

    fun loadSortMode(context: Context): SortMode {
        val saved = prefs(context).getString(KEY_SORT_MODE, SortMode.DATE.name)
        return SortMode.entries.firstOrNull { it.name == saved } ?: SortMode.DATE
    }

    fun loadSortAsc(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SORT_ASC, false)

    fun saveSortSettings(context: Context, mode: SortMode, ascending: Boolean) {
        prefs(context).edit()
            .putString(KEY_SORT_MODE, mode.name)
            .putBoolean(KEY_SORT_ASC, ascending)
            .apply()
    }

    fun loadGridMode(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GRID_MODE, true)

    fun saveGridMode(context: Context, grid: Boolean) {
        prefs(context).edit().putBoolean(KEY_GRID_MODE, grid).apply()
    }

    fun loadAlbumGrid(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ALBUM_GRID, true)

    fun saveAlbumGrid(context: Context, grid: Boolean) {
        prefs(context).edit().putBoolean(KEY_ALBUM_GRID, grid).apply()
    }

    fun loadPlaybackMode(context: Context): PlaybackMode {
        val saved = prefs(context).getString(KEY_PLAYBACK_MODE, PlaybackMode.REPEAT.name)
        return PlaybackMode.entries.firstOrNull { it.name == saved } ?: PlaybackMode.REPEAT
    }

    fun savePlaybackMode(context: Context, mode: PlaybackMode) {
        prefs(context).edit().putString(KEY_PLAYBACK_MODE, mode.name).apply()
    }

    fun loadSlideMode(context: Context): SlideMode {
        val saved = prefs(context).getString(KEY_SLIDE_MODE, SlideMode.VERTICAL.name)
        return SlideMode.entries.firstOrNull { it.name == saved } ?: SlideMode.VERTICAL
    }

    fun saveSlideMode(context: Context, mode: SlideMode) {
        prefs(context).edit().putString(KEY_SLIDE_MODE, mode.name).apply()
    }

    fun loadMediaFilter(context: Context): MediaFilter {
        val saved = prefs(context).getString(KEY_MEDIA_FILTER, MediaFilter.ALL.name)
        return MediaFilter.entries.firstOrNull { it.name == saved } ?: MediaFilter.ALL
    }

    fun saveMediaFilter(context: Context, filter: MediaFilter) {
        prefs(context).edit().putString(KEY_MEDIA_FILTER, filter.name).apply()
    }

    fun loadPlaybackSpeed(context: Context): Float {
        return prefs(context).getFloat(KEY_PLAYBACK_SPEED, 1.0f).coerceIn(0.25f, 3.0f)
    }

    fun savePlaybackSpeed(context: Context, speed: Float) {
        prefs(context).edit().putFloat(KEY_PLAYBACK_SPEED, speed.coerceIn(0.25f, 3.0f)).apply()
    }

    fun loadFavorites(context: Context): Set<String> {
        return prefs(context).getStringSet(KEY_FAVORITES, emptySet())?.toSet() ?: emptySet()
    }

    fun saveFavorites(context: Context, uris: Set<String>) {
        prefs(context).edit().putStringSet(KEY_FAVORITES, uris.toSet()).apply()
    }

    fun loadGroups(context: Context): List<AlbumGroup> {
        val raw = prefs(context).getString(KEY_GROUPS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val ids = o.optJSONArray("albums") ?: JSONArray()
                AlbumGroup(
                    id = o.optLong("id", System.currentTimeMillis() + i),
                    name = o.optString("name").ifBlank { "Folder" },
                    albumIds = (0 until ids.length()).map { ids.optLong(it) }
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveGroups(context: Context, groups: List<AlbumGroup>) {
        val arr = JSONArray()
        groups.forEach { g ->
            arr.put(
                JSONObject()
                    .put("id", g.id)
                    .put("name", g.name)
                    .put("albums", JSONArray(g.albumIds))
            )
        }
        prefs(context).edit().putString(KEY_GROUPS, arr.toString()).apply()
    }

    fun computeSyntheticAlbumId(folderPath: String): Long {
        val norm = folderPath.trimEnd('/').lowercase(Locale.ROOT)
        val h = norm.hashCode().toLong() and 0x7FFFFFFFL
        return if (h == 0L) -1L else -h
    }

    fun loadCustomAlbums(context: Context): List<CustomAlbum> {
        val raw = prefs(context).getString(KEY_CUSTOM_ALBUMS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val path = o.optString("path").trim()
                val name = o.optString("name").trim()
                if (path.isEmpty() || name.isEmpty()) return@mapNotNull null
                val id = o.optLong("id", computeSyntheticAlbumId(path))
                if (File(path).exists()) CustomAlbum(id = id, name = name, path = path) else null
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCustomAlbums(context: Context, albums: List<CustomAlbum>) {
        val arr = JSONArray()
        albums.forEach { a ->
            arr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("path", a.path)
            )
        }
        prefs(context).edit().putString(KEY_CUSTOM_ALBUMS, arr.toString()).apply()
    }

    fun loadPlaybackPositions(context: Context): Map<String, Long> {
        val raw = prefs(context).getString(KEY_PLAYBACK_POSITIONS, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            val result = mutableMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optLong(k, 0L)
                if (v > 0L) result[k] = v
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun savePlaybackPosition(context: Context, uriKey: String, positionMs: Long, durationMs: Long) {
        if (uriKey.isBlank()) return
        val current = loadPlaybackPositions(context).toMutableMap()
        // Only persist meaningful mid-video positions for videos longer than 30s.
        val nearEnd = durationMs > 0L && positionMs >= (durationMs - 3_000L)
        if (durationMs < 30_000L || positionMs < 3_000L || nearEnd) {
            current.remove(uriKey)
        } else {
            current.remove(uriKey) // move to end for LRU ordering
            current[uriKey] = positionMs
        }
        // Keep only the most recent entries.
        val trimmed = if (current.size > MAX_SAVED_POSITIONS) {
            val entries = current.entries.toList()
            entries.takeLast(MAX_SAVED_POSITIONS).associate { it.key to it.value }
        } else {
            current
        }
        val obj = JSONObject()
        trimmed.forEach { (k, v) -> obj.put(k, v) }
        prefs(context).edit().putString(KEY_PLAYBACK_POSITIONS, obj.toString()).apply()
    }

    /** Export album organization, custom albums, and favorites as JSON backup. */
    fun exportOrganizationJson(context: Context): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("app", "Astra Player")

        val groupsArr = JSONArray()
        loadGroups(context).forEach { g ->
            groupsArr.put(
                JSONObject()
                    .put("id", g.id)
                    .put("name", g.name)
                    .put("albums", JSONArray(g.albumIds))
            )
        }
        root.put("groups", groupsArr)

        val favArr = JSONArray()
        loadFavorites(context).sorted().forEach { favArr.put(it) }
        root.put("favorites", favArr)

        val customArr = JSONArray()
        loadCustomAlbums(context).forEach { a ->
            customArr.put(
                JSONObject()
                    .put("id", a.id)
                    .put("name", a.name)
                    .put("path", a.path)
            )
        }
        root.put("customAlbums", customArr)

        return root.toString(2)
    }

    data class BackupImportResult(
        val groups: List<AlbumGroup>,
        val favorites: Set<String>,
        val customAlbumCount: Int
    )

    /** Restore album organization, favorites, and custom albums from JSON backup. */
    fun importOrganizationJson(context: Context, json: String): Result<BackupImportResult> {
        return try {
            val root = JSONObject(json)
            val groupsArr = root.optJSONArray("groups") ?: JSONArray()
            val groups = (0 until groupsArr.length()).mapNotNull { i ->
                val o = groupsArr.optJSONObject(i) ?: return@mapNotNull null
                val idsArr = o.optJSONArray("albums") ?: JSONArray()
                AlbumGroup(
                    id = o.optLong("id", System.currentTimeMillis() + i),
                    name = o.optString("name").ifBlank { "Folder" },
                    albumIds = (0 until idsArr.length()).map { idsArr.optLong(it) }
                )
            }
            val favArr = root.optJSONArray("favorites") ?: JSONArray()
            val favorites = (0 until favArr.length()).mapNotNull { i ->
                favArr.optString(i).takeIf { it.isNotBlank() }
            }.toSet()

            val customArr = root.optJSONArray("customAlbums") ?: JSONArray()
            val importedCustom = (0 until customArr.length()).mapNotNull { i ->
                val o = customArr.optJSONObject(i) ?: return@mapNotNull null
                val path = o.optString("path").trim()
                val name = o.optString("name").trim()
                if (path.isEmpty() || name.isEmpty()) return@mapNotNull null
                val id = o.optLong("id", computeSyntheticAlbumId(path))
                CustomAlbum(id = id, name = name, path = path)
            }

            saveGroups(context, groups)
            saveFavorites(context, favorites)
            if (importedCustom.isNotEmpty()) {
                val existing = loadCustomAlbums(context)
                val merged = (existing + importedCustom).distinctBy { it.path.lowercase(Locale.ROOT) }
                saveCustomAlbums(context, merged)
            }
            Result.success(BackupImportResult(groups, favorites, importedCustom.size))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
