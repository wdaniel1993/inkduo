package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/**
 * Scribble to erase: a tight back-and-forth zigzag is recognised at any angle and with dense
 * pen sampling; shading, hatching, fur flicks and smooth curves stay ordinary ink.
 */
class ScribbleEraseTest {

    @Test
    fun aTightZigzagBackAndForthIsAScribble() {
        // A rub along a line: six sweeps of ~29 dp each, drifting 8 dp per sweep.
        val zigzag = zigzag(100f, 100f, 128f, sweeps = 6, drift = 8f, step = 4f)
        assertTrue("a tight zigzag is a scribble", ScribbleErase.isScribble(zigzag, 1f))
        assertTrue(
            "the same stroke on the tablet's 1.875 density",
            ScribbleErase.isScribble(scaled(zigzag, 1.875f), 1.875f),
        )
    }

    @Test
    fun aZigzagAtAnyAngleIsAScribble() {
        // The same gesture tilted 35 degrees (a diagonal rub over a diagonal line).
        val zigzag = zigzag(200f, 300f, 328f, sweeps = 6, drift = 8f, step = 4f, angle = Math.toRadians(35.0))
        assertTrue("rotation does not matter", ScribbleErase.isScribble(zigzag, 1f))
    }

    @Test
    fun cornerOnlySamplesWithJitterStillCount() {
        val pts = (0..6).map { s ->
            val x = 100f + s * 10f
            val y = if (s % 2 == 0) 100f else 150f
            Pair(x + (if (s % 3 == 0) 1.5f else -1f), y)
        }
        assertTrue(ScribbleErase.isScribble(stroke(pts), 1f))
    }

    @Test
    fun hatchingAcrossAShapeIsNotAScribble() {
        // Shading with back-and-forth hatch lines 120 dp long: a real gesture, but not tight.
        val hatch = zigzag(100f, 100f, 220f, sweeps = 6, drift = 14f, step = 6f)
        assertFalse("long hatch sweeps stay ink", ScribbleErase.isScribble(hatch, 1f))
    }

    @Test
    fun furFlicksWithTooFewTurnsStayInk() {
        // Fur: two short flicks (three legs) — zigzag shaped but too few turns.
        val fur = zigzag(100f, 100f, 124f, sweeps = 3, drift = 6f, step = 4f)
        assertFalse("fur flicks stay ink", ScribbleErase.isScribble(fur, 1f))
    }

    @Test
    fun aShortTinyRubIsNotEnough() {
        // Five sweeps of ~18 dp = ~90 dp of path: under the deliberate-movement floor.
        val tiny = zigzag(100f, 100f, 118f, sweeps = 5, drift = 2f, step = 3f)
        assertFalse("too short to be a scrub", ScribbleErase.isScribble(tiny, 1f))
    }

    @Test
    fun oneLongSweepInTheMidstBreaksTheTightness() {
        val pts = listOf(
            Pair(100f, 100f), Pair(100f, 124f), Pair(100f, 96f), Pair(100f, 128f),
            Pair(100f, 200f), // a 72 dp sweep
            Pair(100f, 96f), Pair(100f, 126f), Pair(100f, 98f),
        )
        assertFalse("one long leg is not a tight scribble", ScribbleErase.isScribble(stroke(pts), 1f))
    }

    @Test
    fun linesCurvesAndLoopsStayInk() {
        assertFalse("a straight line", ScribbleErase.isScribble(stroke(listOf(Pair(10f, 10f), Pair(400f, 40f))), 1f))
        // A one-point stroke cannot be a scribble.
        assertFalse("one point", ScribbleErase.isScribble(stroke(listOf(Pair(10f, 10f))), 1f))
        // A round loop (a drawn head): smooth turning, no turn back.
        val loop = (0..60).map {
            val a = Math.PI * 2 * it / 60.0
            Pair((300 + 60 * cos(a)).toFloat(), (300 + 60 * sin(a)).toFloat())
        }
        assertFalse("a loop is not a scribble", ScribbleErase.isScribble(stroke(loop), 1f))
        // A wavy line: gentle turns, never 110 degrees back.
        val wave = (0..80).map { Pair(40f + it * 6f, 300f + 24f * sin(it * 0.28).toFloat()) }
        assertFalse("a wavy line is not a scribble", ScribbleErase.isScribble(stroke(wave), 1f))
    }

    // ---------- helpers ----------

    @Test
    fun aZigzagThatReallyCrossesALineThreeTimesIsScribbledOut() {
        val outline = Stroke(listOf(InkPoint(100f, 200f, 1f), InkPoint(400f, 200f, 1f)))
        // A rub that goes back and forth across the line: every sweep crosses it.
        val pts = (0..24).map { i -> InkPoint(150f + i * 8f, if (i % 2 == 0) 170f else 230f, 1f) }
        val across = Stroke(pts)
        assertTrue("crosses the line at least three times, got ${StrokeHit.crossings(across, listOf(outline))} pts=${across.points.size}", StrokeHit.crossings(across, listOf(outline)) >= 3)
        val tools = LineTools()
        tools.startTurn(0, 1)
        tools.add(InkLine(listOf(outline), 0, 1))
        assertTrue("the scribble erases the crossed line", tools.erase(across, 24f, ScribbleErase.MIN_CROSSINGS))
        assertTrue("the line is gone", tools.lines.isEmpty())
    }

    @Test
    fun shortDenseFurAlongAnOutlineStaysInkAndTheOutlineStays() {
        val outline = Stroke(listOf(InkPoint(100f, 200f, 1f), InkPoint(400f, 200f, 1f)))
        // Short dense fur: a tight zigzag running along the outline, 6 to 20 px above it, never across.
        val pts = (0..20).map { i -> InkPoint(120f + i * 5f, if (i % 2 == 0) 180f else 194f, 1f) }
        val fur = Stroke(pts)
        assertEquals0(StrokeHit.crossings(fur, listOf(outline)))
        val tools = LineTools()
        tools.startTurn(0, 1)
        tools.add(InkLine(listOf(outline), 0, 1))
        assertFalse("being close is not enough: no erase without three crossings", tools.erase(fur, 24f, ScribbleErase.MIN_CROSSINGS))
        org.junit.Assert.assertEquals("the outline stays", 1, tools.lines.size)
        assertTrue("the fur was not erased either, so it stays ink", tools.lines.single().pieces.contains(outline))
    }

    private fun assertEquals0(n: Int) = org.junit.Assert.assertEquals("the fur runs along the outline, not across it", 0, n)

    private fun stroke(pts: List<Pair<Float, Float>>): Stroke = Stroke(pts.map { InkPoint(it.first, it.second, 1f) })

    private fun scaled(stroke: Stroke, k: Float): Stroke =
        Stroke(stroke.points.map { InkPoint(it.x * k, it.y * k, it.pressure) })

    /**
     * A back-and-forth zigzag between y=[topY] and y=[bottomY], advancing [drift] per sweep,
     * sampled every [step] units along the way, optionally tilted by [angle] about its start.
     */
    private fun zigzag(
        startX: Float,
        topY: Float,
        bottomY: Float,
        sweeps: Int,
        drift: Float,
        step: Float,
        angle: Double = 0.0,
    ): Stroke {
        val raw = ArrayList<Pair<Float, Float>>()
        for (s in 0 until sweeps) {
            val x0 = startX + s * drift
            val from = if (s % 2 == 0) topY else bottomY
            val to = if (s % 2 == 0) bottomY else topY
            val segs = maxOf(1, ceil(kotlin.math.abs(to - from) / step).toInt())
            for (j in 1..segs) raw.add(Pair(x0, from + (to - from) * j / segs))
        }
        val c = cos(angle).toFloat()
        val sn = sin(angle).toFloat()
        val rotated = raw.map { (x, y) ->
            Pair(startX + (x - startX) * c - (y - topY) * sn, topY + (x - startX) * sn + (y - topY) * c)
        }
        return stroke(rotated)
    }
}
