package com.satobii.player

import com.satobii.player.data.PreferencesRepository
import com.satobii.player.data.formatBytes
import com.satobii.player.data.formatDuration
import com.satobii.player.gallery.sanitizeFolderName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaUtilsTest {

    @Test
    fun sanitizeFolderName_stripsInvalidCharacters() {
        assertEquals("Holiday 2026", sanitizeFolderName("  Holiday: *2026?  "))
        assertEquals("Trip", sanitizeFolderName("...Trip/..."))
        assertEquals("", sanitizeFolderName("<>:\"/\\|?*"))
    }

    @Test
    fun formatDuration_handlesMinutesAndHours() {
        assertEquals("00:00", formatDuration(0L))
        assertEquals("00:45", formatDuration(45_000L))
        assertEquals("02:05", formatDuration(125_000L))
        assertEquals("1:01:01", formatDuration(3_661_000L))
    }

    @Test
    fun formatBytes_scalesUnits() {
        assertEquals("500 B", formatBytes(500L))
        assertEquals("12 KB", formatBytes(12_345L))
        assertEquals("2.5 MB", formatBytes(2_500_000L))
        assertEquals("1.2 GB", formatBytes(1_200_000_000L))
    }

    @Test
    fun syntheticAlbumId_isNegativeAndCaseInsensitive() {
        val id1 = PreferencesRepository.computeSyntheticAlbumId("/storage/emulated/0/Pictures/Holiday/")
        val id2 = PreferencesRepository.computeSyntheticAlbumId("/storage/emulated/0/pictures/holiday")
        assertTrue(id1 < 0L)
        assertEquals(id1, id2)
    }
}
