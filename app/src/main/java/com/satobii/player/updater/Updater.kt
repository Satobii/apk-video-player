package com.satobii.player.updater

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.satobii.player.theme.DangerRed
import com.satobii.player.theme.SurfaceDark
import com.satobii.player.theme.TextMain
import com.satobii.player.theme.TextMuted
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.coroutineContext

object UpdateConfig {
    const val OWNER = "Satobii"
    const val REPO = "apk-video-player"
}

/** Ensures automatic update check runs only once per app process launch. */
object UpdateSession {
    private val checked = AtomicBoolean(false)

    fun claimAutoCheck(): Boolean = checked.compareAndSet(false, true)
}

data class UpdateInfo(
    val versionName: String,
    val assetName: String,
    val downloadUrl: String,
    val notes: String,
    val sizeBytes: Long,
    val expectedSha256: String? = null
)

sealed class UpdateState {
    object Checking : UpdateState()
    object UpToDate : UpdateState()
    class Available(val info: UpdateInfo) : UpdateState()
    class Downloading(val percent: Int, val status: String = "Downloading…") : UpdateState()
    class Verifying(val info: UpdateInfo) : UpdateState()
    class Ready(val file: File, val message: String? = null) : UpdateState()
    class Error(val message: String) : UpdateState()
}

fun currentVersionName(context: Context): String =
    try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
    } catch (_: Exception) {
        "0"
    }

private fun versionParts(v: String): List<Int> =
    v.trim().removePrefix("v").removePrefix("V").split('.').map { part ->
        part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    }

fun isNewerVersion(remote: String, local: String): Boolean {
    val r = versionParts(remote)
    val l = versionParts(local)
    for (i in 0 until maxOf(r.size, l.size)) {
        val a = r.getOrElse(i) { 0 }
        val b = l.getOrElse(i) { 0 }
        if (a != b) return a > b
    }
    return false
}

/** Extracts a 64-char hex SHA-256 hash from a checksum file or digest string. */
fun parseSha256FromText(raw: String): String? {
    val cleaned = raw.trim().removePrefix("sha256:").trim()
    val match = Regex("\\b([A-Fa-f0-9]{64})\\b").find(cleaned)
    return match?.groupValues?.get(1)?.lowercase(Locale.ROOT)
}

private fun selectBestApkAsset(assets: org.json.JSONArray): JSONObject? {
    val apkAssets = (0 until assets.length())
        .map { assets.getJSONObject(it) }
        .filter { a ->
            val name = a.optString("name")
            name.endsWith(".apk", ignoreCase = true) && !name.contains("unsigned", ignoreCase = true)
        }
    if (apkAssets.isEmpty()) return null
    return apkAssets.firstOrNull { it.optString("name").contains("release", ignoreCase = true) }
        ?: apkAssets.firstOrNull { it.optString("name").contains("astra", ignoreCase = true) }
        ?: apkAssets.first()
}

private fun fetchTextWithTimeout(url: String): String? {
    val conn = URL(url).openConnection() as HttpURLConnection
    return try {
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "AstraPlayer")
        if (conn.responseCode !in 200..299) null
        else conn.inputStream.bufferedReader().use { it.readText() }
    } catch (_: Exception) {
        null
    } finally {
        conn.disconnect()
    }
}

/** Return null if no release exists yet or if the release has no APK asset. */
suspend fun fetchLatestRelease(): UpdateInfo? = withContext(Dispatchers.IO) {
    val conn = URL("https://api.github.com/repos/${UpdateConfig.OWNER}/${UpdateConfig.REPO}/releases/latest")
        .openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "AstraPlayer")
        val code = conn.responseCode
        if (code == 404) return@withContext null
        if (code != 200) throw Exception("GitHub returned HTTP $code")
        val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        val tag = json.optString("tag_name")
        if (tag.isBlank()) return@withContext null
        val assets = json.optJSONArray("assets") ?: return@withContext null
        val apkAsset = selectBestApkAsset(assets) ?: return@withContext null
        val apkName = apkAsset.optString("name")
        val downloadUrl = apkAsset.optString("browser_download_url")
        if (downloadUrl.isBlank()) return@withContext null

        // Prefer GitHub's native asset digest field when present.
        var sha256 = parseSha256FromText(apkAsset.optString("digest", ""))

        // Fallback to matching .sha256 sidecar asset published with the release.
        if (sha256 == null) {
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val name = a.optString("name")
                if (name.equals("$apkName.sha256", ignoreCase = true) ||
                    name.equals("SHA256SUMS", ignoreCase = true) ||
                    name.equals("checksums.txt", ignoreCase = true)
                ) {
                    val sidecarUrl = a.optString("browser_download_url")
                    if (sidecarUrl.isNotBlank()) {
                        val content = fetchTextWithTimeout(sidecarUrl)
                        if (content != null) {
                            sha256 = parseSha256FromText(content)
                            if (sha256 != null) break
                        }
                    }
                }
            }
        }

        // Last fallback: check release notes for an explicit sha256 hash line.
        val notes = json.optString("body").trim()
        if (sha256 == null && notes.contains("sha256", ignoreCase = true)) {
            sha256 = parseSha256FromText(notes)
        }

        UpdateInfo(
            versionName = tag.removePrefix("v").removePrefix("V"),
            assetName = apkName,
            downloadUrl = downloadUrl,
            notes = notes,
            sizeBytes = apkAsset.optLong("size", 0L),
            expectedSha256 = sha256
        )
    } finally {
        conn.disconnect()
    }
}

private fun computeFileSha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    FileInputStream(file).use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            digest.update(buf, 0, read)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private fun cleanupUpdatesDir(context: Context) {
    val dir = File(context.cacheDir, "updates")
    if (dir.exists()) {
        dir.listFiles()?.forEach { f ->
            try {
                f.delete()
            } catch (_: Exception) {
            }
        }
    }
}

suspend fun downloadApk(
    context: Context,
    info: UpdateInfo,
    onProgress: (Int) -> Unit,
    onVerifying: () -> Unit = {}
): File = withContext(Dispatchers.IO) {
    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
    cleanupUpdatesDir(context)
    val tempFile = File(dir, "update.apk.tmp")
    val finalFile = File(dir, "update.apk")

    val conn = URL(info.downloadUrl).openConnection() as HttpURLConnection
    try {
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "AstraPlayer")
        if (conn.responseCode !in 200..299) {
            throw Exception("Download failed (HTTP ${conn.responseCode})")
        }
        val total = conn.contentLengthLong.takeIf { it > 0L } ?: info.sizeBytes
        conn.inputStream.use { input ->
            tempFile.outputStream().use { output ->
                val buf = ByteArray(64 * 1024)
                var done = 0L
                var last = -1
                while (true) {
                    coroutineContext.ensureActive()
                    val read = input.read(buf)
                    if (read == -1) break
                    output.write(buf, 0, read)
                    done += read
                    if (total > 0L) {
                        val p = (done * 100 / total).toInt().coerceIn(0, 100)
                        if (p != last) {
                            last = p
                            onProgress(p)
                        }
                    }
                }
                output.flush()
            }
        }

        if (!tempFile.exists() || tempFile.length() == 0L) {
            throw Exception("Downloaded file is empty.")
        }

        if (info.expectedSha256 != null) {
            onVerifying()
            val actualSha = computeFileSha256(tempFile)
            if (!actualSha.equals(info.expectedSha256, ignoreCase = true)) {
                tempFile.delete()
                throw Exception("Checksum mismatch. Update download aborted for safety.")
            }
        }

        if (finalFile.exists()) finalFile.delete()
        if (!tempFile.renameTo(finalFile)) {
            tempFile.copyTo(finalFile, overwrite = true)
            tempFile.delete()
        }
        finalFile
    } catch (e: CancellationException) {
        tempFile.delete()
        throw e
    } catch (e: Exception) {
        tempFile.delete()
        throw e
    } finally {
        conn.disconnect()
    }
}

/**
 * Starts the Android APK installer for [file].
 * Returns false if "Install unknown apps" permission is needed (opens Settings).
 */
fun installApk(context: Context, file: File): Result<Boolean> {
    return try {
        if (!file.exists() || file.length() == 0L) {
            return Result.failure(Exception("Update file is missing. Please download again."))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return Result.success(false)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
        Result.success(true)
    } catch (e: ActivityNotFoundException) {
        Result.failure(Exception("No app installer found on this device."))
    } catch (e: Exception) {
        Result.failure(Exception(e.message ?: "Failed to launch installer."))
    }
}

private fun mb(bytes: Long): String = String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)

@Composable
fun UpdateDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = remember { currentVersionName(context) }
    var state by remember { mutableStateOf<UpdateState>(UpdateState.Checking) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }

    fun check() {
        downloadJob?.cancel()
        state = UpdateState.Checking
        scope.launch {
            state = try {
                val info = fetchLatestRelease()
                if (info != null && isNewerVersion(info.versionName, current)) {
                    UpdateState.Available(info)
                } else {
                    UpdateState.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Error(e.message ?: "Could not check for updates. Check your connection.")
            }
        }
    }

    fun startDownload(info: UpdateInfo) {
        downloadJob?.cancel()
        state = UpdateState.Downloading(0)
        downloadJob = scope.launch {
            state = try {
                val file = downloadApk(
                    context = context,
                    info = info,
                    onProgress = { p ->
                        scope.launch(Dispatchers.Main.immediate) {
                            state = UpdateState.Downloading(p)
                        }
                    },
                    onVerifying = {
                        scope.launch(Dispatchers.Main.immediate) {
                            state = UpdateState.Verifying(info)
                        }
                    }
                )
                installApk(context, file).fold(
                    onSuccess = { started ->
                        UpdateState.Ready(
                            file,
                            if (started) null
                            else "Allow \"Install unknown apps\" for Astra Player, return here, and tap Install."
                        )
                    },
                    onFailure = { err ->
                        UpdateState.Error(err.message ?: "Could not start installer.")
                    }
                )
            } catch (e: CancellationException) {
                UpdateState.Error("Download cancelled.")
            } catch (e: Exception) {
                UpdateState.Error(e.message ?: "Download failed.")
            } finally {
                downloadJob = null
            }
        }
    }

    LaunchedEffect(Unit) { check() }

    AlertDialog(
        onDismissRequest = {
            downloadJob?.cancel()
            onDismiss()
        },
        containerColor = SurfaceDark,
        title = { Text("App updates", color = TextMain) },
        text = {
            Column {
                Text("Installed: v$current", color = TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(12.dp))
                when (val s = state) {
                    is UpdateState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                            color = TextMain
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("Checking for updates…", color = TextMain)
                    }
                    is UpdateState.UpToDate -> Text("You're on the latest version.", color = TextMain)
                    is UpdateState.Available -> Column {
                        Text("New version available: v${s.info.versionName}", color = TextMain)
                        val meta = buildList {
                            if (s.info.sizeBytes > 0L) add(mb(s.info.sizeBytes))
                            if (s.info.expectedSha256 != null) add("SHA-256 verified")
                        }.joinToString(" · ")
                        if (meta.isNotEmpty()) {
                            Text(meta, color = TextMuted, fontSize = 12.sp)
                        }
                        if (s.info.notes.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                s.info.notes,
                                color = TextMuted,
                                fontSize = 13.sp,
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    is UpdateState.Downloading -> Column {
                        Text("Downloading… ${s.percent}%", color = TextMain)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { s.percent / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = TextMain
                        )
                    }
                    is UpdateState.Verifying -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                            color = TextMain
                        )
                        Spacer(Modifier.width(12.dp))
                        Text("Verifying checksum…", color = TextMain)
                    }
                    is UpdateState.Ready -> Text(
                        s.message ?: "Download complete. Follow Android's installer prompt.",
                        color = TextMain
                    )
                    is UpdateState.Error -> Text(s.message, color = DangerRed)
                }
            }
        },
        confirmButton = {
            when (val s = state) {
                is UpdateState.Available -> TextButton(onClick = { startDownload(s.info) }) {
                    Text("Update now", color = TextMain)
                }
                is UpdateState.Downloading -> TextButton(onClick = { downloadJob?.cancel() }) {
                    Text("Cancel download", color = DangerRed)
                }
                is UpdateState.Ready -> TextButton(onClick = {
                    installApk(context, s.file).fold(
                        onSuccess = { started ->
                            if (!started) {
                                state = UpdateState.Ready(
                                    s.file,
                                    "Allow \"Install unknown apps\" for Astra Player, return here, and tap Install."
                                )
                            }
                        },
                        onFailure = { err ->
                            state = UpdateState.Error(err.message ?: "Could not start installer.")
                        }
                    )
                }) { Text("Install", color = TextMain) }
                is UpdateState.Error -> TextButton(onClick = { check() }) {
                    Text("Retry", color = TextMain)
                }
                is UpdateState.UpToDate -> TextButton(onClick = { check() }) {
                    Text("Check again", color = TextMain)
                }
                else -> {}
            }
        },
        dismissButton = {
            TextButton(onClick = {
                downloadJob?.cancel()
                onDismiss()
            }) { Text("Close", color = TextMuted) }
        }
    )
}
