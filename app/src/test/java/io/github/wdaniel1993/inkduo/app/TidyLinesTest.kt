package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.app.boards.DotsAndBoxesPainter
import io.github.wdaniel1993.inkduo.app.boards.PaperSoccerPainter
import io.github.wdaniel1993.inkduo.app.boards.RacetrackPainter
import io.github.wdaniel1993.inkduo.app.boards.SimPainter
import io.github.wdaniel1993.inkduo.app.boards.SproutsPainter
import io.github.wdaniel1993.inkduo.app.boards.TicTacToePainter
import io.github.wdaniel1993.inkduo.app.boards.UltimatePainter
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackTracks
import io.github.wdaniel1993.inkduo.games.sim.SimState
import io.github.wdaniel1993.inkduo.games.sprouts.SproutDot
import io.github.wdaniel1993.inkduo.games.sprouts.SproutLine
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Tidy lines: the duels draw straight lines between dots and clean X / O marks in their cells,
 * Fox solid and Owl dashed; the original strokes stay in the session and the switch can be flipped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TidyLinesTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val area = Area(0f, 0f, 300f, 300f)

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearSession("ticTacToe")
    }

    @Test
    fun tttTidyShowsACleanXAndOInTheirOwnCells() {
        val cells: List<Int?> = listOf(0, null, null, null, 1, null, null, null, null)
        val state = TicTacToeState(area, cells, turn = 0)
        val tidy = TicTacToePainter.tidy(state, emptyList())!!
        assertEquals("an X is two clean strokes plus one O loop", 3, tidy.size)
        // X at cell 0: solid, two strokes, inside the cell, each straight.
        assertTrue("Fox is solid", tidy[0].style == InkStyle.SOLID && tidy[1].style == InkStyle.SOLID)
        for (i in 0..1) {
            val pts = tidy[i].stroke.points
            assertEquals("a clean straight stroke", 2, pts.size)
            assertTrue("inside the cell", pts.all { it.x in 0f..100f && it.y in 0f..100f })
        }
        assertEquals("the X is centred", 50f, (tidy[0].stroke.points[0].x + tidy[0].stroke.points[1].x) / 2f, 0.01f)
        // O at cell 4: dashed loop centred in the cell.
        assertEquals("Owl is dashed", InkStyle.DASHED, tidy[2].style)
        val loop = tidy[2].stroke.points
        assertTrue("a closed loop", loop.size > 8 && loop.first() == loop.last())
        val o = loop.dropLast(1)
        val cx = o.map { it.x }.average().toFloat()
        val cy = o.map { it.y }.average().toFloat()
        assertEquals("O is centred horizontally", 150f, cx, 2f)
        assertEquals("O is centred vertically", 150f, cy, 2f)
        assertTrue("O stays in its cell", o.all { it.x in 100f..200f && it.y in 100f..200f })
    }

    @Test
    fun ultimateTidyDrawsEachMarkInsideItsOwnCellOfItsOwnBoard() {
        val cells = MutableList<Int?>(81) { null }
        cells[4 * 9 + 4] = 1
        cells[0 * 9 + 8] = 0
        val state = UltimateState(area, cells, boards = List(9) { null }, next = 4, turn = 0)
        val tidy = UltimatePainter.tidy(state, emptyList())!!
        assertEquals("one X (two strokes) and one O loop", 3, tidy.size)
        // Cell 4 of board 4 in the middle: the O must sit in that tiny cell.
        val o = tidy.first { it.style == InkStyle.DASHED }
        val oCenter = o.stroke.points.dropLast(1)
        val oArea = state.cellArea(4, 4)
        assertTrue("O in the middle cell", oCenter.all { it.x in oArea.left..oArea.right && it.y in oArea.top..oArea.bottom })
        // X in cell 8 (right column) of board 0, the top-left small board.
        val xArea = state.cellArea(0, 8)
        val xs = tidy.filter { it.style == InkStyle.SOLID }
        assertTrue("X in the top board's last cell", xs.all { st -> st.stroke.points.all { it.x in xArea.left..xArea.right && it.y in xArea.top..xArea.bottom } })
    }

    @Test
    fun dotsTidyDrawsStraightLinesDotToDotWithTheOriginalStyles() {
        val size = 3
        val horizontal = MutableList(size * (size - 1)) { false }.apply { set(0, true) } // hIndex(0, 0) = 0
        val vertical = MutableList((size - 1) * size) { false }.apply { set(0 * size + 0, true) }
        val state = DotsAndBoxesState(area, size, horizontal, vertical, owners = List(4) { null }, turn = 0)
        // Sloppy drawn strokes: a bent one for edge (0,0)-(0,1), a wavy one for (0,0)-(1,0).
        val a = state.dot(0, 0)
        val b = state.dot(0, 1)
        val c = state.dot(1, 0)
        val ink = listOf(
            DrawnStroke(InkStyle.SOLID, Stroke(listOf(InkPoint(a.x + 3f, a.y + 2f, 1f), InkPoint((a.x + b.x) / 2f, a.y + 9f, 1f), InkPoint(b.x - 2f, b.y - 1f, 1f)))),
            DrawnStroke(InkStyle.DASHED, Stroke(listOf(InkPoint(a.x - 1f, a.y + 4f, 1f), InkPoint(a.x + 8f, (a.y + c.y) / 2f, 1f), InkPoint(c.x + 2f, c.y + 1f, 1f)))),
        )
        val tidy = DotsAndBoxesPainter.tidy(state, ink)!!
        assertEquals(2, tidy.size)
        assertEquals("straight line between the two dots", 2, tidy[0].stroke.points.size)
        assertEquals(a.x, tidy[0].stroke.points[0].x, 0.01f)
        assertEquals(b.x, tidy[0].stroke.points[1].x, 0.01f)
        assertEquals("its drawer's style", InkStyle.SOLID, tidy[0].style)
        assertEquals(a.y, tidy[1].stroke.points[0].y, 0.01f)
        assertEquals(c.y, tidy[1].stroke.points[1].y, 0.01f)
        assertEquals("Owl's line stays dashed", InkStyle.DASHED, tidy[1].style)
    }

    @Test
    fun simTidyUsesTheEdgeOwnersInTheState() {
        val p01 = SimState.pairIndex(0, 1)
        val p12 = SimState.pairIndex(1, 2)
        val edges = MutableList<Int?>(15) { null }.apply { set(p01, 0); set(p12, 1) }
        val state = SimState(area, edges, turn = 0)
        val tidy = SimPainter.tidy(state, emptyList())!!
        assertEquals(2, tidy.size)
        // PAIRS order: pair (0,1) first, (1,2) second.
        assertEquals(InkStyle.SOLID, tidy[0].style)
        assertEquals(InkStyle.DASHED, tidy[1].style)
        val a = state.dot(0)
        val b = state.dot(1)
        assertEquals(a.x, tidy[0].stroke.points[0].x, 0.01f)
        assertEquals(b.x, tidy[0].stroke.points[1].x, 0.01f)
        assertEquals("straight", 2, tidy[0].stroke.points.size)
    }

    @Test
    fun soccerTidyDrawsStraightLinesBetweenGridPoints() {
        val cols = 5
        val rows = 7
        val from = (rows / 2) * (cols + 1) + 2
        val to = from + 1
        val state = PaperSoccerState(area, cols, rows, ball = to, used = listOf(PaperSoccerState.key(from, to)), turn = 1)
        val start = state.point(from)
        val end = state.point(to)
        val sloppy = listOf(DrawnStroke(InkStyle.DASHED, Stroke(listOf(InkPoint(start.x + 2f, start.y, 1f), InkPoint(end.x, end.y + 3f, 1f)))))
        val tidy = PaperSoccerPainter().tidy(state, sloppy)!!
        assertEquals(1, tidy.size)
        assertEquals(2, tidy[0].stroke.points.size)
        assertEquals(start.x, tidy[0].stroke.points[0].x, 0.01f)
        assertEquals(end.y, tidy[0].stroke.points[1].y, 0.01f)
        assertEquals("Owl's line stays dashed", InkStyle.DASHED, tidy[0].style)
    }

    @Test
    fun racetrackTidyDrawsEachMoveBetweenItsTwoDots() {
        val race = Area(0f, 0f, 600f, 780f)
        val start = Racetrack.start(race, RacetrackTracks.oval)
        val move = Racetrack.moves(start, 0).first()
        val a = Racetrack.point(race, start.fox.x, start.fox.y)
        val b = Racetrack.point(race, move.x, move.y)
        // A sloppy hand line that bows away from the straight dot-to-dot line.
        val sloppy = listOf(
            DrawnStroke(
                InkStyle.DASHED,
                Stroke(listOf(InkPoint(a.x + 2f, a.y + 3f, 1f), InkPoint((a.x + b.x) / 2f, (a.y + b.y) / 2f + 8f, 1f), InkPoint(b.x - 2f, b.y + 2f, 1f))),
            ),
        )
        val tidy = RacetrackPainter.tidy(start, sloppy)
        assertEquals(1, tidy.size)
        assertEquals("a straight line between the two dots", 2, tidy[0].stroke.points.size)
        assertEquals(a.x, tidy[0].stroke.points[0].x, 0.01f)
        assertEquals(a.y, tidy[0].stroke.points[0].y, 0.01f)
        assertEquals(b.x, tidy[0].stroke.points[1].x, 0.01f)
        assertEquals(b.y, tidy[0].stroke.points[1].y, 0.01f)
        assertEquals("Owl's line stays dashed", InkStyle.DASHED, tidy[0].style)
    }

    @Test
    fun sproutsTidyDrawsEachStoredLineInItsDrawersStyle() {
        val board = Area(0f, 0f, 600f, 600f)
        val dots = listOf(
            SproutDot(150f, 150f, 2),
            SproutDot(300f, 120f, 2),
            SproutDot(450f, 150f, 2),
            SproutDot(300f, 400f, 1),
        )
        // Each move adds two lines (split at its new dot), so move 0 is lines 0 and 1.
        val lines = listOf(
            SproutLine(0, 1, listOf(Pt(150f, 150f), Pt(230f, 128f), Pt(300f, 120f))),
            SproutLine(1, 2, listOf(Pt(300f, 120f), Pt(380f, 128f), Pt(450f, 150f))),
            SproutLine(2, 3, listOf(Pt(450f, 150f), Pt(400f, 280f), Pt(300f, 400f))),
            SproutLine(3, 0, listOf(Pt(300f, 400f), Pt(220f, 270f), Pt(150f, 150f))),
        )
        val state = SproutsState(board, dots, lines, turn = 0, starter = 0, moves = 2)
        // Sloppy hand ink that bows away from the stored route: tidy shows the route, not the ink.
        val sloppy = lines.map { l ->
            DrawnStroke(InkStyle.SOLID, Stroke(l.points.map { p -> InkPoint(p.x + 6f, p.y - 4f, 1f) }))
        }
        val tidy = SproutsPainter.tidy(state, sloppy)!!
        assertEquals("one tidy stroke per stored line", 4, tidy.size)
        for ((i, l) in lines.withIndex()) {
            assertEquals("line $i keeps its stored route", l.points.map { it.x to it.y }, tidy[i].stroke.points.map { it.x to it.y })
            assertEquals(
                "line $i is drawn by the player of its move",
                if (i / 2 == 0) InkStyle.SOLID else InkStyle.DASHED,
                tidy[i].style,
            )
        }
        // Owl starts: the same two moves swap the styles.
        val owlStarts = SproutsPainter.tidy(state.copy(starter = 1), sloppy)!!
        assertEquals(InkStyle.DASHED, owlStarts[0].style)
        assertEquals(InkStyle.DASHED, owlStarts[1].style)
        assertEquals(InkStyle.SOLID, owlStarts[2].style)
        assertEquals(InkStyle.SOLID, owlStarts[3].style)
        // An empty board has nothing to tidy: the live ink shows.
        assertNull("no line yet, no tidy ink", SproutsPainter.tidy(SproutsState(board, dots), sloppy))
    }

    @Test
    fun theGameShowsTidyInkButSavesTheOriginalStrokeAndCanBeSwitched() {
        val c = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            val activity = c.get()
            frame(activity)
            val board = board(activity)
            // A bent first stroke across the top-left cell: the cell is claimed, the ink is sloppy.
            polyline(board, Pair(board.width * 0.05f, board.height * 0.04f), Pair(board.width * 0.16f, board.height * 0.24f), Pair(board.width * 0.30f, board.height * 0.29f))
            advance(450); frame(activity)
            assertEquals("one original stroke was accepted", 1, board.strokeCount)
            val original = board.strokes().single()
            assertTrue("the original keeps its bend", original.stroke.points.size >= 3)
            val tidy = board.tidy
            assertNotNull("tidy lines are shown", tidy)
            assertEquals("a clean X is two straight strokes", 2, tidy!!.size)
            assertTrue("straight", tidy.all { it.stroke.points.size == 2 })
            assertTrue("the original is untouched", original.stroke.points.size >= 3)
            // The saved session keeps the original strokes.
            c.pause().stop()
            shadowOf(Looper.getMainLooper()).idle()
            val saved = Store(app).loadSession("ticTacToe")!!
            assertEquals(1, saved.ink.size)
            assertEquals("saved ink is the original bent stroke", original.stroke.points.size, saved.ink[0].stroke.points.size)
        } finally {
            runCatching { c.destroy() }
            idle()
        }
        // Flip the switch off: the restored game shows the original ink, no tidy list.
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().putBoolean("tidyLines", false).commit()
        val c2 = Robolectric.buildActivity(TicTacToeActivity::class.java).setup()
        try {
            frame(c2.get())
            val board = board(c2.get())
            assertNull("tidy is off when the switch is off", board.tidy)
            assertEquals("the original stroke is restored", 1, board.strokeCount)
            c2.pause().stop()
        } finally {
            runCatching { c2.destroy() }
            idle()
        }
    }

    // ---------- helpers ----------

    private fun board(activity: Activity): InkBoardView {
        fun walk(v: View): InkBoardView? {
            if (v is InkBoardView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)!!
    }

    private fun polyline(board: InkBoardView, vararg pts: Pair<Float, Float>) {
        var t = 1000L
        val down = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        for (i in 1 until pts.size) {
            t += 10
            val a = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_MOVE, pts[i].first, pts[i].second, 0)
            board.dispatchTouchEvent(a)
            a.recycle()
        }
        t += 10
        val up = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_UP, pts.last().first, pts.last().second, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        idle()
    }

    private fun frame(activity: Activity) {
        val metrics = app.resources.displayMetrics
        val w = metrics.widthPixels
        val h = metrics.heightPixels
        val root = activity.window.decorView
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        root.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        idle()
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
