package com.satobii.player

import com.satobii.player.updater.isNewerVersion
import com.satobii.player.updater.parseSha256FromText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionCompareTest {

    @Test
    fun newerVersion_basicComparisons() {
        assertTrue(isNewerVersion("1.4", "1.3"))
        assertTrue(isNewerVersion("v2.0", "1.9.9"))
        assertTrue(isNewerVersion("1.3.1", "1.3"))
        assertTrue(isNewerVersion("1.10", "1.2"))
    }

    @Test
    fun newerVersion_equalOrOlder() {
        assertFalse(isNewerVersion("1.3", "1.3"))
        assertFalse(isNewerVersion("v1.3.0", "1.3"))
        assertFalse(isNewerVersion("1.2.9", "1.3"))
        assertFalse(isNewerVersion("0.9", "1.0"))
    }

    @Test
    fun parseSha256_extractsHashFromCommonFormats() {
        val sample = "a".repeat(64)
        assertEquals(sample, parseSha256FromText(sample))
        assertEquals(sample, parseSha256FromText("sha256:${sample.uppercase()}"))
        assertEquals(sample, parseSha256FromText("$sample  app-release.apk\n"))
        assertEquals(sample, parseSha256FromText("SHA-256: $sample"))
    }

    @Test
    fun parseSha256_rejectsInvalidStrings() {
        assertNull(parseSha256FromText(""))
        assertNull(parseSha256FromText("not-a-checksum"))
        assertNull(parseSha256FromText("a".repeat(32)))
    }
}
