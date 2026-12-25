package io.github.wdaniel1993.inkduo.core.snap

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.TestInk.pt
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Pt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SnapTest {

    private val board = Area(0f, 0f, 300f, 300f) // 3 x 3 cells of 100 px

    @Test
    fun aStrokeInsideOneCellSnapsToThatCell() {
        val snap = Snap.cell(listOf(line(120f, 110f, 180f, 190f)), board, 3, 3, 0.6f)
        assertEquals(CellSnap(1, 1, 1f), snap)
    }

    @Test
    fun aMarkSplitAcrossCellsIsRejectedBelowSixtyPercent() {
        assertNull(Snap.cell(listOf(line(60f, 50f, 140f, 50f)), board, 3, 3, 0.6f))
    }

    @Test
    fun aMarkMostlyInOneCellIsAccepted() {
        // 80 px of 120 px of the stroke are in cell (1, 0): 67%.
        val snap = Snap.cell(listOf(line(20f, 150f, 140f, 150f)), board, 3, 3, 0.6f)
        assertNotNull(snap)
        assertEquals(1, snap!!.row)
        assertEquals(0, snap.col)
    }

    @Test
    fun multiStrokeMarksCountAsOneCell() {
        val x = listOf(line(110f, 110f, 190f, 190f), line(190f, 110f, 110f, 190f))
        val snap = Snap.cell(x, board, 3, 3, 0.6f)
        assertEquals(CellSnap(1, 1, 1f), snap)
    }

    @Test
    fun nearestReturnsTheClosestNodeWithinRange() {
        val nodes = listOf(Pt(0f, 0f), Pt(100f, 0f), Pt(0f, 100f))
        assertEquals(1, Snap.nearest(pt(104f, 3f), nodes, 20f))
        assertNull(Snap.nearest(pt(50f, 50f), nodes, 20f))
    }

    @Test
    fun clippedLengthIsZeroForASegmentOutsideTheRectangle() {
        assertEquals(0f, Snap.clippedLength(0f, 0f, 10f, 0f, 100f, 100f, 200f, 200f), 0f)
        assertEquals(100f, Snap.clippedLength(0f, 150f, 300f, 150f, 100f, 100f, 200f, 200f), 0.01f)
    }
}
