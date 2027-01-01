package io.github.wdaniel1993.inkduo.games.foldedmonster

import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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

    @Test
    fun theAllowedBandEndsExactlyAtTheVisibleStripRows() {
        // 829 is an odd height where float thirds and whole-pixel strips disagree.
        val page = 829
        val h = page.toFloat()
        assertEquals(MaskGeometry.foldStrip(page, 1).bottom.toFloat(), MonsterGeometry.band(0, h).bottom, 0f)
        assertEquals(MaskGeometry.foldStrip(page, 1).top.toFloat(), MonsterGeometry.band(1, h).top, 0f)
        assertEquals(MaskGeometry.foldStrip(page, 2).bottom.toFloat(), MonsterGeometry.band(1, h).bottom, 0f)
        assertEquals(MaskGeometry.foldStrip(page, 2).top.toFloat(), MonsterGeometry.band(2, h).top, 0f)
    }

    @Test
    fun theThreeZonesShareTheWholeHeightBetweenCardsAndButtons() {
        val h = 1200f
        val zones = (0 until MonsterGeometry.ZONES).map { MonsterGeometry.zone(it, h) }
        assertEquals("the head starts at the top", 0f, zones.first().top)
        assertEquals("the legs end at the bottom", h, zones.last().bottom)
        for (i in 0 until zones.size - 1) {
            assertEquals("zone $i meets zone ${i + 1} with no gap", zones[i].bottom, zones[i + 1].top)
        }
        for (z in zones) assertTrue("each zone is a third", kotlin.math.abs((z.bottom - z.top) - h / 3f) < 0.01f)
    }

    @Test
    fun aMonsterFittedIntoAnotherWindowKeepsItsZonesAndFoldsAtItsOwnTop() {
        // A 600 x 600 area that sits 100 px down the board (a fitted restore from a wide window).
        val area = io.github.wdaniel1993.inkduo.core.game.Area(50f, 100f, 650f, 700f)
        assertEquals("the head starts at the area's top", 100f, MonsterGeometry.zone(0, area).top, 0.01f)
        assertEquals(300f, MonsterGeometry.zone(0, area).bottom, 0.01f)
        assertEquals("the body follows the head", 300f, MonsterGeometry.zone(1, area).top, 0.01f)
        assertEquals("the legs end at the area's bottom", 700f, MonsterGeometry.zone(2, area).bottom, 0.01f)
        assertEquals("the head band reaches the fold at the offset", 315f, MonsterGeometry.band(0, area).bottom, 0.01f)
        assertEquals("the body band starts at the fold at the offset", 285f, MonsterGeometry.band(1, area).top, 0.01f)
        assertEquals("the visible strip sits at the offset rows", MaskGeometry.Strip(285, 315), MonsterGeometry.foldAbove(1, area))
        assertEquals(MaskGeometry.Strip(485, 515), MonsterGeometry.foldAbove(2, area))
        assertNull("the head has no fold above it", MonsterGeometry.foldAbove(0, area))
    }

    @Test
    fun aPhoneOutlinesAllThreeZonesAndATabletOnlyTheActiveOne() {
        assertEquals("phone, head active: the other two carry the fold outline", listOf(1, 2), MonsterGeometry.outlinedZones(narrow = true, active = 0))
        assertEquals("phone, body active", listOf(0, 2), MonsterGeometry.outlinedZones(narrow = true, active = 1))
        assertEquals("phone, legs active", listOf(0, 1), MonsterGeometry.outlinedZones(narrow = true, active = 2))
        assertEquals("phone, nothing active (handover)", listOf(0, 1, 2), MonsterGeometry.outlinedZones(narrow = true, active = -1))
        assertTrue("tablet: no extra outlines", MonsterGeometry.outlinedZones(narrow = false, active = 0).isEmpty())
    }
}
