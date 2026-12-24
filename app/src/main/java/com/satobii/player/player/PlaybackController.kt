package com.satobii.player.player

import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer

const val MAX_AUTO_PLAYBACK_RETRIES = 2

data class PlaybackErrorInfo(
    val userMessage: String,
    val isPermanent: Boolean,
    val errorCode: Int
)

/**
 * Pure error classification helper (unit-testable without ExoPlayer runtime).
 */
fun classifyPlaybackErrorCode(errorCode: Int, rawMessage: String? = null): PlaybackErrorInfo {
    return when (errorCode) {
        PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
        PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES ->
            PlaybackErrorInfo(
                userMessage = "This video format or codec is not supported by your device.",
                isPermanent = true,
                errorCode = errorCode
            )
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ->
            PlaybackErrorInfo(
                userMessage = "This video file appears corrupted or uses an unsupported container.",
                isPermanent = true,
                errorCode = errorCode
            )
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            PlaybackErrorInfo(
                userMessage = "Video file not found. It may have been moved or deleted.",
                isPermanent = true,
                errorCode = errorCode
            )
        PlaybackException.ERROR_CODE_IO_NO_PERMISSION ->
            PlaybackErrorInfo(
                userMessage = "Permission denied while reading this video file.",
                isPermanent = true,
                errorCode = errorCode
            )
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
            PlaybackErrorInfo(
                userMessage = "Failed to initialize hardware video decoder.",
                isPermanent = false,
                errorCode = errorCode
            )
        else -> {
            val detail = rawMessage?.takeIf { it.isNotBlank() }
            PlaybackErrorInfo(
                userMessage = if (detail != null) "Playback error: $detail" else "Unable to play this video.",
                isPermanent = false,
                errorCode = errorCode
            )
        }
    }
}

fun classifyPlaybackError(error: PlaybackException): PlaybackErrorInfo =
    classifyPlaybackErrorCode(error.errorCode, error.message)

fun shouldRetryPlayback(
    errorInfo: PlaybackErrorInfo,
    attemptsSoFar: Int,
    maxRetries: Int = MAX_AUTO_PLAYBACK_RETRIES
): Boolean {
    if (errorInfo.isPermanent) return false
    return attemptsSoFar < maxRetries
}

fun resolveDurationMs(player: ExoPlayer, fallbackDurationMs: Long): Long {
    val playerDur = player.duration
    return when {
        playerDur != C.TIME_UNSET && playerDur > 0L -> playerDur
        fallbackDurationMs > 0L -> fallbackDurationMs
        else -> 0L
    }
}

data class SelectableTrackOption(
    val trackGroup: TrackGroup,
    val trackIndex: Int,
    val label: String,
    val selected: Boolean
)

fun extractTrackOptions(tracks: Tracks, trackType: Int): List<SelectableTrackOption> {
    val result = mutableListOf<SelectableTrackOption>()
    var counter = 1
    for (group in tracks.groups) {
        if (group.type != trackType) continue
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            val fmt = group.getTrackFormat(i)
            val baseLabel = buildList {
                fmt.label?.takeIf { it.isNotBlank() }?.let { add(it) }
                fmt.language?.takeIf { it.isNotBlank() && it != "und" }?.let { add(it.uppercase()) }
                if (trackType == C.TRACK_TYPE_AUDIO && fmt.channelCount > 0) {
                    add("${fmt.channelCount}ch")
                }
            }.joinToString(" · ")
            val finalLabel = baseLabel.ifBlank {
                if (trackType == C.TRACK_TYPE_AUDIO) "Audio $counter" else "Subtitle $counter"
            }
            result += SelectableTrackOption(
                trackGroup = group.mediaTrackGroup,
                trackIndex = i,
                label = finalLabel,
                selected = group.isTrackSelected(i)
            )
            counter++
        }
    }
    return result
}

val PLAYBACK_SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)

fun formatSpeedLabel(speed: Float): String {
    return if (speed % 1f == 0f) "${speed.toInt()}.0x" else "${speed}x"
}
