package io.github.wdaniel1993.inkduo.games.racetrack

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RacetrackTest {
    private val tablet = Area(48f, 220f, 944f, 1180f)
    private val phone = Area(16f, 140f, 344f, 620f)

    @Test
    fun theGridIsTwentyByTwentySixCellsOnEveryDevice() {
        assertEquals(20, Racetrack.COLS)
        assertEquals(26, Racetrack.ROWS)
        assertEquals("21 x 27 dots", 21 * 27, Racetrack.dots(tablet).size)
        assertEquals("same dot count on a phone", Racetrack.dots(tablet).size, Racetrack.dots(phone).size)
    }

    @Test
    fun theGridKeepsSquareCellsInsideTheBoardAtBothSizes() {
        for (area in listOf(tablet, phone)) {
            val o = Racetrack.point(area, 0, 0)
            val dx = Racetrack.point(area, 1, 0).x - o.x
            val dy = Racetrack.point(area, 0, 1).y - o.y
            assertEquals("square cells", dx, dy, 0.01f)
            assertTrue("cell is positive", dx > 0f)
            val end = Racetrack.point(area, Racetrack.COLS, Racetrack.ROWS)
            assertTrue("grid stays inside the area: left", o.x >= area.left - 0.01f)
            assertTrue("grid stays inside the area: top", o.y >= area.top - 0.01f)
            assertTrue("grid stays inside the area: right", end.x <= area.right + 0.01f)
            assertTrue("grid stays inside the area: bottom", end.y <= area.bottom + 0.01f)
        }
    }

    @Test
    fun carsMoveFromDotToDotAndTheMoveBecomesTheirSpeed() {
        val start = RacetrackState(tablet, fox = Car(0, 10), owl = Car(4, 10), turn = 0)
        val after = Racetrack.move(start, 0, 1, 9)
        assertNotNull(after)
        assertEquals("Fox stands on the dot drawn to", 1, after!!.fox.x)
        assertEquals(9, after.fox.y)
        assertEquals("the move is the new speed", 1, after.fox.dx)
        assertEquals(-1, after.fox.dy)
        assertEquals("Owl did not move", Car(4, 10), after.owl)
        assertEquals("turn passes to Owl", 1, after.turn)
        val back = Racetrack.move(after, 1, 5, 11)
        assertEquals("Owl's move sets Owl's speed", 1, back!!.owl.dx)
        assertEquals(1, back.owl.dy)
        assertEquals("Owl drew her move to that dot", 5, back.owl.x)
        assertEquals(11, back.owl.y)
        assertEquals("turn passes back to Fox", 0, back.turn)
        assertEquals("Fox is untouched by Owl's move", after.fox, back.fox)
    }

    @Test
    fun aStandingCarMayMoveOneDotAtMostInEachDirection() {
        val state = RacetrackState(tablet, fox = Car(5, 10), owl = Car(15, 20), turn = 0)
        val moves = Racetrack.moves(state, 0)
        assertEquals("the 8 neighbours, nothing else", 8, moves.size)
        assertEquals(
            "every neighbour of (5, 10)",
            setOf(4 to 9, 5 to 9, 6 to 9, 4 to 10, 6 to 10, 4 to 11, 5 to 11, 6 to 11),
            moves.map { it.x to it.y }.toSet(),
        )
        assertFalse("standing still has no same-again dot", moves.any { it.sameAgain })
        assertNull("two dots in one go is not a first move", Racetrack.move(state, 0, 7, 10))
        assertNull("the car cannot stay where it is", Racetrack.move(state, 0, 5, 10))
    }

    @Test
    fun aMoveRepeatsTheLastMoveChangedByAtMostOneDotEachWay() {
        val state = RacetrackState(tablet, fox = Car(5, 10, dx = 3, dy = -2), owl = Car(1, 1), turn = 0)
        val moves = Racetrack.moves(state, 0)
        assertEquals("3 x 3 speed choices around the last move", 9, moves.size)
        assertEquals("x from 5 + 3 - 1 to 5 + 3 + 1", (7..9).toSet(), moves.map { it.x }.toSet())
        assertEquals("y from 10 - 2 - 1 to 10 - 2 + 1", (7..9).toSet(), moves.map { it.y }.toSet())
        val same = moves.filter { it.sameAgain }
        assertEquals("exactly one same-again dot", 1, same.size)
        assertEquals("the same again dot repeats the last move unchanged", 8 to 8, same[0].x to same[0].y)
        assertNull("two dots sideways is too much", Racetrack.move(state, 0, 10, 8))
        assertNull("two dots up is too much", Racetrack.move(state, 0, 8, 6))
        assertNull("a speed that brakes to zero is no move", Racetrack.move(state, 0, 5, 10))
        val again = Racetrack.move(state, 0, 8, 8)
        assertEquals("same again keeps the speed", Car(8, 8, 3, -2), again!!.fox)
        val turned = Racetrack.move(state, 0, 9, 7)
        assertEquals("one dot faster both ways", Car(9, 7, 4, -3), turned!!.fox)
    }

    @Test
    fun theSameAgainDotIsNotOfferedWhenItFallsOffTheGrid() {
        val state = RacetrackState(tablet, fox = Car(18, 10, dx = 3, dy = 0), owl = Car(1, 1), turn = 0)
        val moves = Racetrack.moves(state, 0)
        assertEquals("only the dot at x 20 stays on the grid", listOf(20 to 9, 20 to 10, 20 to 11), moves.map { it.x to it.y })
        assertFalse("same again would land at x 21, off the grid", moves.any { it.sameAgain })
        assertNull("x 21 is not a dot", Racetrack.move(state, 0, 21, 10))
    }

    @Test
    fun aCarWithNoDotLeftCannotMove() {
        val state = RacetrackState(tablet, fox = Car(Racetrack.COLS, 0, dx = 1, dy = -1), owl = Car(1, 1), turn = 0)
        assertTrue("nothing left: faster, slower or sideways all leave the grid", Racetrack.moves(state, 0).isEmpty())
        assertNull(Racetrack.move(state, 0, Racetrack.COLS, 0))
        assertNull(Racetrack.move(state, 0, Racetrack.COLS - 1, 0))
    }

    @Test
    fun everyOfferedDotIsADotTheCarCanDrawTo() {
        val state = RacetrackState(tablet, fox = Car(5, 10, dx = 2, dy = 1), owl = Car(1, 1), turn = 0)
        for (m in Racetrack.moves(state, 0)) {
            val after = Racetrack.move(state, 0, m.x, m.y)
            assertNotNull("offered dot ${m.x},${m.y} is accepted", after)
            assertEquals("speed is the dot-to-dot move", Car(m.x, m.y, m.x - 5, m.y - 10), after!!.fox)
            assertEquals("turn passes", 1, after.turn)
        }
    }

    @Test
    fun foxIsSolidAndOwlIsDashed() {
        assertEquals(InkStyle.SOLID, Racetrack.inkStyle(0))
        assertEquals(InkStyle.DASHED, Racetrack.inkStyle(1))
    }

    // --- the ink of a move: draw from your car to a marked dot, lift to play ---

    private fun strokeTo(state: RacetrackState, player: Int, toX: Int, toY: Int): MoveResult<RacetrackMove> {
        val car = state.car(player)
        val a = Racetrack.point(state.area, car.x, car.y)
        val b = Racetrack.point(state.area, toX, toY)
        return Racetrack.readMove(state, listOf(line(a.x, a.y, b.x, b.y)))
    }

    @Test
    fun aLineFromTheCarToAMarkedDotIsTheMove() {
        val state = RacetrackState(tablet, fox = Car(5, 10), owl = Car(15, 20), turn = 0)
        val marked = RacetrackMove(6, 9, sameAgain = false)
        assertEquals(MoveResult.Accepted(marked), strokeTo(state, 0, 6, 9))
        val played = Racetrack.play(state, marked)
        assertEquals("the car stands on the dot drawn to with the move as its speed", Car(6, 9, 1, -1), played!!.fox)
        assertEquals("turn passes", 1, played.turn)
    }

    @Test
    fun theSameAgainDotIsOfferedWithItsMarkAndPlayedTheSameWay() {
        val state = RacetrackState(tablet, fox = Car(5, 10, dx = 3, dy = -2), owl = Car(1, 1), turn = 0)
        val result = strokeTo(state, 0, 8, 8)
        assertEquals(MoveResult.Accepted(RacetrackMove(8, 8, sameAgain = true)), result)
        val played = Racetrack.play(state, (result as MoveResult.Accepted).move)
        assertEquals("same again keeps the speed", Car(8, 8, 3, -2), played!!.fox)
    }

    @Test
    fun theLineHasToStartAtTheCar() {
        val state = RacetrackState(tablet, fox = Car(5, 10), owl = Car(15, 20), turn = 0)
        val a = Racetrack.point(state.area, 4, 10)
        val b = Racetrack.point(state.area, 5, 9)
        assertEquals(
            MoveResult.Rejected("Start the line at your car"),
            Racetrack.readMove(state, listOf(line(a.x, a.y, b.x, b.y))),
        )
    }

    @Test
    fun theLineHasToEndOnADot() {
        val state = RacetrackState(tablet, fox = Car(5, 10), owl = Car(15, 20), turn = 0)
        val s = Racetrack.cell(state.area)
        val a = Racetrack.point(state.area, 5, 10)
        val off = Racetrack.point(state.area, 6, 9)
        // Half a dot past the marked dot (6, 9): on the grid, nowhere near a dot.
        val result = Racetrack.readMove(state, listOf(line(a.x, a.y, off.x + s * 0.5f, off.y + s * 0.5f)))
        assertEquals(MoveResult.Rejected("End the line on a dot"), result)
    }

    @Test
    fun aDotThatIsNotMarkedIsRefused() {
        val state = RacetrackState(tablet, fox = Car(5, 10), owl = Car(15, 20), turn = 0)
        assertEquals(MoveResult.Rejected("Draw to one of the marked dots"), strokeTo(state, 0, 7, 10))
        assertEquals(MoveResult.Rejected("Draw to one of the marked dots"), strokeTo(state, 0, 5, 10))
    }

    @Test
    fun nothingDrawnIsRefused() {
        val state = RacetrackState(tablet, fox = Car(5, 10), owl = Car(15, 20), turn = 0)
        assertEquals(MoveResult.Rejected("Draw from your car to a dot"), Racetrack.readMove(state, emptyList()))
    }

    @Test
    fun aLooseEndSnapsToTheMarkedDotItLandsOn() {
        val state = RacetrackState(tablet, fox = Car(5, 10), owl = Car(15, 20), turn = 0)
        val s = Racetrack.cell(state.area)
        val a = Racetrack.point(state.area, 5, 10)
        val b = Racetrack.point(state.area, 6, 9)
        val near = Racetrack.readMove(state, listOf(line(a.x, a.y, b.x + s * 0.3f, b.y - s * 0.2f)))
        assertEquals(MoveResult.Accepted(RacetrackMove(6, 9, sameAgain = false)), near)
        val far = Racetrack.readMove(state, listOf(line(a.x, a.y, b.x + s * 0.5f, b.y)))
        assertEquals(MoveResult.Rejected("End the line on a dot"), far)
    }

    @Test
    fun owlDrawsTheMoveOnOwlSTurn() {
        val state = RacetrackState(tablet, fox = Car(5, 10), owl = Car(15, 20), turn = 1)
        assertEquals(MoveResult.Accepted(RacetrackMove(14, 19, sameAgain = false)), strokeTo(state, 1, 14, 19))
        val p = Racetrack.point(state.area, 5, 10)
        val q = Racetrack.point(state.area, 6, 9)
        assertEquals(
            "Fox's car is not a valid start for Owl",
            MoveResult.Rejected("Start the line at your car"),
            Racetrack.readMove(state, listOf(line(p.x, p.y, q.x, q.y))),
        )
    }
}
