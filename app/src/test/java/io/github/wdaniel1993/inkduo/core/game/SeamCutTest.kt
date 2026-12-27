package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cutting a pen stroke at the vertical seam of Two Halves: the crossing point ends the piece. */
class SeamCutTest {

    private val seam = 500f
    private fun stroke(vararg pts: Pair<Float, Float>) =
        Stroke(pts.map { (x, y) -> InkPoint(x, y, 1f) })

    private fun alongTheSeam(piece: Stroke): Boolean = piece.points.zipWithNext().any { (a, b) ->
        Math.abs(a.x - seam) < 0.01f && Math.abs(b.x - seam) < 0.01f && Math.abs(a.y - b.y) > 1f
    }

    @Test
    fun aStrokeCrossingOnceEndsAtTheComputedCrossingPoint() {
        val pieces = SeamCut.cut(stroke(300f to 100f, 700f to 300f), seam, keepLeft = true)
        assertEquals(1, pieces.size)
        val pts = pieces[0].points
        assertEquals(300f, pts.first().x, 0.01f)
        // Crossing at x = 500 is halfway along: y = 200.
        assertEquals(500f, pts.last().x, 0.01f)
        assertEquals(200f, pts.last().y, 0.5f)
        assertTrue("nothing beyond the seam", pts.all { it.x <= seam + 0.01f })
        assertFalse("no segment runs along the seam", alongTheSeam(pieces[0]))
    }

    @Test
    fun aStrokeThatLeavesAndComesBackIsTwoPiecesAndNeverRunsAlongTheSeam() {
        val pieces = SeamCut.cut(stroke(400f to 100f, 700f to 200f, 800f to 500f, 300f to 600f), seam, keepLeft = true)
        assertEquals("the old minOf/maxOf cut made one vertical run; a real cut makes two pieces", 2, pieces.size)
        assertTrue(pieces.all { p -> p.points.all { it.x <= seam + 0.01f } })
        assertTrue(pieces.none { alongTheSeam(it) })
        // Each piece enters or leaves exactly once at the seam.
        assertEquals(seam, pieces[0].points.last().x, 0.01f)
        assertEquals(seam, pieces[1].points.first().x, 0.01f)
        assertEquals(400f, pieces[0].points.first().x, 0.01f)
        assertEquals(300f, pieces[1].points.last().x, 0.01f)
    }

    @Test
    fun owlKeepsTheRightHalfMirrored() {
        val pieces = SeamCut.cut(stroke(300f to 100f, 800f to 300f), seam, keepLeft = false)
        assertEquals(1, pieces.size)
        val pts = pieces[0].points
        assertEquals(seam, pts.first().x, 0.01f)
        assertEquals(800f, pts.last().x, 0.01f)
        assertTrue(pts.all { it.x >= seam - 0.01f })
        // y at the crossing: 100 + (300-100) * (500-300)/(800-300) = 180.
        assertEquals(180f, pts.first().y, 0.5f)
    }

    @Test
    fun aStrokeEntirelyInTheOwnHalfIsOneUntouchedPiece() {
        val original = stroke(100f to 100f, 200f to 200f, 300f to 150f)
        val pieces = SeamCut.cut(original, seam, keepLeft = true)
        assertEquals(1, pieces.size)
        assertEquals(original, pieces[0])
    }

    @Test
    fun aStrokeThatStaysOnTheOtherSideLeavesNothing() {
        assertTrue(SeamCut.cut(stroke(600f to 100f, 800f to 200f), seam, keepLeft = true).isEmpty())
    }

    @Test
    fun aStrokeStartingAtTheSeamAndLeavingAddsNoZeroLengthPiece() {
        // Pen starts at the seam, leaves, comes back exactly on the seam and stays: the left side
        // only holds ink from the return on, so there is one real piece and no empty one.
        val pieces = SeamCut.cut(stroke(500f to 100f, 700f to 300f, 500f to 500f, 300f to 600f), seam, keepLeft = true)
        assertEquals(1, pieces.size)
        assertTrue(pieces.none { alongTheSeam(it) })
        assertTrue("every piece has at least a segment", pieces.all { it.points.size >= 2 })
        assertEquals(500f, pieces[0].points.first().x, 0.01f)
        assertEquals(300f, pieces[0].points.last().x, 0.01f)
    }
}
