package com.satobii.player

import androidx.media3.common.PlaybackException
import com.satobii.player.player.MAX_AUTO_PLAYBACK_RETRIES
import com.satobii.player.player.classifyPlaybackErrorCode
import com.satobii.player.player.formatSpeedLabel
import com.satobii.player.player.shouldRetryPlayback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackErrorClassifierTest {

    @Test
    fun permanentErrors_neverAutoRetry() {
        val unsupported = classifyPlaybackErrorCode(PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)
        assertTrue(unsupported.isPermanent)
        assertFalse(shouldRetryPlayback(unsupported, attemptsSoFar = 0))

        val missing = classifyPlaybackErrorCode(PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND)
        assertTrue(missing.isPermanent)
        assertFalse(shouldRetryPlayback(missing, attemptsSoFar = 0))

        val malformed = classifyPlaybackErrorCode(PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED)
        assertTrue(malformed.isPermanent)
        assertFalse(shouldRetryPlayback(malformed, attemptsSoFar = 0))
    }

    @Test
    fun transientErrors_retryUpToLimitThenStop() {
        val transient = classifyPlaybackErrorCode(PlaybackException.ERROR_CODE_DECODER_INIT_FAILED)
        assertFalse(transient.isPermanent)
        assertTrue(shouldRetryPlayback(transient, attemptsSoFar = 0))
        assertTrue(shouldRetryPlayback(transient, attemptsSoFar = MAX_AUTO_PLAYBACK_RETRIES - 1))
        assertFalse(shouldRetryPlayback(transient, attemptsSoFar = MAX_AUTO_PLAYBACK_RETRIES))
    }

    @Test
    fun formatSpeedLabel_displaysExpectedFormat() {
        assertEquals("0.5x", formatSpeedLabel(0.5f))
        assertEquals("1.0x", formatSpeedLabel(1.0f))
        assertEquals("1.25x", formatSpeedLabel(1.25f))
        assertEquals("2.0x", formatSpeedLabel(2.0f))
    }
}
