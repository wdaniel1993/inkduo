package io.github.wdaniel1993.inkduo.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import io.github.wdaniel1993.inkduo.app.boards.BoardPaints
import io.github.wdaniel1993.inkduo.app.boards.RacetrackPainter
import io.github.wdaniel1993.inkduo.core.TestInk.pt
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackState
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackTracks
import io.github.wdaniel1993.inkduo.games.racetrack.Track
import kotlin.math.hypot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The arrow that says which way the lap runs: a real arrow with a shaft and a head, beside the
 * road inside the loop next to the start line (or on the road just behind the line when the
 * infield has no room), pointing along the driving direction and never on top of a car or a
 * marked dot.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RacetrackArrowTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val tablet = Area(48f, 220f, 944f, 1180f)

    /** A pen-drawn ellipse round the grid centre, closed. */
    private fun drawnEllipse(rx: Float, ry: Float, n: Int = 48, cx: Float = 10f, cy: Float = 13f): Stroke {
        val s = Racetrack.cell(tablet)
        val o = Racetrack.origin(tablet)
        return Stroke((0..n).map { i ->
            val a = Math.toRadians(-90.0 + 360.0 * i / n)
            pt(o.x + (cx + rx * Math.cos(a).toFloat()) * s, o.y + (cy + ry * Math.sin(a).toFloat()) * s)
        })
    }

    /** A drawn loop whose two legs are only five cells apart: the infield is one cell high, no room for the arrow. */
    private val narrow = Track(listOf(Pt(4f, 3f), Pt(16f, 3f), Pt(16f, 8f), Pt(4f, 8f)), start = Pt(10f, 3f))

    private fun drawnTracks(): List<Track> {
        val fit = (Racetrack.trackFromStrokes(tablet, listOf(drawnEllipse(7f, 9f))) as? MoveResult.Accepted<*>)?.move as? Track
        assertNotNull("a pen-drawn ellipse is a track", fit)
        return listOf(fit!!)
    }

    private fun segmentDistance(p: Pt, a: Pt, b: Pt): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }

    private fun outlineDistance(p: Pt, poly: List<Pt>): Float {
        var best = Float.MAX_VALUE
        for (i in poly.indices) best = minOf(best, segmentDistance(p, poly[i], poly[(i + 1) % poly.size]))
        return best
    }

    private fun inside(p: Pt, poly: List<Pt>): Boolean {
        var hit = false
        var j = poly.size - 1
        for (i in poly.indices) {
            val a = poly[i]
            val b = poly[j]
            if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) hit = !hit
            j = i
        }
        return hit
    }

    /** Distance from a dot centre to the arrow: 0 when the dot lies inside the arrow. */
    private fun gapToArrow(dot: Pt, arrow: List<Pt>): Float =
        if (inside(dot, arrow)) 0f else outlineDistance(dot, arrow)

    @Test
    fun theArrowIsARealArrowWithAShaftPointingTheWayTheLapRuns() {
        for (track in RacetrackTracks.ready + drawnTracks()) {
            val arrow = Racetrack.directionArrow(track)
            assertFalse("${track.start} has room inside the loop for the arrow", arrow.onRoad)
            val o = arrow.outline
            assertTrue("the arrow is a shaft with a head: ${o.size} points", o.size == 7)
            val u = track.startLine.normal
            fun along(p: Pt): Float = p.x * u.x + p.y * u.y
            val tip = o[3]
            assertTrue("the tip is the furthest point along the lap", o.withIndex().all { it.index == 3 || along(it.value) < along(tip) - 0.5f })
            val headWidth = hypot(o[2].x - o[4].x, o[2].y - o[4].y)
            val shaftWidth = hypot(o[0].x - o[6].x, o[0].y - o[6].y)
            assertTrue("the head ($headWidth) is clearly wider than the shaft ($shaftWidth)", headWidth >= shaftWidth * 2f)
            val shaftLength = hypot(o[0].x - o[1].x, o[0].y - o[1].y)
            assertTrue("a shaft at least a cell long: $shaftLength", shaftLength >= 1.2f)
            for (p in o) {
                assertTrue("the arrow lies off the road: ${Racetrack.distanceTo(track, p)}", Racetrack.distanceTo(track, p) > Racetrack.ROAD_HALF + 0.1f)
                assertTrue("the arrow lies inside the loop at $p", inside(p, track.centre))
            }
        }
    }

    @Test
    fun theArrowNeverCoversACarOrAMarkedDot() {
        for (track in RacetrackTracks.ready + drawnTracks()) {
            val arrow = Racetrack.directionArrow(track).outline
            // The start, then a run of ordinary moves: a car dot needs 0.75 cells clear (its ring is
            // 0.6), a marked dot 0.4.
            var state: RacetrackState = Racetrack.start(tablet, track)
            for (step in 0 until 4) {
                for (player in 0..1) {
                    val car = state.car(player)
                    val carDot = Pt(car.x.toFloat(), car.y.toFloat())
                    val gap = gapToArrow(carDot, arrow)
                    assertTrue(
                        "step $step: the arrow keeps clear of player $player's car at $carDot (gap $gap)",
                        gap > 0.72f,
                    )
                    for (m in Racetrack.moves(state, player)) {
                        assertTrue(
                            "step $step: the arrow keeps clear of the marked dot (${m.x}, ${m.y})",
                            gapToArrow(Pt(m.x.toFloat(), m.y.toFloat()), arrow) > 0.4f,
                        )
                    }
                }
                val next = Racetrack.moves(state, state.turn).firstOrNull() ?: break
                state = Racetrack.play(state, next) ?: break
            }
        }
    }

    @Test
    fun theInfieldArrowClearsEveryDotOnTheRoadOnAnyTrack() {
        // Two legs 6.15 cells apart leave a 2.15-cell strip of infield: too tight for the arrow to
        // stay 0.6 cells clear of a car dot on either band, so it must fall back to the road
        // (review counterexample: a marked dot came 0.47 cells from the infield arrow).
        val tight = Track(listOf(Pt(2f, 3.65f), Pt(18f, 3.65f), Pt(18f, 9.8f), Pt(2f, 9.8f)), start = Pt(10f, 3.65f))
        for (track in listOf(tight) + RacetrackTracks.ready + drawnTracks()) {
            val arrow = Racetrack.directionArrow(track)
            if (arrow.onRoad) continue
            for (x in 0..20) for (y in 0..26) {
                val p = Pt(x.toFloat(), y.toFloat())
                if (Racetrack.distanceTo(track, p) > Racetrack.ROAD_HALF) continue
                val gap = gapToArrow(p, arrow.outline)
                assertTrue("the infield arrow keeps clear of the dot ($x, $y) on $track: gap $gap", gap > 0.6f)
            }
        }
        assertTrue("a 2.15-cell infield has no room for the arrow", Racetrack.directionArrow(tight).onRoad)
    }

    @Test
    fun thePaintedArrowInkNeverLandsOnACarOrAMarkedDot() {
        val w = 1080
        val h = 1440
        val area = Area(0f, 0f, w.toFloat(), h.toFloat())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paints = BoardPaints(app.resources.displayMetrics.density, null, app)
        val track = RacetrackTracks.oval
        RacetrackPainter.directionArrow(canvas, track, area, paints)

        val state = Racetrack.start(area, track)
        val blockers = ArrayList<Pair<Pt, Float>>()
        for (player in 0..1) {
            val car = state.car(player)
            blockers.add(Pt(car.x.toFloat(), car.y.toFloat()) to 0.60f)
            for (m in Racetrack.moves(state, player)) blockers.add(Pt(m.x.toFloat(), m.y.toFloat()) to 0.30f)
        }
        val outline = Racetrack.directionArrow(track).outline
        var dark = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (bitmap.getPixel(x, y) != Color.WHITE) {
                    dark++
                    val g = Racetrack.gridPoint(area, Pt(x.toFloat(), y.toFloat()))
                    for ((dot, reach) in blockers) {
                        val d = hypot(g.x - dot.x, g.y - dot.y)
                        assertTrue("arrow ink at $g is under dot $dot (gap $d < $reach)", d >= reach - 0.02f)
                    }
                    assertTrue("every dark pixel is on the arrow", inside(g, outline) || outlineDistance(g, outline) < 0.1f)
                }
            }
        }
        assertTrue("the arrow is drawn: $dark dark pixels", dark > 400)
    }

    @Test
    fun theArrowGoesOnTheRoadBehindTheLineWhenTheInfieldHasNoRoom() {
        val arrow = Racetrack.directionArrow(narrow)
        assertTrue("a one-cell infield has no room, so the arrow goes on the road", arrow.onRoad)
        val o = arrow.outline
        val tre = narrow.startLine
        val u = tre.normal
        var tipAlong = -Float.MAX_VALUE
        var tailAlong = Float.MAX_VALUE
        for (p in o) {
            assertTrue("on the road: ${Racetrack.distanceTo(narrow, p)}", Racetrack.distanceTo(narrow, p) <= Racetrack.ROAD_HALF + 0.02f)
            val side = tre.side(p.x, p.y)
            assertTrue("behind the line: $side", side < -0.5f)
            val a = p.x * u.x + p.y * u.y
            tipAlong = maxOf(tipAlong, a)
            tailAlong = minOf(tailAlong, a)
        }
        assertTrue("the arrow still points forward along the lap", tipAlong - tailAlong >= 2f)
        val state = Racetrack.start(tablet, narrow)
        for (player in 0..1) {
            val car = state.car(player)
            assertTrue("clear of the start cars", gapToArrow(Pt(car.x.toFloat(), car.y.toFloat()), o) > 0.75f)
            for (m in Racetrack.moves(state, player)) {
                assertTrue(
                    "clear of the first marked dots (${m.x}, ${m.y})",
                    gapToArrow(Pt(m.x.toFloat(), m.y.toFloat()), o) > 0.4f,
                )
            }
        }
    }
}
