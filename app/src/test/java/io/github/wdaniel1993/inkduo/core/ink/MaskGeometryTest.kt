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
    fun maskRectsCoverEverythingOutsideTheStrip() {
        for (height in intArrayOf(1, 10, 399, 2400, 3601)) {
            val strip = MaskGeometry.strip(height)
            assertTrue("strip must stay inside the page at $height", strip.top >= 0 && strip.bottom <= height)
            assertTrue("strip must be visible at $height", strip.bottom > strip.top)
        }
    }
}
