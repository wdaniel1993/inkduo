package io.github.wdaniel1993.inkduo.games.racetrack

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import org.junit.Assert.assertEquals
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
        val start = RacetrackState(tablet, fox = Car(0, 10), owl = Car(1, 10), turn = 0)
        val after = Racetrack.move(start, 0, 3, 8)
        assertNotNull(after)
        assertEquals("Fox stands on the dot drawn to", 3, after!!.fox.x)
        assertEquals(8, after.fox.y)
        assertEquals("the move is the new speed", 3, after.fox.dx)
        assertEquals(-2, after.fox.dy)
        assertEquals("Owl did not move", Car(1, 10), after.owl)
        assertEquals("turn passes to Owl", 1, after.turn)
        val back = Racetrack.move(after, 1, 1, 14)
        assertEquals("Owl's move sets Owl's speed", 4, back!!.owl.dy)
        assertEquals("Owl drew her move to that dot", 14, back.owl.y)
        assertEquals(0, back.owl.dx)
        assertEquals("turn passes back to Fox", 0, back.turn)
        assertEquals("Fox is untouched by Owl's move", after.fox, back.fox)
    }

    @Test
    fun aMoveMustEndOnADotOfTheGrid() {
        val start = RacetrackState(tablet, fox = Car(0, 10), owl = Car(1, 10), turn = 0)
        assertNull("past the right edge", Racetrack.move(start, 0, Racetrack.COLS + 1, 0))
        assertNull("past the bottom edge", Racetrack.move(start, 0, 0, Racetrack.ROWS + 1))
        assertNull("left of the grid", Racetrack.move(start, 0, -1, 5))
        assertNotNull("the corner dot is on the grid", Racetrack.move(start, 0, Racetrack.COLS, Racetrack.ROWS))
    }

    @Test
    fun foxIsSolidAndOwlIsDashed() {
        assertEquals(InkStyle.SOLID, Racetrack.inkStyle(0))
        assertEquals(InkStyle.DASHED, Racetrack.inkStyle(1))
    }
}
