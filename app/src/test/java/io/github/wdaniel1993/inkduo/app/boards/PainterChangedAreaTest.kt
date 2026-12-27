package io.github.wdaniel1993.inkduo.app.boards

import io.github.wdaniel1993.inkduo.app.bounds
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.dotsandboxes.Edge
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.SoccerMove
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import io.github.wdaniel1993.inkduo.games.sim.Sim
import io.github.wdaniel1993.inkduo.games.sim.SimEdge
import io.github.wdaniel1993.inkduo.games.sim.SimState
import io.github.wdaniel1993.inkduo.games.ultimate.Ultimate
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateMove
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateState
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The changed area a move paints besides its stroke: what a partial e-ink refresh has to cover. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PainterChangedAreaTest {

    private val square = Area(0f, 0f, 300f, 300f)

    @Test
    fun aTicTacToeMoveCoversItsCell() {
        val state = TicTacToe.start(GameOptions(square))
        val rect = TicTacToePainter.changedArea(state, Cell(1, 2), state)
        assertNotNull(rect)
        assertTrue("right column cell: x around 200..303", rect.left in 197..203 && rect.right in 300..306)
        assertTrue("middle row cell: y around 100..203", rect.top in 97..103 && rect.bottom in 200..206)
    }

    @Test
    fun closingALineInDotsAndBoxesCoversTheClaimedBox() {
        val start = DotsAndBoxes.start(GameOptions(square, mapOf("size" to "2"))) // one box, 300 px
        var s = start
        for (edge in listOf(Edge(true, 0, 0), Edge(true, 1, 0), Edge(false, 0, 0))) s = DotsAndBoxes.play(s, edge)
        val closing = Edge(false, 0, 1)
        val scored: DotsAndBoxesState = DotsAndBoxes.play(s, closing)
        val rect = DotsAndBoxesPainter.changedArea(scored, closing, s)
        assertNotNull("the claimed box is part of the changed area", rect)
        assertTrue(rect!!.left <= 0 && rect.top <= 0 && rect.right >= 300 && rect.bottom >= 300)
        // A plain line still has to cover its tidy line, dot to dot (up to 45% of the spacing can
        // lie between the hand-drawn stroke and the dot).
        val plain = DotsAndBoxesPainter.changedArea(DotsAndBoxes.play(start, Edge(true, 0, 0)), Edge(true, 0, 0), start)
        assertNotNull("a plain line still has a tidy line to refresh", plain)
        val d0 = start.dot(0, 0)
        val d1 = start.dot(0, 1)
        assertTrue("covers the first dot", plain!!.left <= d0.x && plain.top <= d0.y && plain.bottom >= d0.y)
        assertTrue("covers the second dot", plain.right >= d1.x && plain.top <= d1.y && plain.bottom >= d1.y)
    }

    @Test
    fun aPaperSoccerMoveCoversTheOldAndTheNewBall() {
        val start = PaperSoccer.start(GameOptions(Area(0f, 0f, 400f, 500f)))
        val move = SoccerMove(start.ball, start.index(5, 6))
        val next = PaperSoccer.play(start, move)
        val rect = PaperSoccerPainter().changedArea(next, move, start)
        val from = start.point(move.from)
        val to = start.point(move.to)
        assertTrue(rect.left < from.x && rect.top < from.y && rect.right > from.x && rect.bottom > from.y)
        assertTrue("reaches past the new ball ring and ticks", rect.right > to.x + start.spacing && rect.bottom > to.y)
    }

    @Test
    fun closingTwoBoxesWithOneLineCoversBoth() {
        // 3 x 3 dots = 2 x 2 boxes; draw everything but the shared middle edge, then draw it.
        val start = DotsAndBoxes.start(GameOptions(square, mapOf("size" to "3")))
        var s = start
        val shared = Edge(false, 0, 1) // vertical edge between the two top boxes
        for (edge in listOf(
            Edge(true, 0, 0), Edge(true, 0, 1), // top edges
            Edge(true, 1, 0), Edge(true, 1, 1), // middle edges
            Edge(false, 0, 0), Edge(false, 0, 2), // left and right of the top row
        )) s = DotsAndBoxes.play(s, edge)
        val scored = DotsAndBoxes.play(s, shared)
        val rect = DotsAndBoxesPainter.changedArea(scored, shared, s)
        assertNotNull("both claimed boxes are in the changed area", rect)
        assertTrue("covers the left box", rect!!.left <= 0 && rect.right >= 150)
        assertTrue("covers the right box", rect.left <= 150 && rect.right >= 300)
    }

    /** The refreshed area (stroke + pad, unioned with changedArea) holds the whole tidy shape. */
    private fun contains(rect: android.graphics.Rect, x: Float, y: Float): Boolean =
        x >= rect.left - 0.5f && x <= rect.right + 0.5f && y >= rect.top - 0.5f && y <= rect.bottom + 0.5f

    @Test
    fun aShortSloppyDotsStrokeStillRefreshesTheWholeTidyLine() {
        val start = DotsAndBoxes.start(GameOptions(square, mapOf("size" to "3")))
        val edge = Edge(true, 0, 0)
        val next = DotsAndBoxes.play(start, edge)
        val a = next.dot(0, 0)
        val b = next.dot(0, 1)
        // Short sloppy stroke: starts 45% of the spacing away from the dot and stops early.
        val stroke = io.github.wdaniel1993.inkduo.core.TestInk.line(a.x + next.spacing * 0.45f, a.y + 6f, a.x + next.spacing * 0.55f, a.y + 9f)
        val changed = DotsAndBoxesPainter.changedArea(next, edge, start)!!
        val union = android.graphics.Rect(changed)
        stroke.bounds(24f)?.let { union.union(it) }
        assertTrue("the dot the stroke never reached is refreshed", contains(union, a.x, a.y))
        assertTrue("the far dot of the tidy line is refreshed", contains(union, b.x, b.y))
        val tidy = DotsAndBoxesPainter.tidy(next, emptyList())!!
        assertTrue("every tidy line point is inside", tidy.flatMap { it.stroke.points }.all { contains(union, it.x, it.y) })
    }

    @Test
    fun aShortSloppySimStrokeRefreshesTheWholeTidyLine() {
        val start = Sim.start(GameOptions(square))
        val move = SimEdge(0, 1)
        val next = Sim.play(start, move)
        val a = next.dot(0)
        val b = next.dot(1)
        val stroke = io.github.wdaniel1993.inkduo.core.TestInk.line(a.x + 12f, a.y + 4f, a.x + 20f, a.y + 8f)
        val union = android.graphics.Rect(SimPainter.changedArea(next, move, start)!!)
        stroke.bounds(24f)?.let { union.union(it) }
        assertTrue("both dots of the tidy line are refreshed", contains(union, a.x, a.y) && contains(union, b.x, b.y))
        val tidy = SimPainter.tidy(next, emptyList())!!
        assertTrue("every tidy line point is inside", tidy.flatMap { it.stroke.points }.all { contains(union, it.x, it.y) })
    }

    @Test
    fun aShortSloppySoccerStrokeRefreshesTheWholeTidyLine() {
        val start = PaperSoccer.start(GameOptions(Area(0f, 0f, 400f, 500f)))
        val move = SoccerMove(start.ball, start.index(5, 6))
        val next = PaperSoccer.play(start, move)
        val from = start.point(move.from)
        val to = start.point(move.to)
        val stroke = io.github.wdaniel1993.inkduo.core.TestInk.line(from.x + 10f, from.y + 4f, from.x + 18f, from.y + 7f)
        val union = android.graphics.Rect(PaperSoccerPainter().changedArea(next, move, start)!!)
        stroke.bounds(24f)?.let { union.union(it) }
        assertTrue("both ends of the tidy line are refreshed", contains(union, from.x, from.y) && contains(union, to.x, to.y))
        val tidy = PaperSoccerPainter().tidy(next, emptyList())!!
        assertTrue("every tidy line point is inside", tidy.flatMap { it.stroke.points }.all { contains(union, it.x, it.y) })
    }

    @Test
    fun aShortSloppyTicTacToeStrokeRefreshesTheWholeTidyMark() {
        val start = TicTacToe.start(GameOptions(square))
        val move = Cell(0, 0)
        val next = TicTacToe.play(start, move)
        val stroke = io.github.wdaniel1993.inkduo.core.TestInk.line(20f, 20f, 30f, 26f)
        val union = android.graphics.Rect(TicTacToePainter.changedArea(next, move, start)!!)
        stroke.bounds(24f)?.let { union.union(it) }
        val tidy = TicTacToePainter.tidy(next, emptyList())!!
        assertTrue("the whole tidy X is refreshed", tidy.flatMap { it.stroke.points }.all { contains(union, it.x, it.y) })
    }

    @Test
    fun aShortSloppyUltimateStrokeRefreshesTheWholeTidyMark() {
        val start = Ultimate.start(GameOptions(square))
        val move = UltimateMove(4, 4)
        val next = Ultimate.play(start, move)
        val stroke = io.github.wdaniel1993.inkduo.core.TestInk.line(140f, 140f, 150f, 146f)
        val union = android.graphics.Rect(UltimatePainter.changedArea(next, move, start)!!)
        stroke.bounds(24f)?.let { union.union(it) }
        val tidy = UltimatePainter.tidy(next, emptyList())!!
        assertTrue("the whole tidy mark is refreshed", tidy.flatMap { it.stroke.points }.all { contains(union, it.x, it.y) })
    }

    @Test
    fun marksAreSizedByTheShorterSideSoTheOCircleIsRoundAndTheXIsNotStretched() {
        // A cell twice as wide as tall: the O must still be a perfect circle, the X a square cross.
        val cells: List<Int?> = listOf(null, null, null, null, 0, null, null, null, 1)
        // Tic Tac Toe's own cells are square; test the mark helper through a real state on a wide area.
        val wide = Area(0f, 0f, 600f, 300f)
        val state = TicTacToeState(wide, cells, turn = 0)
        val tidy = TicTacToePainter.tidy(state, emptyList())!!
        val xStrokes = tidy.filter { it.style == io.github.wdaniel1993.inkduo.core.game.InkStyle.SOLID }
        val oLoop = tidy.first { it.style == io.github.wdaniel1993.inkduo.core.game.InkStyle.DASHED }.stroke.points.dropLast(1)
        val oW = oLoop.maxOf { it.x } - oLoop.minOf { it.x }
        val oH = oLoop.maxOf { it.y } - oLoop.minOf { it.y }
        org.junit.Assert.assertEquals("the O is a round circle", oW, oH, 1.5f)
        for (st in xStrokes) {
            val p0 = st.stroke.points[0]
            val p1 = st.stroke.points[1]
            org.junit.Assert.assertEquals("the X stroke is a square diagonal", kotlin.math.abs(p1.x - p0.x), kotlin.math.abs(p1.y - p0.y), 1.0f)
        }
    }

    @Test
    fun theStrokeBoundsCoverTheStrokeWithItsPad() {
        val stroke = io.github.wdaniel1993.inkduo.core.TestInk.line(100f, 200f, 140f, 260f)
        val bounds = stroke.bounds(24f)
        assertNotNull(bounds)
        assertTrue(bounds!!.left <= 76 && bounds.top <= 176 && bounds.right >= 164 && bounds.bottom >= 284)
    }

    @Test
    fun anEmptyClampedRegionIsSkippedRatherThanWidened() {
        val context = org.robolectric.RuntimeEnvironment.getApplication() as android.content.Context
        val view = android.view.View(context)
        view.layout(0, 0, 100, 50)
        assertNull("outside the view", io.github.wdaniel1993.inkduo.core.ink.onyx.OnyxRefresh.clamp(view, android.graphics.Rect(200, 200, 300, 300)))
        val clamped = io.github.wdaniel1993.inkduo.core.ink.onyx.OnyxRefresh.clamp(view, android.graphics.Rect(-10, -10, 40, 30))
        org.junit.Assert.assertEquals(android.graphics.Rect(0, 0, 40, 30), clamped)
    }
}
