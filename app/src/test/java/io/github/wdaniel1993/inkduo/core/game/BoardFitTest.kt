package io.github.wdaniel1993.inkduo.core.game

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * One shared board fit for every saved game: a board saved on one rectangle is fitted into the
 * board it is opened on — one uniform scale, centred, never stretched — and fitting to other
 * windows and back derives the same rectangle from the saved board's own shape every time.
 */
class BoardFitTest {

    /** The window sizes a save can meet: tablet portrait and landscape, phone, the 600 x 800 page. */
    private val windows = listOf(
        Area(0f, 0f, 992f, 750f),
        Area(0f, 0f, 600f, 800f),
        Area(0f, 0f, 360f, 640f),
        Area(0f, 0f, 1280f, 800f),
        Area(0f, 0f, 750f, 1000f),
    )

    @Test
    fun aSquareBoardFittedIntoAWideBoardStaysSquareAndCentred() {
        val board = Area(0f, 0f, 1000f, 1000f)
        val to = Area(0f, 0f, 800f, 600f)
        val fitted = BoardFit.fitted(board, to)
        assertEquals(600f, fitted.width, 0.01f)
        assertEquals(600f, fitted.height, 0.01f)
        assertEquals(100f, fitted.left, 0.01f)
        assertEquals(0f, fitted.top, 0.01f)
    }

    @Test
    fun theFitNeverStretchesBothAxesTakeTheSameScale() {
        val from = Area(10f, 20f, 410f, 220f) // 400 x 200
        val to = Area(50f, 50f, 750f, 950f) // 700 x 900
        val f = BoardFit.between(from, to)
        val a = f.map(Pt(10f, 20f))
        val b = f.map(Pt(410f, 220f))
        assertEquals(2.0f, (b.x - a.x) / (b.y - a.y), 0.001f)
        assertEquals(700f, b.x - a.x, 0.01f)
        val fitted = f.map(from)
        assertEquals(to.left + (to.width - fitted.width) / 2f, fitted.left, 0.01f)
        assertEquals(to.top + (to.height - fitted.height) / 2f, fitted.top, 0.01f)
    }

    @Test
    fun twentyWindowChangesMoveNoPointByMoreThanOnePixel() {
        val home = Area(0f, 0f, 992f, 750f)
        val stroke = Stroke(listOf(InkPoint(100f, 120f, 1f), InkPoint(880f, 700f, 1f)))
        var area = home
        var current = stroke
        repeat(20) { round ->
            val next = windows[round % windows.size]
            val f = BoardFit.between(area, next)
            current = f.map(current)
            area = f.map(area)
        }
        // Back home: the board is the same rectangle again and every point is within 1 px.
        val back = BoardFit.between(area, home)
        val finalArea = back.map(area)
        assertEquals(home.left, finalArea.left, 0.01f)
        assertEquals(home.top, finalArea.top, 0.01f)
        assertEquals(home.right, finalArea.right, 0.5f)
        assertEquals(home.bottom, finalArea.bottom, 0.5f)
        val end = back.map(current)
        for ((a, b) in stroke.points.zip(end.points)) {
            val moved = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
            assertTrue("point moved $moved px after 20 window changes", moved <= 1.0)
        }
    }

    @Test
    fun theFittedBoardDependsOnlyOnTheTargetAndTheSavedShape() {
        // Any path through any windows leaves the same rectangle for a given target.
        val home = Area(0f, 0f, 1000f, 800f)
        val path1 = listOf(Area(0f, 0f, 600f, 800f), Area(0f, 0f, 992f, 750f))
        val path2 = listOf(Area(0f, 0f, 1280f, 800f), Area(0f, 0f, 360f, 640f), Area(0f, 0f, 992f, 750f))
        fun walk(path: List<Area>): Area {
            var a = home
            for (next in path) a = BoardFit.fitted(a, next)
            return a
        }
        val a = walk(path1)
        val b = walk(path2)
        assertEquals(a.left, b.left, 0.01f)
        assertEquals(a.top, b.top, 0.01f)
        assertEquals(a.width, b.width, 0.01f)
        assertEquals(a.height, b.height, 0.01f)
    }

    @Test
    fun aTicTacToeGridFittedIntoAnotherWindowKeepsEveryCellInPlace() {
        val saved = TicTacToe.start(GameOptions(Area(0f, 0f, 1080f, 1440f)))
        val target = Area(0f, 0f, 800f, 600f)
        val fitted: TicTacToeState = TicTacToe.rescale(saved, target)
        // 3 : 4 saved board into a 4 : 3 window: height limited, centred horizontally.
        assertEquals(450f, fitted.area.width, 0.01f)
        assertEquals(600f, fitted.area.height, 0.01f)
        assertEquals(175f, fitted.area.left, 0.01f)
        assertEquals(0f, fitted.area.top, 0.01f)
        assertTrue(abs(fitted.area.width / fitted.area.height - 1080f / 1440f) < 0.001f)
    }

    @Test
    fun theSameAreaFittedToItselfDoesNotMove() {
        val area = Area(12f, 8f, 900f, 640f)
        assertTrue(BoardFit.same(area, Area(12f, 8f, 901f, 639f)))
        assertEquals(area, BoardFit.between(area, area).map(area))
    }
}
