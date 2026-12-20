package com.satobii.player

import android.Manifest
import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

private const val PREFS_CUSTOM_ALBUMS = "astra_player_prefs"
private const val KEY_CUSTOM_ALBUMS = "custom_albums"

/**
 * Album buatan user yang dipetakan ke folder asli di storage telefon.
 * Disimpan supaya album yang masih kosong (0 foto/video) tetap muncul dalam app.
 */
data class CustomAlbum(
    val id: Long,
    val name: String,
    val path: String
)

fun computeSyntheticAlbumId(folderPath: String): Long {
    val norm = folderPath.trimEnd('/').lowercase(Locale.ROOT)
    val h = norm.hashCode().toLong() and 0x7FFFFFFFL
    return if (h == 0L) -1L else -h
}

fun loadCustomAlbums(context: Context): List<CustomAlbum> {
    val raw = context.getSharedPreferences(PREFS_CUSTOM_ALBUMS, Context.MODE_PRIVATE)
        .getString(KEY_CUSTOM_ALBUMS, null) ?: return emptyList()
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
    context.getSharedPreferences(PREFS_CUSTOM_ALBUMS, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_CUSTOM_ALBUMS, arr.toString())
        .apply()
}

fun hasAllFilesAccess(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }
}

fun openAllFilesAccessSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        try {
            val intent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(fallback)
        }
    } else {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

fun sanitizeFolderName(raw: String): String {
    return raw
        .replace(Regex("[\\\\/:*?\"<>|]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()
        .trim('.')
}

fun displayRelativeFolder(folderPath: String): String {
    if (folderPath.isBlank()) return ""
    val root = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
    val clean = folderPath.trimEnd('/')
    return if (clean.startsWith("$root/")) clean.removePrefix("$root/") else clean
}

fun computeRelativePathForMediaStore(targetDir: File): String {
    val root = Environment.getExternalStorageDirectory().absolutePath.trimEnd('/')
    val clean = targetDir.absolutePath.trimEnd('/')
    val rel = if (clean.startsWith("$root/")) clean.removePrefix("$root/") else clean.trimStart('/')
    return if (rel.endsWith("/")) rel else "$rel/"
}

suspend fun scanPaths(context: Context, paths: List<String>) {
    val unique = paths.filter { it.isNotBlank() }.distinct()
    if (unique.isEmpty()) return
    suspendCancellableCoroutine { cont ->
        val remaining = AtomicInteger(unique.size)
        MediaScannerConnection.scanFile(context, unique.toTypedArray(), null) { _, _ ->
            if (remaining.decrementAndGet() <= 0 && cont.isActive) {
                cont.resume(Unit)
            }
        }
    }
}

/**
 * Buat folder album asli di storage telefon (contoh: /storage/emulated/0/Pictures/Holiday).
 * Akan terus muncul di File Explorer dan dalam Astra Player walaupun belum ada foto/video.
 */
suspend fun createRealAlbumFolder(
    context: Context,
    rawName: String,
    baseSubDir: String
): Result<CustomAlbum> {
    val safeName = sanitizeFolderName(rawName)
    if (safeName.isEmpty()) {
        return Result.failure(IllegalArgumentException("Album name cannot be empty"))
    }
    return try {
        val parent = Environment.getExternalStoragePublicDirectory(baseSubDir)
        if (!parent.exists()) parent.mkdirs()
        val target = File(parent, safeName)
        if (!target.exists()) {
            val created = target.mkdirs()
            if (!created && !target.exists()) {
                return Result.failure(
                    IllegalStateException("Failed to create folder. Allow All files access and try again.")
                )
            }
        }
        scanPaths(context, listOf(target.absolutePath))
        val album = CustomAlbum(
            id = computeSyntheticAlbumId(target.absolutePath),
            name = safeName,
            path = target.absolutePath
        )
        val existing = loadCustomAlbums(context)
        val merged = (existing.filter { !it.path.equals(album.path, ignoreCase = true) } + album)
            .sortedBy { it.name.lowercase(Locale.ROOT) }
        saveCustomAlbums(context, merged)
        Result.success(album)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun deleteEmptyAlbumFolder(context: Context, folderPath: String): Boolean {
    return try {
        val dir = File(folderPath)
        val removedFromDisk = if (dir.exists() && dir.isDirectory && (dir.listFiles()?.isEmpty() != false)) {
            dir.delete()
        } else {
            !dir.exists()
        }
        if (removedFromDisk) {
            val remaining = loadCustomAlbums(context).filter {
                !it.path.equals(folderPath, ignoreCase = true)
            }
            saveCustomAlbums(context, remaining)
        }
        removedFromDisk
    } catch (_: Exception) {
        false
    }
}

private fun uniqueFileInDir(dir: File, originalName: String): File {
    var candidate = File(dir, originalName)
    if (!candidate.exists()) return candidate
    val dot = originalName.lastIndexOf('.')
    val base = if (dot > 0) originalName.substring(0, dot) else originalName
    val ext = if (dot > 0) originalName.substring(dot) else ""
    var n = 1
    while (candidate.exists()) {
        candidate = File(dir, "$base ($n)$ext")
        n++
    }
    return candidate
}

private fun copyFile(src: File, dst: File): Boolean {
    return try {
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
                output.flush()
            }
        }
        dst.exists() && dst.length() == src.length()
    } catch (_: Exception) {
        try { if (dst.exists()) dst.delete() } catch (_: Exception) {}
        false
    }
}

data class DeleteOpResult(
    val deletedUris: Set<Uri>,
    val pendingUris: List<Uri>,
    val pendingIntentSender: IntentSender?,
    val failedCount: Int
)

/**
 * Padam foto/video dari storage sebenar + MediaStore.
 * Bila ada All Files Access: padam terus tanpa popup sistem.
 * Tanpa All Files Access (Android 11+): guna MediaStore.createDeleteRequest.
 */
suspend fun deleteMediaItems(context: Context, items: List<VideoEntry>): DeleteOpResult {
    val resolver = context.contentResolver
    val deleted = mutableSetOf<Uri>()
    val pending = mutableListOf<Uri>()
    var recoverableSender: IntentSender? = null
    val pathsToScan = mutableListOf<String>()
    var failed = 0
    val fullAccess = hasAllFilesAccess(context)

    for (item in items) {
        var success = false
        if (fullAccess && item.dataPath.isNotBlank()) {
            val f = File(item.dataPath)
            if (f.exists()) {
                val fileDeleted = f.delete()
                if (fileDeleted) {
                    pathsToScan += item.dataPath
                    try { resolver.delete(item.uri, null, null) } catch (_: Exception) {}
                    success = true
                }
            } else {
                // File sudah tiada di disk — buang rekod MediaStore
                try { resolver.delete(item.uri, null, null) } catch (_: Exception) {}
                success = true
            }
        }

        if (!success) {
            try {
                val rows = resolver.delete(item.uri, null, null)
                if (rows > 0) {
                    success = true
                } else {
                    // Fallback check if file still exists
                    val f = if (item.dataPath.isNotBlank()) File(item.dataPath) else null
                    if (f != null && f.exists() && f.delete()) {
                        pathsToScan += item.dataPath
                        success = true
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        pending += item.uri
                    } else {
                        failed++
                    }
                }
            } catch (e: SecurityException) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pending += item.uri
                } else if (Build.VERSION.SDK_INT == Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                    if (recoverableSender == null) {
                        recoverableSender = e.userAction.actionIntent.intentSender
                    }
                    pending += item.uri
                } else {
                    failed++
                }
            } catch (_: Exception) {
                failed++
            }
        }

        if (success) deleted += item.uri
    }

    if (pathsToScan.isNotEmpty()) {
        scanPaths(context, pathsToScan)
    }

    return DeleteOpResult(
        deletedUris = deleted,
        pendingUris = pending,
        pendingIntentSender = recoverableSender,
        failedCount = failed
    )
}

data class MoveOpResult(
    val movedUris: Set<Uri>,
    val pendingUris: List<Uri>,
    val pendingIntentSender: IntentSender?,
    val failedCount: Int,
    val errorMessage: String? = null
)

/**
 * Cut / Pindah foto atau video ke folder album sebenar di storage telefon.
 * File betul-betul berpindah di File Explorer & MediaStore terus dikemas kini.
 */
suspend fun moveMediaItemsToFolder(
    context: Context,
    items: List<VideoEntry>,
    targetDir: File
): MoveOpResult {
    if (items.isEmpty()) return MoveOpResult(emptySet(), emptyList(), null, 0)
    val resolver = context.contentResolver
    val moved = mutableSetOf<Uri>()
    val pending = mutableListOf<Uri>()
    var recoverableSender: IntentSender? = null
    val pathsToScan = mutableListOf<String>()
    var failed = 0
    var lastError: String? = null
    val fullAccess = hasAllFilesAccess(context)

    if (!targetDir.exists()) {
        try { targetDir.mkdirs() } catch (_: Exception) {}
    }

    val relPath = computeRelativePathForMediaStore(targetDir)

    for (item in items) {
        val srcFile = if (item.dataPath.isNotBlank()) File(item.dataPath) else null
        if (srcFile != null && srcFile.parentFile?.absolutePath?.equals(targetDir.absolutePath, ignoreCase = true) == true) {
            // Sudah berada dalam folder yang sama
            moved += item.uri
            continue
        }

        var success = false
        if (fullAccess && srcFile != null && srcFile.exists()) {
            try {
                if (!targetDir.exists()) targetDir.mkdirs()
                val dstFile = uniqueFileInDir(targetDir, srcFile.name)
                val renamed = srcFile.renameTo(dstFile)
                val fileMoved = if (renamed) {
                    true
                } else {
                    if (copyFile(srcFile, dstFile)) {
                        srcFile.delete()
                        true
                    } else {
                        false
                    }
                }
                if (fileMoved) {
                    pathsToScan += srcFile.absolutePath
                    pathsToScan += dstFile.absolutePath
                    try { resolver.delete(item.uri, null, null) } catch (_: Exception) {}
                    success = true
                } else {
                    lastError = "Unable to move ${item.name} to ${targetDir.name}"
                }
            } catch (e: Exception) {
                lastError = e.message
            }
        }

        if (!success) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    }
                    val updated = resolver.update(item.uri, values, null, null)
                    if (updated > 0) {
                        success = true
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        pending += item.uri
                    } else {
                        failed++
                    }
                } catch (e: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        pending += item.uri
                    } else if (e is RecoverableSecurityException) {
                        if (recoverableSender == null) {
                            recoverableSender = e.userAction.actionIntent.intentSender
                        }
                        pending += item.uri
                    } else {
                        failed++
                        lastError = e.message
                    }
                } catch (e: Exception) {
                    failed++
                    lastError = e.message
                }
            } else {
                failed++
                lastError = "Storage permission required to move files."
            }
        }

        if (success) moved += item.uri
    }

    if (pathsToScan.isNotEmpty()) {
        scanPaths(context, pathsToScan)
    }

    return MoveOpResult(
        movedUris = moved,
        pendingUris = pending,
        pendingIntentSender = recoverableSender,
        failedCount = failed,
        errorMessage = lastError
    )
}
