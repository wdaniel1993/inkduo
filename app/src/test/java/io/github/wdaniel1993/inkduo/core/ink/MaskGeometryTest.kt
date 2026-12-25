package io.github.wdaniel1993.inkduo.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaskGeometryTest {

    @Test
    fun stripIsCentredAndFivePercentTall() {
        val strip = MaskGeometry.strip(1000)
        assertEquals(50, strip.bottom - strip.top)
        assertEquals(475, strip.top)
        assertEquals(525, strip.bottom)
    }

    @Test
    fun bandRoundsToTheNearestPixel() {
        // 399 * 5% = 19.95 -> 20 px (truncation gave 19); 39 * 5% = 1.95 -> 2 px (not 1).
        val tall = MaskGeometry.strip(399)
        assertEquals(20, tall.bottom - tall.top)
        assertEquals(189, tall.top)
        assertEquals(2, MaskGeometry.strip(39).let { it.bottom - it.top })
    }

    @Test
    fun stripHasAtLeastOneRowAndStaysInsideThePage() {
        for (height in intArrayOf(1, 2, 10, 39, 399, 2400, 3601)) {
            val strip = MaskGeometry.strip(height)
            assertTrue("strip inside the page at $height", strip.top >= 0 && strip.bottom <= height)
            assertTrue("strip non-empty at $height", strip.bottom > strip.top)
        }
    }

    @Test
    fun zeroAndNegativeHeightsHaveNoStrip() {
        assertEquals(MaskGeometry.Strip(0, 0), MaskGeometry.strip(0))
        assertEquals(MaskGeometry.Strip(0, 0), MaskGeometry.strip(-10))
    }
}
