package com.satobii.player.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.satobii.player.data.formatBytes
import com.satobii.player.data.formatDuration
import com.satobii.player.gallery.displayRelativeFolder
import com.satobii.player.model.VideoEntry
import com.satobii.player.theme.SurfaceDark
import com.satobii.player.theme.TextMain
import com.satobii.player.theme.TextMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MediaInfoDialog(
    entry: VideoEntry,
    onDismiss: () -> Unit
) {
    val dateText = remember(entry.dateAdded) {
        if (entry.dateAdded > 0L) {
            val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
            fmt.format(Date(entry.dateAdded * 1000L))
        } else {
            "Unknown"
        }
    }
    val locationText = remember(entry.dataPath, entry.relativePath) {
        when {
            entry.dataPath.isNotBlank() -> displayRelativeFolder(entry.dataPath)
            entry.relativePath.isNotBlank() -> entry.relativePath.trimEnd('/') + "/" + entry.name
            else -> entry.album
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        title = {
            Text(
                text = "Media info",
                color = TextMain,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InfoRow("Name", entry.name)
                InfoRow("Type", if (entry.isVideo) "Video" else "Photo")
                InfoRow("Album", entry.album)
                InfoRow("Size", formatBytes(entry.size))
                if (entry.isVideo && entry.duration > 0L) {
                    InfoRow("Duration", formatDuration(entry.duration))
                }
                if (entry.width > 0 && entry.height > 0) {
                    InfoRow("Resolution", "${entry.width} × ${entry.height}")
                }
                if (entry.mimeType.isNotBlank()) {
                    InfoRow("Format", entry.mimeType)
                }
                InfoRow("Date added", dateText)
                InfoRow("Location", locationText)
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = TextMain)
            }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 13.sp,
            modifier = Modifier.width(92.dp)
        )
        Text(
            text = value,
            color = TextMain,
            fontSize = 13.sp,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
