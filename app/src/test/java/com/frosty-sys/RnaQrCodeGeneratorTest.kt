package com.frostysys.ui.tv

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RnaQrCodeGeneratorTest {

    private fun assertFinderPattern(qr: RnaQrCodeGenerator.QrMatrix, topX: Int, topY: Int) {
        for (dy in 0 until 7) {
            for (dx in 0 until 7) {
                val dist = maxOf(kotlin.math.abs(dx - 3), kotlin.math.abs(dy - 3))
                val expectedDark = dist != 2
                assertEquals(
                    "Finder mismatch at ($topX+$dx, $topY+$dy)",
                    expectedDark,
                    qr.get(topX + dx, topY + dy)
                )
            }
        }
    }

    @Test
    fun qrCodeFinderAndTimingPatternsValidForCompanionUrl() {
        val url = "http://192.168.1.105:49215/?pin=4105"
        val qr = RnaQrCodeGenerator.encode(url)
        assertTrue("Expected at least version 2 (25x25)", qr.size >= 25)
        assertFinderPattern(qr, 0, 0)
        assertFinderPattern(qr, qr.size - 7, 0)
        assertFinderPattern(qr, 0, qr.size - 7)

        // Separators around top-left finder
        for (i in 0..7) {
            assertFalse(qr.get(7, i))
            assertFalse(qr.get(i, 7))
        }

        // Timing patterns
        for (i in 8 until qr.size - 8) {
            val expectedDark = i % 2 == 0
            assertEquals(expectedDark, qr.get(i, 6))
            assertEquals(expectedDark, qr.get(6, i))
        }

        // Dark module
        assertTrue(qr.get(8, qr.size - 8))
    }

    @Test
    fun qrCodeHandlesShortAndLongUrls() {
        val v1 = RnaQrCodeGenerator.encode("http://1.2.3.4")
        assertEquals(21, v1.size)

        val v7 = RnaQrCodeGenerator.encode("http://192.168.100.200:49215/?pin=8200&extra=" + "x".repeat(85))
        assertTrue(v7.size >= 45)
        assertFinderPattern(v7, 0, 0)
        assertFinderPattern(v7, v7.size - 7, 0)
        assertFinderPattern(v7, 0, v7.size - 7)
    }
}
