package io.github.wdaniel1993.inkduo.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MaskGeometryTest {

    @Test
    fun foldsSitAtOneThirdAndTwoThirdsOfThePage() {
        assertEquals(200, MaskGeometry.foldRow(600, 1))
        assertEquals(400, MaskGeometry.foldRow(600, 2))
    }

    @Test
    fun theStripIsCentredOnItsFoldAndFivePercentTall() {
        // 600 px page: fold 1 at row 200, strip 30 px tall -> 185..215; fold 2 at 400 -> 385..415.
        assertEquals(MaskGeometry.Strip(185, 215), MaskGeometry.foldStrip(600, 1))
        assertEquals(MaskGeometry.Strip(385, 415), MaskGeometry.foldStrip(600, 2))
    }

    @Test
    fun theBandRoundsToTheNearestPixel() {
        // 399 * 5% = 19.95 -> 20 px (truncation gave 19); 39 * 5% = 1.95 -> 2 px (not 1).
        assertEquals(20, MaskGeometry.foldStrip(399, 1).let { it.bottom - it.top })
        assertEquals(2, MaskGeometry.foldStrip(39, 1).let { it.bottom - it.top })
    }

    @Test
    fun everyStripStaysInsideThePageAndIsNonEmpty() {
        for (height in intArrayOf(1, 2, 10, 39, 399, 600, 2400, 3601)) {
            for (fold in 1..2) {
                val strip = MaskGeometry.foldStrip(height, fold)
                assertTrue("strip inside the page at $height fold $fold", strip.top >= 0 && strip.bottom <= height)
                assertTrue("strip non-empty at $height fold $fold", strip.bottom > strip.top)
            }
            assertTrue("fold 1 above fold 2 at $height", MaskGeometry.foldRow(height, 1) <= MaskGeometry.foldRow(height, 2))
        }
    }

    @Test
    fun zeroHeightsAndInvalidFoldsHaveNoStrip() {
        assertEquals(MaskGeometry.Strip(0, 0), MaskGeometry.foldStrip(0, 1))
        assertEquals(MaskGeometry.Strip(0, 0), MaskGeometry.foldStrip(-10, 2))
        assertEquals(MaskGeometry.Strip(0, 0), MaskGeometry.foldStrip(600, 0))
        assertEquals(MaskGeometry.Strip(0, 0), MaskGeometry.foldStrip(600, 3))
    }
}
