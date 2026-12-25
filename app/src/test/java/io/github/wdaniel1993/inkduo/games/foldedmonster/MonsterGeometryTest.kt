package io.github.wdaniel1993.inkduo.games.foldedmonster

import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MonsterGeometryTest {

    private val height = 600f

    @Test
    fun theZonesSplitThePageIntoThreeEqualBands() {
        assertEquals(0f, MonsterGeometry.zone(0, height).top, 0.01f)
        assertEquals(200f, MonsterGeometry.zone(0, height).bottom, 0.01f)
        assertEquals(200f, MonsterGeometry.zone(1, height).top, 0.01f)
        assertEquals(400f, MonsterGeometry.zone(1, height).bottom, 0.01f)
        assertEquals(400f, MonsterGeometry.zone(2, height).top, 0.01f)
        assertEquals(600f, MonsterGeometry.zone(2, height).bottom, 0.01f)
    }

    @Test
    fun theAllowedBandAddsTheOverlapOnlyAtTheFoldsTheZoneTouches() {
        // Overlap is half the 5% strip = 15 px at 600: head reaches to 215, body 185..415, legs to 385.
        assertEquals(0f, MonsterGeometry.band(0, height).top, 0.01f)
        assertEquals(215f, MonsterGeometry.band(0, height).bottom, 0.01f)
        assertEquals(185f, MonsterGeometry.band(1, height).top, 0.01f)
        assertEquals(415f, MonsterGeometry.band(1, height).bottom, 0.01f)
        assertEquals(385f, MonsterGeometry.band(2, height).top, 0.01f)
        assertEquals(600f, MonsterGeometry.band(2, height).bottom, 0.01f)
    }

    @Test
    fun theStripShownIsTheFoldAboveThePart() {
        assertNull("the head has no fold above it", MonsterGeometry.foldAbove(0, 600))
        assertEquals(MaskGeometry.Strip(185, 215), MonsterGeometry.foldAbove(1, 600))
        assertEquals(MaskGeometry.Strip(385, 415), MonsterGeometry.foldAbove(2, 600))
    }

    @Test
    fun theBandContainsItsEdges() {
        val band = MonsterGeometry.band(1, height)
        assertEquals(true, band.top in band)
        assertEquals(true, band.bottom in band)
        assertEquals(false, band.top - 1f in band)
    }
}
