package io.github.wdaniel1993.inkduo.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import io.github.wdaniel1993.inkduo.app.boards.BoardPaints
import io.github.wdaniel1993.inkduo.app.boards.RacetrackPainter
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackTracks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The arrow that says which way the lap runs: a point along the lap follows the centreline
 * forward of the start line on every ready track, and the arrow itself is ink on the road just
 * past the line — never behind it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RacetrackArrowTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun aPointAlongIsForwardOfTheStartLineAndOnTheRoad() {
        for (track in RacetrackTracks.ready) {
            val line = track.startLine
            for (cells in listOf(1f, 2f, 3.2f)) {
                val p = Racetrack.pointAlong(track, cells)
                assertTrue(
                    "$cells cells along is past the start line (${line.side(p.x, p.y)})",
                    line.side(p.x, p.y) > cells * 0.5f,
                )
                assertTrue("$cells cells along is still on the road", Racetrack.onTrack(track, p))
            }
            assertTrue("behind the start is behind the line", line.side(Racetrack.pointAlong(track, -2f).x, Racetrack.pointAlong(track, -2f).y) < 0f)
        }
    }

    @Test
    fun theArrowIsInkJustPastTheStartLineAndNowhereBehindIt() {
        val w = 1080
        val h = 1440
        val area = Area(0f, 0f, w.toFloat(), h.toFloat())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val paints = BoardPaints(app.resources.displayMetrics.density, null, app)
        val track = RacetrackTracks.oval
        RacetrackPainter.directionArrow(canvas, track, area, paints, 4f)

        val dir = track.startLine.normal
        val start = track.start
        var dark = 0
        var along = 0f
        var sideWorst = Float.MAX_VALUE
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (bitmap.getPixel(x, y) != Color.WHITE) {
                    dark++
                    val g = Racetrack.gridPoint(area, Pt(x.toFloat(), y.toFloat()))
                    val a = (g.x - start.x) * dir.x + (g.y - start.y) * dir.y
                    along += a
                    sideWorst = minOf(sideWorst, track.startLine.side(g.x, g.y))
                }
            }
        }
        assertTrue("the arrow is drawn: $dark dark pixels", dark > 200)
        val mean = along / dark
        assertTrue("the arrow lies past the start line, mean $mean cells", mean > 1.0f && mean < 3.6f)
        assertTrue("no arrow ink behind the line, worst side $sideWorst", sideWorst > -0.2f)
    }
}
