package com.satobii.player.gallery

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
import com.satobii.player.data.PreferencesRepository
import com.satobii.player.model.CustomAlbum
import com.satobii.player.model.VideoEntry
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

/** Full media permission list for runtime requests across Android versions. */
fun mediaPermissions(): Array<String> = when {
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
    )
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_IMAGES
    )
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}

enum class MediaAccessLevel {
    NONE,
    PARTIAL,
    FULL
}

fun getMediaAccessLevel(context: Context): MediaAccessLevel {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val hasVideo = context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) ==
            PackageManager.PERMISSION_GRANTED
        val hasImages = context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) ==
            PackageManager.PERMISSION_GRANTED
        val hasSelected = context.checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) ==
            PackageManager.PERMISSION_GRANTED
        return when {
            hasVideo && hasImages -> MediaAccessLevel.FULL
            hasVideo || hasImages || hasSelected -> MediaAccessLevel.PARTIAL
            else -> MediaAccessLevel.NONE
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val hasVideo = context.checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) ==
            PackageManager.PERMISSION_GRANTED
        val hasImages = context.checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) ==
            PackageManager.PERMISSION_GRANTED
        return when {
            hasVideo && hasImages -> MediaAccessLevel.FULL
            hasVideo || hasImages -> MediaAccessLevel.PARTIAL
            else -> MediaAccessLevel.NONE
        }
    }
    val hasLegacy = context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) ==
        PackageManager.PERMISSION_GRANTED
    return if (hasLegacy) MediaAccessLevel.FULL else MediaAccessLevel.NONE
}

fun hasAnyMediaPermission(context: Context): Boolean =
    getMediaAccessLevel(context) != MediaAccessLevel.NONE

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
            try {
                val fallback = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(fallback)
            } catch (_: Exception) {
                openAppDetailsSettings(context)
            }
        }
    } else {
        openAppDetailsSettings(context)
    }
}

fun openAppDetailsSettings(context: Context) {
    try {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (_: Exception) {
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
        try {
            MediaScannerConnection.scanFile(
                context.applicationContext,
                unique.toTypedArray(),
                null
            ) { _, _ ->
                if (remaining.decrementAndGet() <= 0 && cont.isActive) {
                    cont.resume(Unit)
                }
            }
        } catch (_: Exception) {
            if (cont.isActive) cont.resume(Unit)
        }
    }
}

/**
 * Create a real album folder in device storage (e.g. /storage/emulated/0/Pictures/Holiday).
 * Persists in PreferencesRepository so empty folders stay visible in Astra Player.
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
        if (!parent.exists() && !parent.mkdirs() && !parent.exists()) {
            return Result.failure(
                IllegalStateException("Cannot access $baseSubDir directory. Allow All files access and try again.")
            )
        }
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
            id = PreferencesRepository.computeSyntheticAlbumId(target.absolutePath),
            name = safeName,
            path = target.absolutePath
        )
        val existing = PreferencesRepository.loadCustomAlbums(context)
        val merged = (existing.filter { !it.path.equals(album.path, ignoreCase = true) } + album)
            .sortedBy { it.name.lowercase(Locale.ROOT) }
        PreferencesRepository.saveCustomAlbums(context, merged)
        Result.success(album)
    } catch (e: Exception) {
        Result.failure(e)
    }
}

fun deleteEmptyAlbumFolder(context: Context, folderPath: String): Boolean {
    return try {
        val dir = File(folderPath)
        val removedFromDisk = if (dir.exists() && dir.isDirectory && (dir.listFiles()?.isEmpty() != false)) {
            dir.delete() && !dir.exists()
        } else {
            !dir.exists()
        }
        if (removedFromDisk) {
            val remaining = PreferencesRepository.loadCustomAlbums(context).filter {
                !it.path.equals(folderPath, ignoreCase = true)
            }
            PreferencesRepository.saveCustomAlbums(context, remaining)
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

private fun sameDirectory(a: File?, b: File): Boolean {
    if (a == null) return false
    return try {
        a.canonicalFile.path.equals(b.canonicalFile.path, ignoreCase = true)
    } catch (_: Exception) {
        a.absolutePath.trimEnd('/').equals(b.absolutePath.trimEnd('/'), ignoreCase = true)
    }
}

/**
 * Copies src to dst, flushes/fsyncs output, and verifies the destination exists with exact matching size.
 * Deletes any partial destination file on failure.
 */
private fun copyFileVerified(src: File, dst: File): Boolean {
    if (!src.exists() || !src.isFile) return false
    val expectedSize = src.length()
    return try {
        FileInputStream(src).use { input ->
            FileOutputStream(dst).use { output ->
                input.copyTo(output, bufferSize = 64 * 1024)
                output.flush()
                try {
                    output.fd.sync()
                } catch (_: Exception) {
                    // Best-effort sync; some filesystems do not support fsync.
                }
            }
        }
        val ok = dst.exists() && dst.isFile && dst.length() == expectedSize
        if (!ok) {
            try {
                if (dst.exists()) dst.delete()
            } catch (_: Exception) {
            }
        }
        ok
    } catch (_: Exception) {
        try {
            if (dst.exists()) dst.delete()
        } catch (_: Exception) {
        }
        false
    }
}

data class DeleteOpResult(
    val deletedUris: Set<Uri>,
    val pendingUris: List<Uri>,
    val pendingIntentSender: IntentSender?,
    val failedCount: Int,
    val errorMessage: String? = null
)

/**
 * Delete photo/video files from storage and MediaStore.
 * With All Files Access: deletes directly and verifies removal before dropping MediaStore entry.
 * Without All Files Access (Android 11+): collects pending URIs for MediaStore.createDeleteRequest.
 */
suspend fun deleteMediaItems(context: Context, items: List<VideoEntry>): DeleteOpResult {
    if (items.isEmpty()) return DeleteOpResult(emptySet(), emptyList(), null, 0)
    val resolver = context.contentResolver
    val deleted = mutableSetOf<Uri>()
    val pending = mutableListOf<Uri>()
    var recoverableSender: IntentSender? = null
    val pathsToScan = mutableListOf<String>()
    var failed = 0
    var lastError: String? = null
    val fullAccess = hasAllFilesAccess(context)

    for (item in items) {
        var success = false

        if (fullAccess && item.dataPath.isNotBlank()) {
            val f = File(item.dataPath)
            if (f.exists()) {
                val fileDeleted = try {
                    f.delete() && !f.exists()
                } catch (e: Exception) {
                    lastError = e.message
                    false
                }
                if (fileDeleted) {
                    pathsToScan += item.dataPath
                    try {
                        resolver.delete(item.uri, null, null)
                    } catch (_: Exception) {
                    }
                    success = true
                } else {
                    lastError = "Unable to delete ${item.name} from storage"
                }
            } else {
                // File no longer exists on disk — clean up stale MediaStore record.
                try {
                    resolver.delete(item.uri, null, null)
                } catch (_: Exception) {
                }
                success = true
            }
        }

        if (!success) {
            try {
                val rows = resolver.delete(item.uri, null, null)
                val diskFile = if (item.dataPath.isNotBlank()) File(item.dataPath) else null
                if (rows > 0 && (diskFile == null || !diskFile.exists())) {
                    if (item.dataPath.isNotBlank()) pathsToScan += item.dataPath
                    success = true
                } else if (diskFile != null && diskFile.exists() && diskFile.delete() && !diskFile.exists()) {
                    pathsToScan += item.dataPath
                    try {
                        resolver.delete(item.uri, null, null)
                    } catch (_: Exception) {
                    }
                    success = true
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    pending += item.uri
                } else {
                    failed++
                    lastError = "Permission required to delete ${item.name}"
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
                    lastError = e.message ?: "Security error deleting ${item.name}"
                }
            } catch (e: Exception) {
                failed++
                lastError = e.message ?: "Error deleting ${item.name}"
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
        failedCount = failed,
        errorMessage = lastError
    )
}

data class MoveOpResult(
    val movedUris: Set<Uri>,
    val skippedSameFolderCount: Int = 0,
    val pendingUris: List<Uri>,
    val pendingIntentSender: IntentSender?,
    val failedCount: Int,
    val errorMessage: String? = null
)

/**
 * Cut / Move photo or video files to a real album folder on device storage.
 * Guarantees:
 * - Never reports success if the source file still exists after a move.
 * - Verifies destination exists and matches expected size before removing source.
 * - Cleans up copied destination if source deletion fails so original is preserved without duplicates.
 * - Handles duplicate filenames and already-in-destination items safely.
 * - Cleans up stale MediaStore entries only after verified removal of source.
 */
suspend fun moveMediaItemsToFolder(
    context: Context,
    items: List<VideoEntry>,
    targetDir: File
): MoveOpResult {
    if (items.isEmpty()) return MoveOpResult(emptySet(), 0, emptyList(), null, 0)
    val resolver = context.contentResolver
    val moved = mutableSetOf<Uri>()
    var skippedSameFolder = 0
    val pending = mutableListOf<Uri>()
    var recoverableSender: IntentSender? = null
    val pathsToScan = mutableListOf<String>()
    var failed = 0
    var lastError: String? = null
    val fullAccess = hasAllFilesAccess(context)

    if (!targetDir.exists()) {
        try {
            targetDir.mkdirs()
        } catch (_: Exception) {
        }
    }

    val relPath = computeRelativePathForMediaStore(targetDir)

    for (item in items) {
        val srcFile = if (item.dataPath.isNotBlank()) File(item.dataPath) else null
        if (srcFile != null && sameDirectory(srcFile.parentFile, targetDir)) {
            skippedSameFolder++
            moved += item.uri
            continue
        }

        // Also check MediaStore relativePath when dataPath isn't accessible.
        if (srcFile == null && item.relativePath.isNotBlank()) {
            val normalizedSrc = item.relativePath.trimEnd('/').lowercase(Locale.ROOT)
            val normalizedDst = relPath.trimEnd('/').lowercase(Locale.ROOT)
            if (normalizedSrc == normalizedDst) {
                skippedSameFolder++
                moved += item.uri
                continue
            }
        }

        var success = false

        if (fullAccess && srcFile != null && srcFile.exists()) {
            try {
                if (!targetDir.exists() && !targetDir.mkdirs() && !targetDir.exists()) {
                    lastError = "Cannot create destination folder \"${targetDir.name}\""
                } else {
                    val dstFile = uniqueFileInDir(targetDir, srcFile.name)
                    val expectedSize = srcFile.length()
                    val renamed = try {
                        srcFile.renameTo(dstFile) && dstFile.exists() && !srcFile.exists()
                    } catch (_: Exception) {
                        false
                    }

                    val fileMoved = if (renamed) {
                        true
                    } else {
                        val copied = copyFileVerified(srcFile, dstFile)
                        if (!copied) {
                            lastError = "Failed to copy \"${item.name}\" to \"${targetDir.name}\". Original preserved."
                            false
                        } else {
                            val sizeOk = dstFile.exists() && dstFile.length() == expectedSize
                            if (!sizeOk) {
                                try {
                                    if (dstFile.exists()) dstFile.delete()
                                } catch (_: Exception) {
                                }
                                lastError = "Destination verification failed for \"${item.name}\". Original preserved."
                                false
                            } else {
                                val srcDeleted = try {
                                    srcFile.delete() && !srcFile.exists()
                                } catch (_: Exception) {
                                    false
                                }
                                if (srcDeleted) {
                                    true
                                } else {
                                    // Roll back copy so we don't leave duplicates or falsely report success.
                                    try {
                                        if (dstFile.exists()) dstFile.delete()
                                    } catch (_: Exception) {
                                    }
                                    lastError = "Could not delete original \"${item.name}\". Original preserved."
                                    false
                                }
                            }
                        }
                    }

                    if (fileMoved && dstFile.exists() && !srcFile.exists()) {
                        pathsToScan += srcFile.absolutePath
                        pathsToScan += dstFile.absolutePath
                        try {
                            resolver.delete(item.uri, null, null)
                        } catch (_: Exception) {
                        }
                        success = true
                    } else if (fileMoved) {
                        // Safety guard: never report success if invariants are violated.
                        lastError = "Move verification failed for \"${item.name}\". Original preserved."
                    }
                }
            } catch (e: Exception) {
                lastError = e.message ?: "Error moving \"${item.name}\""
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
                        if (srcFile != null) {
                            // Verify source no longer sits at the old path before trusting update.
                            if (!srcFile.exists()) {
                                pathsToScan += srcFile.absolutePath
                                success = true
                            } else {
                                // MediaStore returned >0 but file may still be at old path on some OEMs.
                                failed++
                                lastError = "System did not complete moving \"${item.name}\". Original preserved."
                            }
                        } else {
                            success = true
                        }
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        pending += item.uri
                    } else {
                        failed++
                        lastError = "Unable to move \"${item.name}\""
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
                        lastError = e.message ?: "Permission denied moving \"${item.name}\""
                    }
                } catch (e: Exception) {
                    failed++
                    lastError = e.message ?: "Error moving \"${item.name}\""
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
        skippedSameFolderCount = skippedSameFolder,
        pendingUris = pending,
        pendingIntentSender = recoverableSender,
        failedCount = failed,
        errorMessage = lastError
    )
}
