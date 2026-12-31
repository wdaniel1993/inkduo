package io.github.wdaniel1993.inkduo.games.racetrack

import io.github.wdaniel1993.inkduo.core.TestInk.line
import io.github.wdaniel1993.inkduo.core.TestInk.pt
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RacetrackTest {
    private val tablet = Area(48f, 220f, 944f, 1180f)
    private val phone = Area(16f, 140f, 344f, 620f)

    /**
     * A plain rectangular loop for the rule tests: the top straight runs along y = 4, the road
     * covers y 2..6 there; the right straight runs along x = 18, the road covers x 16..20.
     */
    private val ring = Track(listOf(Pt(2f, 4f), Pt(18f, 4f), Pt(18f, 22f), Pt(2f, 22f)), start = Pt(10f, 4f))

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
        val start = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(12, 4), turn = 0)
        val after = Racetrack.move(start, 0, 6, 3)
        assertNotNull(after)
        assertEquals("Fox stands on the dot drawn to", 6, after!!.fox.x)
        assertEquals(3, after.fox.y)
        assertEquals("the move is the new speed", 1, after.fox.dx)
        assertEquals(-1, after.fox.dy)
        assertEquals("Owl did not move", Car(12, 4), after.owl)
        assertEquals("turn passes to Owl", 1, after.turn)
        val back = Racetrack.move(after, 1, 13, 5)
        assertEquals("Owl's move sets Owl's speed", 1, back!!.owl.dx)
        assertEquals(1, back.owl.dy)
        assertEquals("Owl drew her move to that dot", 13, back.owl.x)
        assertEquals(5, back.owl.y)
        assertEquals("turn passes back to Fox", 0, back.turn)
        assertEquals("Fox is untouched by Owl's move", after.fox, back.fox)
    }

    @Test
    fun aStandingCarMayMoveOneDotAtMostInEachDirection() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(12, 12), turn = 0)
        val moves = Racetrack.moves(state, 0)
        assertEquals("the 8 neighbours, nothing else", 8, moves.size)
        assertEquals(
            "every neighbour of (5, 4)",
            setOf(4 to 3, 5 to 3, 6 to 3, 4 to 4, 6 to 4, 4 to 5, 5 to 5, 6 to 5),
            moves.map { it.x to it.y }.toSet(),
        )
        assertFalse("standing still has no same-again dot", moves.any { it.sameAgain })
        assertNull("two dots in one go is not a first move", Racetrack.move(state, 0, 7, 4))
        assertNull("the car cannot stay where it is", Racetrack.move(state, 0, 5, 4))
    }

    @Test
    fun aMoveRepeatsTheLastMoveChangedByAtMostOneDotEachWay() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4, dx = 3, dy = 0), owl = Car(12, 12), turn = 0)
        val moves = Racetrack.moves(state, 0)
        assertEquals("3 x 3 speed choices around the last move", 9, moves.size)
        assertEquals("x from 5 + 3 - 1 to 5 + 3 + 1", (7..9).toSet(), moves.map { it.x }.toSet())
        assertEquals("y from 4 - 1 to 4 + 1", (3..5).toSet(), moves.map { it.y }.toSet())
        val same = moves.filter { it.sameAgain }
        assertEquals("exactly one same-again dot", 1, same.size)
        assertEquals("the same again dot repeats the last move unchanged", 8 to 4, same[0].x to same[0].y)
        assertNull("two dots sideways is too much", Racetrack.move(state, 0, 10, 4))
        assertNull("two dots up is too much", Racetrack.move(state, 0, 8, 2))
        val again = Racetrack.move(state, 0, 8, 4)
        assertEquals("same again keeps the speed", Car(8, 4, 3, 0), again!!.fox)
        val turned = Racetrack.move(state, 0, 9, 5)
        assertEquals("one dot faster both ways", Car(9, 5, 4, 1), turned!!.fox)
    }

    @Test
    fun aSpeedThatBrakesToStandstillIsNoMove() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4, dx = 1, dy = -1), owl = Car(12, 12), turn = 0)
        val moves = Racetrack.moves(state, 0)
        assertEquals("the 3 x 3 speeds less the standstill", 8, moves.size)
        assertFalse("the car cannot stay where it is", moves.any { it.x == 5 && it.y == 4 })
        assertNull(Racetrack.move(state, 0, 5, 4))
    }

    @Test
    fun theSameAgainDotIsNotOfferedWhenItFallsOffTheGrid() {
        val state = RacetrackState(tablet, ring, fox = Car(18, 10, dx = 3, dy = 0), owl = Car(12, 12), turn = 0)
        val moves = Racetrack.moves(state, 0)
        assertEquals("only the dot at x 20 stays on the grid", listOf(20 to 9, 20 to 10, 20 to 11), moves.map { it.x to it.y })
        assertFalse("same again would land at x 21, off the grid", moves.any { it.sameAgain })
        assertNull("x 21 is not a dot", Racetrack.move(state, 0, 21, 10))
    }

    @Test
    fun aCarWithNoDotLeftCannotMove() {
        val state = RacetrackState(tablet, ring, fox = Car(18, 3, dx = 2, dy = -2), owl = Car(12, 12), turn = 0)
        assertTrue("every dot it could reach is off the track", Racetrack.moves(state, 0).isEmpty())
        assertNull(Racetrack.move(state, 0, 19, 2))
        assertNull(Racetrack.move(state, 0, 20, 0))
        assertTrue("with no dot left the car has crashed", Racetrack.crashes(state))
    }

    @Test
    fun everyOfferedDotIsADotTheCarCanDrawTo() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4, dx = 2, dy = 1), owl = Car(12, 12), turn = 0)
        for (m in Racetrack.moves(state, 0)) {
            val after = Racetrack.move(state, 0, m.x, m.y)
            assertNotNull("offered dot ${m.x},${m.y} is accepted", after)
            assertEquals("speed is the dot-to-dot move", Car(m.x, m.y, m.x - 5, m.y - 4), after!!.fox)
            assertEquals("turn passes", 1, after.turn)
        }
    }

    @Test
    fun foxIsSolidAndOwlIsDashed() {
        assertEquals(InkStyle.SOLID, Racetrack.inkStyle(0))
        assertEquals(InkStyle.DASHED, Racetrack.inkStyle(1))
    }

    // --- the line must stay on the track; the other car blocks only its own dot ---

    @Test
    fun theRoadIsAboutFourCellsWideAroundTheCentreline() {
        val loop = RacetrackTracks.oval
        assertTrue("two cells off the centreline is still road", Racetrack.onTrack(loop, Pt(10f, 1f)))
        assertTrue(Racetrack.onTrack(loop, Pt(10f, 5f)))
        assertFalse("three cells off the centreline is off the track", Racetrack.onTrack(loop, Pt(10f, 6f)))
        assertEquals("a four-cell road", 4f, Racetrack.ROAD_WIDTH, 0.001f)
    }

    @Test
    fun dotsOffTheTrackAreNotOffered() {
        // From (5, 4) with speed (0, 2) the car could reach y 5..7; y 7 is three cells off the centreline.
        val state = RacetrackState(tablet, ring, fox = Car(5, 4, dx = 0, dy = 2), owl = Car(12, 12), turn = 0)
        val moves = Racetrack.moves(state, 0)
        assertTrue("no dot off the track", moves.all { it.y <= 6 })
        assertEquals("the 6 dots inside the road stay", 6, moves.size)
        assertEquals((4..6).toSet(), moves.map { it.x }.toSet())
        assertEquals((5..6).toSet(), moves.map { it.y }.toSet())
    }

    @Test
    fun aLineAcrossTheInfieldIsRefusedThoughItsDotIsOnTheTrack() {
        // (17, 10) is on the right straight's road, but the straight line from (4, 10) crosses the infield.
        val state = RacetrackState(tablet, ring, fox = Car(4, 10, dx = 14, dy = 0), owl = Car(12, 22), turn = 0)
        assertTrue("the dot (17, 10) is on the road", Racetrack.onTrack(ring, Pt(17f, 10f)))
        assertTrue("but the line to it leaves the track", Racetrack.moves(state, 0).isEmpty())
        assertFalse(Racetrack.lineOnTrack(ring, Pt(4f, 10f), Pt(17f, 10f)))
        assertTrue("along the road the same line is fine", Racetrack.lineOnTrack(ring, Pt(4f, 4f), Pt(10f, 4f)))
    }

    @Test
    fun theOtherCarsDotIsNotOfferedButAPassOverItIsFine() {
        // Fox at (5, 4) with speed (2, 0) reaches x 6..8: Owl stands on (7, 4).
        val state = RacetrackState(tablet, ring, fox = Car(5, 4, dx = 2, dy = 0), owl = Car(7, 4), turn = 0)
        val moves = Racetrack.moves(state, 0)
        assertFalse("Owl's dot is not offered", moves.any { it.x == 7 && it.y == 4 })
        assertNull("landing on the other car is refused", Racetrack.move(state, 0, 7, 4))
        assertTrue("passing over Owl's dot is fine", moves.any { it.x == 8 && it.y == 4 })
        assertNotNull(Racetrack.move(state, 0, 8, 4))
    }

    @Test
    fun aCarWithNoAllowedDotLeftCrashesInPlaceAndTheTurnIsOver() {
        val stuck = RacetrackState(tablet, ring, fox = Car(18, 3, dx = 2, dy = -2), owl = Car(10, 4), turn = 0)
        val after = Racetrack.settle(stuck)
        assertEquals("Fox stays where it is, speed zero", Car(18, 3, 0, 0), after.fox)
        assertEquals("the turn passes to Owl", 1, after.turn)
        assertEquals("Owl did not move", Car(10, 4), after.owl)
    }

    @Test
    fun theCrashAfterAMoveHandsTheTurnBackToTheMover() {
        // Owl stands at (18, 3) at speed (2, -2): no dot left. Fox moves and Owl crashes at once.
        val state = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(18, 3, dx = 2, dy = -2), turn = 0)
        val played = Racetrack.play(state, RacetrackMove(6, 3, sameAgain = false))!!
        assertEquals("Fox stands on the dot played", Car(6, 3, 1, -1), played.fox)
        assertEquals("Owl crashed in place, speed zero", Car(18, 3, 0, 0), played.owl)
        assertEquals("the turn is back with Fox", 0, played.turn)
    }

    @Test
    fun aCrashSaysWhichCarStopped() {
        // Fox is stuck at (19, 3) with speed (3, -1): on Owl's next move the game finds Fox has
        // no dot left, stops Fox and hands the turn back to Owl.
        val owlMoves = RacetrackState(tablet, ring, fox = Car(19, 3, dx = 3, dy = -1), owl = Car(10, 22), turn = 1)
        val afterOwl = Racetrack.play(owlMoves, Racetrack.moves(owlMoves, 1).first())!!
        assertEquals("Fox stopped where it was, speed zero", Car(19, 3, 0, 0), afterOwl.fox)
        assertEquals("Owl keeps the turn after Fox's missed turn", 1, afterOwl.turn)
        assertEquals(RacetrackNotice(RacetrackNotice.Kind.CRASH, 0), Racetrack.notice(owlMoves, afterOwl))
        // A move that leaves the other car stuck stops it at once, and the words name that car.
        val stuck = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(18, 3, dx = 2, dy = -2), turn = 0)
        val played = Racetrack.play(stuck, RacetrackMove(6, 3, sameAgain = false))!!
        assertEquals(Car(18, 3, 0, 0), played.owl)
        assertEquals(RacetrackNotice(RacetrackNotice.Kind.CRASH, 1), Racetrack.notice(stuck, played))
    }

    @Test
    fun theLapIsAnnouncedAndTheOtherGetsOneLastMove() {
        val before = RacetrackState(tablet, ring, fox = Car(8, 4, dx = 2, dy = 0), owl = Car(15, 22), turn = 0)
        val after = Racetrack.play(before, RacetrackMove(11, 4, sameAgain = false))!!
        assertEquals(RacetrackNotice(RacetrackNotice.Kind.LAST_MOVE, 0), Racetrack.notice(before, after))
        // Owl's own lap is the one that is announced: "Owl is across. Fox has one last move".
        val owlOn = RacetrackState(tablet, ring, fox = Car(15, 22), owl = Car(8, 4, dx = 2, dy = 0), turn = 1)
        val owlDone = Racetrack.play(owlOn, RacetrackMove(11, 4, sameAgain = false))!!
        assertEquals(RacetrackNotice(RacetrackNotice.Kind.LAST_MOVE, 1), Racetrack.notice(owlOn, owlDone))
    }

    @Test
    fun aMoveBackwardsOverTheLineIsWrongWayAndAnOrdinaryMoveSaysNothing() {
        val back = RacetrackState(tablet, ring, fox = Car(12, 4, dx = -2, dy = 0), owl = Car(15, 22), turn = 0)
        val after = Racetrack.play(back, RacetrackMove(9, 4, sameAgain = false))!!
        assertEquals(RacetrackNotice(RacetrackNotice.Kind.WRONG_WAY, 0), Racetrack.notice(back, after))
        val ordinary = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(15, 22), turn = 0)
        val next = Racetrack.play(ordinary, RacetrackMove(6, 3, sameAgain = false))!!
        assertNull("an ordinary move says nothing", Racetrack.notice(ordinary, next))
    }

    @Test
    fun padOptionsAreTheRealMovesInAllEightDirectionsAndAtHighSpeed() {
        val standing = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(12, 12), turn = 0)
        val eight = Racetrack.padOptions(standing, 0)
        assertEquals("nine pad buttons", 9, eight.size)
        val middle = eight[4]
        assertEquals("middle from standstill is empty", 0, middle.vx)
        assertEquals("middle from standstill is empty", 0, middle.vy)
        assertNull("no same-again dot from standstill", middle.move)
        for ((i, opt) in eight.withIndex()) {
            val side = i % 3 - 1
            val up = i / 3 - 1
            assertEquals("side $i", side, opt.side)
            assertEquals("up $i", up, opt.up)
            assertEquals("vx $i", side, opt.vx)
            assertEquals("vy $i", up, opt.vy)
            if (i == 4) continue
            assertNotNull("one dot ${opt.vx},${opt.vy} is allowed", opt.move)
            assertEquals("the target dot is car + vector", 5 + opt.vx to 4 + opt.vy, opt.move!!.x to opt.move.y)
            assertFalse("only the middle is same again", opt.sameAgain)
        }
        assertTrue("the middle is same again", middle.sameAgain)

        // At speed (3, 0): left column 2 right, middle 3 right, right column 4 right; top row
        // one dot up, bottom row one dot down; every arrow is the real vector it plays.
        val fast = RacetrackState(tablet, ring, fox = Car(8, 4, dx = 3, dy = 0), owl = Car(15, 20), turn = 0)
        val nine = Racetrack.padOptions(fast, 0)
        assertEquals("left middle: 2 right", 2 to 0, nine[3].vx to nine[3].vy)
        assertEquals("middle: 3 right", 3 to 0, nine[4].vx to nine[4].vy)
        assertEquals("right middle: 4 right", 4 to 0, nine[5].vx to nine[5].vy)
        assertEquals("top middle: 3 right, 1 up", 3 to -1, nine[1].vx to nine[1].vy)
        assertEquals("bottom middle: 3 right, 1 down", 3 to 1, nine[7].vx to nine[7].vy)
        for (opt in nine) {
            assertNotNull("high-speed move ${opt.vx},${opt.vy} is allowed on the straight", opt.move)
            assertEquals("played dot equals car + arrow", 8 + opt.vx to 4 + opt.vy, opt.move!!.x to opt.move.y)
        }
    }

    @Test
    fun momentumGuideIsOnRoadWhenTheSameAgainMoveFitsAndStopsAtTheEdgeWithACross() {
        val standing = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(12, 12), turn = 0)
        assertNull("no momentum guide from standstill", Racetrack.momentum(standing, 0))
        val onRoad = RacetrackState(tablet, ring, fox = Car(5, 4, dx = 2, dy = 0), owl = Car(12, 12), turn = 0)
        val on = Racetrack.momentum(onRoad, 0)!!
        assertFalse("same-again on the road", on.offRoad)
        assertEquals("to the same-again dot", Pt(7f, 4f), on.to)
        val offRoad = RacetrackState(tablet, ring, fox = Car(10, 4, dx = 0, dy = 5), owl = Car(12, 12), turn = 0)
        val off = Racetrack.momentum(offRoad, 0)!!
        assertTrue("the straight leaves the road", off.offRoad)
        assertEquals("it stops at the road edge, not the off-road dot", 6f, off.to.y, 0.01f)
        assertEquals("on the same line", 10f, off.to.x, 0.01f)
        assertTrue("the end lies on the road", Racetrack.onTrack(ring, off.to))
    }

    @Test
    fun momentumFromTheRoadEdgePointsOutOutwardAndIsStillOffRoad() {
        val edge = RacetrackState(tablet, ring, fox = Car(10, 2, dx = 0, dy = -1), owl = Car(12, 12), turn = 0)
        val g = Racetrack.momentum(edge, 0)!!
        assertTrue("leaves the road at once", g.offRoad)
        assertEquals("starts on the car", Pt(10f, 2f), g.from)
        assertEquals("the edge point is the car itself", Pt(10f, 2f), g.to)
    }

    @Test
    fun aTooFastCrashIsToldApartFromACrashBlockedOnlyByTheOtherCar() {
        val tooFast = RacetrackState(tablet, ring, fox = Car(19, 3, dx = 3, dy = -1), owl = Car(10, 22), turn = 1)
        assertEquals("Fox has no dot", 0, Racetrack.moves(tooFast, 0).size)
        assertTrue("nothing on the road at that speed", Racetrack.crashTooFast(tooFast, 0))
        // One allowed target exists ignoring the other car, and Owl stands on it.
        val blocked = RacetrackState(tablet, ring, fox = Car(2, 2, dx = -3, dy = 1), owl = Car(0, 4), turn = 0)
        assertEquals("Owl blocks the only dot", 0, Racetrack.moves(blocked, 0).size)
        assertFalse("the other car alone blocks the way", Racetrack.crashTooFast(blocked, 0))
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
        val state = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(15, 22), turn = 0)
        val marked = RacetrackMove(6, 3, sameAgain = false)
        assertEquals(MoveResult.Accepted(marked), strokeTo(state, 0, 6, 3))
        val played = Racetrack.play(state, marked)
        assertEquals("the car stands on the dot drawn to with the move as its speed", Car(6, 3, 1, -1), played!!.fox)
        assertEquals("turn passes", 1, played.turn)
    }

    @Test
    fun theSameAgainDotIsOfferedWithItsMarkAndPlayedTheSameWay() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4, dx = 3, dy = 0), owl = Car(15, 22), turn = 0)
        val result = strokeTo(state, 0, 8, 4)
        assertEquals(MoveResult.Accepted(RacetrackMove(8, 4, sameAgain = true)), result)
        val played = Racetrack.play(state, (result as MoveResult.Accepted).move)
        assertEquals("same again keeps the speed", Car(8, 4, 3, 0), played!!.fox)
    }

    @Test
    fun theLineHasToStartAtTheCar() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(15, 22), turn = 0)
        val a = Racetrack.point(state.area, 4, 4)
        val b = Racetrack.point(state.area, 5, 3)
        assertEquals(
            MoveResult.Rejected("Start the line at your car"),
            Racetrack.readMove(state, listOf(line(a.x, a.y, b.x, b.y))),
        )
    }

    @Test
    fun theLineHasToEndOnADot() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(15, 22), turn = 0)
        val s = Racetrack.cell(state.area)
        val a = Racetrack.point(state.area, 5, 4)
        val off = Racetrack.point(state.area, 6, 3)
        // Half a dot past the marked dot (6, 3): on the grid, nowhere near a dot.
        val result = Racetrack.readMove(state, listOf(line(a.x, a.y, off.x + s * 0.5f, off.y + s * 0.5f)))
        assertEquals(MoveResult.Rejected("End the line on a dot"), result)
    }

    @Test
    fun aDotThatIsNotMarkedIsRefused() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(15, 22), turn = 0)
        assertEquals(MoveResult.Rejected("Draw to one of the marked dots"), strokeTo(state, 0, 7, 4))
        assertEquals(MoveResult.Rejected("Draw to one of the marked dots"), strokeTo(state, 0, 5, 4))
    }

    @Test
    fun nothingDrawnIsRefused() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(15, 22), turn = 0)
        assertEquals(MoveResult.Rejected("Draw from your car to a dot"), Racetrack.readMove(state, emptyList()))
    }

    @Test
    fun aLooseEndSnapsToTheMarkedDotItLandsOn() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(15, 22), turn = 0)
        val s = Racetrack.cell(state.area)
        val a = Racetrack.point(state.area, 5, 4)
        val b = Racetrack.point(state.area, 6, 3)
        val near = Racetrack.readMove(state, listOf(line(a.x, a.y, b.x + s * 0.3f, b.y - s * 0.2f)))
        assertEquals(MoveResult.Accepted(RacetrackMove(6, 3, sameAgain = false)), near)
        val far = Racetrack.readMove(state, listOf(line(a.x, a.y, b.x + s * 0.5f, b.y)))
        assertEquals(MoveResult.Rejected("End the line on a dot"), far)
    }

    @Test
    fun owlDrawsTheMoveOnOwlSTurn() {
        val state = RacetrackState(tablet, ring, fox = Car(5, 4), owl = Car(15, 22), turn = 1)
        assertEquals(MoveResult.Accepted(RacetrackMove(14, 21, sameAgain = false)), strokeTo(state, 1, 14, 21))
        val p = Racetrack.point(state.area, 5, 4)
        val q = Racetrack.point(state.area, 6, 3)
        assertEquals(
            "Fox's car is not a valid start for Owl",
            MoveResult.Rejected("Start the line at your car"),
            Racetrack.readMove(state, listOf(line(p.x, p.y, q.x, q.y))),
        )
    }

    // --- one lap: the start line, crossing it backwards, the last move and the result ---

    @Test
    fun bothCarsStartSideBySideOnTheStartLine() {
        for (track in listOf(ring) + RacetrackTracks.ready) {
            val line = track.startLine
            val fox = Pt(line.foxDot.first.toFloat(), line.foxDot.second.toFloat())
            val owl = Pt(line.owlDot.first.toFloat(), line.owlDot.second.toFloat())
            assertTrue("Fox's start dot is on the road", Racetrack.onTrack(track, fox))
            assertTrue("Owl's start dot is on the road", Racetrack.onTrack(track, owl))
            assertTrue("different dots", line.foxDot != line.owlDot)
            assertEquals("Fox stands on the start line", 0f, line.side(fox.x, fox.y), 0.001f)
            assertEquals("Owl stands on the start line", 0f, line.side(owl.x, owl.y), 0.001f)
            assertEquals("side by side across the road", 2f, kotlin.math.hypot(owl.x - fox.x, owl.y - fox.y), 0.001f)
            val race = Racetrack.start(tablet, track)
            assertEquals(Car(line.foxDot.first, line.foxDot.second), race.fox)
            assertEquals(Car(line.owlDot.first, line.owlDot.second), race.owl)
            assertEquals("Fox moves first", 0, race.turn)
            assertEquals("no lap yet", 0, race.foxCrossings)
            assertEquals("no lap yet", 0, race.owlCrossings)
            assertFalse(race.finished(0))
            assertNull("the race is on", Racetrack.outcome(race))
        }
    }

    @Test
    fun theStartDotsOfTheReadyTracksSitOnTheTopStraight() {
        // All three ready tracks start on the top straight, running to the right: Fox left of it, Owl right.
        for (track in RacetrackTracks.ready) {
            val line = track.startLine
            assertEquals("the lap runs to the right", 1f, line.normal.x, 0.001f)
            assertEquals("Fox and Owl share the column", line.foxDot.first, line.owlDot.first)
            assertTrue("Fox above the centreline, Owl below it", line.foxDot.second < line.owlDot.second)
        }
    }

    @Test
    fun theRingStartsAtTenThreeAndTenFive() {
        val line = ring.startLine
        assertEquals(10 to 3, line.foxDot)
        assertEquals(10 to 5, line.owlDot)
        assertEquals("the lap runs to the right", 1f, line.normal.x, 0.001f)
        assertEquals("past the line is x beyond 10", 2f, line.side(12f, 4f), 0.001f)
        assertEquals("behind the line is x before 10", -1f, line.side(9f, 4f), 0.001f)
    }

    @Test
    fun crossingTheStartLineForwardCountsALap() {
        val s0 = RacetrackState(tablet, ring, fox = Car(8, 4, dx = 2, dy = 0), owl = Car(15, 22), turn = 0)
        val s1 = Racetrack.play(s0, RacetrackMove(11, 4, sameAgain = false))!!
        assertEquals("crossing forward is one lap", 1, s1.foxCrossings)
        assertTrue("Fox finished", s1.finished(0))
        assertTrue("Owl gets one last move", s1.lastChance)
        assertEquals("it is Owl's turn", 1, s1.turn)
        assertNull("the race is not decided yet", Racetrack.outcome(s1))
        assertEquals("Owl's crossing count is untouched", 0, s1.owlCrossings)
    }

    @Test
    fun crossingBackwardsCountsMinusOneSoTheShortcutDoesNotWork() {
        val s0 = RacetrackState(tablet, ring, fox = Car(12, 4, dx = -2, dy = 0), owl = Car(15, 22), turn = 0)
        val s1 = Racetrack.play(s0, RacetrackMove(9, 4, sameAgain = false))!!
        assertEquals("backwards over the line is minus one", -1, s1.foxCrossings)
        assertFalse("a backward crossing is no lap", s1.finished(0))
        assertNull("the race goes on", Racetrack.outcome(s1))
        assertFalse("no last move is handed out", s1.lastChance)
        // Driving forward over the line again only gets the count back to zero.
        val s2 = RacetrackState(tablet, ring, fox = Car(8, 4, dx = 3, dy = 0), owl = Car(15, 22), turn = 0, foxCrossings = -1)
        val s3 = Racetrack.play(s2, RacetrackMove(11, 4, sameAgain = false))!!
        assertEquals("still no lap", 0, s3.foxCrossings)
        assertFalse(s3.finished(0))
        assertFalse("no last move yet", s3.lastChance)
    }

    @Test
    fun standingOnTheStartLineCountsAsPastIt() {
        // From behind the line onto it: already past it, so that move is a lap.
        val onto = Racetrack.play(
            RacetrackState(tablet, ring, fox = Car(7, 4, dx = 3, dy = 0), owl = Car(15, 22), turn = 0),
            RacetrackMove(10, 4, sameAgain = true),
        )!!
        assertEquals("landing on the line counts as past it", 1, onto.foxCrossings)
        // Standing on the line and driving on forward: no crossing.
        val away = Racetrack.play(
            RacetrackState(tablet, ring, fox = Car(10, 4), owl = Car(15, 22), turn = 0),
            RacetrackMove(11, 4, sameAgain = false),
        )!!
        assertEquals("leaving the line forward is no crossing", 0, away.foxCrossings)
        // Standing on the line and driving off behind it: backwards, minus one.
        val back = Racetrack.play(
            RacetrackState(tablet, ring, fox = Car(10, 4), owl = Car(15, 22), turn = 0),
            RacetrackMove(9, 4, sameAgain = false),
        )!!
        assertEquals("leaving the line backwards is minus one", -1, back.foxCrossings)
        // A car that starts on the line and drives forward never counts the start as a lap.
        val start = Racetrack.start(tablet, ring)
        val driven = Racetrack.play(start, Racetrack.moves(start, 0).first { it.x > start.fox.x })!!
        assertEquals("the start is not a lap", 0, driven.foxCrossings)
    }

    @Test
    fun theFarSideOfTheLoopIsNoLapCrossing() {
        // The oval's start line is the vertical x = 10; the loop crosses that line again at the bottom.
        val oval = RacetrackTracks.oval
        val s0 = RacetrackState(tablet, oval, fox = Car(8, 23, dx = 3, dy = 0), owl = Car(10, 4), turn = 0)
        val far = Racetrack.moves(s0, 0).firstOrNull { it.x == 11 && it.y == 23 }
        assertNotNull("the dot across the bottom is offered", far)
        val s1 = Racetrack.play(s0, far!!)!!
        assertEquals("crossing the same line at the bottom is no lap", 0, s1.foxCrossings)
    }

    @Test
    fun aMoveOnAHairpinThatCrossesTheStartLinesExtensionIsNoLap() {
        // A pen-drawn loop whose return leg runs parallel to the start straight 6 cells below it:
        // the return leg's road edge (y = 8) crosses the start line's extension (x = 10) exactly
        // 4 cells from the start. That is no crossing: it is a different part of the loop.
        val hairpin = Track(
            listOf(Pt(2f, 4f), Pt(18f, 4f), Pt(18f, 22f), Pt(12f, 22f), Pt(12f, 10f), Pt(2f, 10f)),
            start = Pt(10f, 4f),
        )
        assertNull("the hairpin is a valid track", Racetrack.trackRefusal(hairpin.centre))
        assertTrue("(9, 8) lies on the return leg's road", Racetrack.onTrack(hairpin, Pt(9f, 8f)))
        assertTrue("the line (9, 8)-(11, 8) stays on that road", Racetrack.lineOnTrack(hairpin, Pt(9f, 8f), Pt(11f, 8f)))
        assertEquals("no lap for a move along the return leg", 0, Racetrack.crossing(hairpin, Car(9, 8), Car(11, 8)))
        assertEquals("and none backwards either", 0, Racetrack.crossing(hairpin, Car(11, 8), Car(9, 8)))
        assertEquals("the start line itself still counts forward", 1, Racetrack.crossing(hairpin, Car(9, 4), Car(11, 4)))
        assertEquals("and backwards", -1, Racetrack.crossing(hairpin, Car(11, 4), Car(9, 4)))
    }

    @Test
    fun aLineThatLeavesTheRoadBetweenTwoCloseLegsIsRefused() {
        // Legs 4.2 cells apart: the road edges nearly touch and a vertical move across the gap
        // leaves the road for a sliver about 0.2 cells wide, which a 0.2-cell walk steps over.
        val narrow = Track(listOf(Pt(2f, 4f), Pt(18f, 4f), Pt(18f, 8.2f), Pt(2f, 8.2f)), start = Pt(10f, 4f))
        assertNull("a loop with legs 4.2 apart is accepted", Racetrack.trackRefusal(narrow.centre))
        assertTrue("(10, 6) is on the lower leg's road edge", Racetrack.onTrack(narrow, Pt(10f, 6f)))
        assertTrue("(10, 7) is on the upper leg's road", Racetrack.onTrack(narrow, Pt(10f, 7f)))
        assertFalse("the line between them leaves the road", Racetrack.lineOnTrack(narrow, Pt(10f, 6f), Pt(10f, 7f)))
    }

    @Test
    fun foxFinishesFirstAndOwlGetsOneLastMove() {
        val foxFinish = Racetrack.play(
            RacetrackState(tablet, ring, fox = Car(8, 4, dx = 2, dy = 0), owl = Car(15, 22), turn = 0),
            RacetrackMove(11, 4, sameAgain = false),
        )!!
        val owlLast = Racetrack.play(foxFinish, RacetrackMove(14, 21, sameAgain = false))!!
        assertTrue("Owl's last move ends the race", owlLast.over)
        assertEquals("Owl did not finish, so Fox wins", Outcome.Winner(0), Racetrack.outcome(owlLast))
        assertNull("no move after the race is over", Racetrack.play(owlLast, RacetrackMove(15, 22, sameAgain = false)))
    }

    @Test
    fun owlFinishesFirstAndFoxGetsOneLastMove() {
        // Fox stands behind the line, Owl is a move from crossing it.
        val owlFinish = Racetrack.play(
            RacetrackState(tablet, ring, fox = Car(8, 4, dx = 1, dy = 0), owl = Car(7, 4, dx = 2, dy = 0), turn = 1),
            RacetrackMove(10, 4, sameAgain = false),
        )!!
        assertTrue("Owl crossed forward: one lap", owlFinish.finished(1))
        assertEquals("Fox gets one last move", 0, owlFinish.turn)
        assertTrue(owlFinish.lastChance)
        assertNull("the race is not decided yet", Racetrack.outcome(owlFinish))
        val foxLast = Racetrack.play(owlFinish, RacetrackMove(9, 4, sameAgain = false))!!
        assertTrue(foxLast.over)
        assertEquals("Fox did not finish, so Owl wins", Outcome.Winner(1), Racetrack.outcome(foxLast))
    }

    @Test
    fun bothFinishAndTheOneFurtherPastTheLineWins() {
        // Fox already finished on (11, 4); Owl crosses to (12, 4), a cell further past the line.
        val state = RacetrackState(
            tablet, ring, fox = Car(11, 4, dx = 3, dy = 2), owl = Car(8, 4, dx = 3, dy = 0), turn = 1,
            foxCrossings = 1, lastChance = true,
        )
        val owlFarther = Racetrack.play(state, RacetrackMove(12, 4, sameAgain = false))!!
        assertEquals("Owl's last move finished too", 1, owlFarther.owlCrossings)
        assertTrue(owlFarther.over)
        assertEquals("Owl is further past the line", Outcome.Winner(1), Racetrack.outcome(owlFarther))
        // The other way round: Fox's last move lands one cell further past the line than Owl's finish.
        val other = RacetrackState(
            tablet, ring, fox = Car(8, 4, dx = 3, dy = 0), owl = Car(11, 4, dx = 3, dy = 2), turn = 0,
            owlCrossings = 1, lastChance = true,
        )
        val foxFarther = Racetrack.play(other, RacetrackMove(12, 4, sameAgain = false))!!
        assertTrue(foxFarther.over)
        assertEquals("Fox is further past the line", Outcome.Winner(0), Racetrack.outcome(foxFarther))
    }

    @Test
    fun bothFinishingOnTheLineIsADraw() {
        // Fox lands exactly on the line at (10, 4); Owl's last move lands on it at (10, 3): equally far past.
        val state = RacetrackState(
            tablet, ring, fox = Car(10, 4, dx = 3, dy = 0), owl = Car(7, 3, dx = 3, dy = 0), turn = 1,
            foxCrossings = 1, lastChance = true,
        )
        val owlOnLine = Racetrack.play(state, RacetrackMove(10, 3, sameAgain = true))!!
        assertTrue("landing on the line finished Owl", owlOnLine.finished(1))
        assertTrue("the last move ended the race", owlOnLine.over)
        assertEquals("equally far past the line: a draw", Outcome.Draw, Racetrack.outcome(owlOnLine))
    }

    @Test
    fun aLastMoveThatIsACrashStillEndsTheRace() {
        // Owl is parked where no dot is left; Fox crosses the line and Owl's last chance is a crash.
        val foxFinish = Racetrack.play(
            RacetrackState(tablet, ring, fox = Car(8, 4, dx = 2, dy = 0), owl = Car(18, 3, dx = 2, dy = -2), turn = 0),
            RacetrackMove(11, 4, sameAgain = false),
        )!!
        assertTrue("Fox finished and Owl has no dot left", foxFinish.over)
        assertEquals("Owl stays where it is, speed zero", Car(18, 3, 0, 0), foxFinish.owl)
        assertEquals(Outcome.Winner(0), Racetrack.outcome(foxFinish))
    }


    // --- choosing a track: three ready loops, or one closed loop drawn with the pen ---

    @Test
    fun theThreeReadyTracksPassEveryCheck() {
        assertEquals("three ready tracks", 3, RacetrackTracks.ready.size)
        for (track in RacetrackTracks.ready) {
            assertNull("a ready track is a valid loop", Racetrack.trackRefusal(track.centre))
            assertEquals("its start lies on the centreline", 0f, Racetrack.distanceTo(track, track.start), 0.01f)
            assertTrue(
                "a loop is at least ${Racetrack.MIN_TRACK_LENGTH} cells long",
                Racetrack.loopLength(track.centre) >= Racetrack.MIN_TRACK_LENGTH,
            )
        }
    }

    // --- the road border: two cells off the centreline, with no loops at tight corners ---

    @Test
    fun noRoadEdgeCrossesItselfOnAnyTrack() {
        // The ready tracks, a smooth loop with ends tighter than the road is wide, and a loop
        // drawn with the pen round sharp corners.
        val sharpEllipse = ellipseTrack(4f, 10f)
        val rectangle = listOf(Pt(5f, 5f), Pt(15f, 5f), Pt(15f, 21f), Pt(5f, 21f), Pt(5f, 5f))
        val drawn = (Racetrack.trackFromStrokes(tablet, listOf(pen(rectangle))) as? MoveResult.Accepted<*>)?.move as? Track
        assertNotNull("a loop drawn round sharp corners is a track", drawn)
        for (track in RacetrackTracks.ready + listOf(sharpEllipse, drawn!!)) {
            val (l, r) = Racetrack.roadEdges(track)
            assertTrue("an edge keeps points: ${l.size} / ${r.size}", l.size >= 4 && r.size >= 4)
            assertFalse("the left edge of the loop crosses itself", Racetrack.selfCrosses(l))
            assertFalse("the right edge of the loop crosses itself", Racetrack.selfCrosses(r))
            for (p in l + r) {
                assertTrue(
                    "no edge point lies further out than the road: ${Racetrack.distanceTo(track, p)}",
                    Racetrack.distanceTo(track, p) <= Racetrack.ROAD_HALF + 0.02f,
                )
            }
            val exact = (l + r).count { kotlin.math.abs(Racetrack.distanceTo(track, it) - Racetrack.ROAD_HALF) < 0.01f }
            assertTrue("the edge points sit ${Racetrack.ROAD_HALF} cells off the centreline", exact >= (l.size + r.size) * 0.8)
        }
    }

    @Test
    fun theTrimTakesTheLoopsOutOfACrossingBorder() {
        // A bowtie cross itself; the trim leaves one simple border through the crossing point.
        val bowtie = listOf(Pt(0f, 0f), Pt(4f, 4f), Pt(4f, 0f), Pt(0f, 4f))
        assertTrue("the untrimmed border crosses itself", Racetrack.selfCrosses(bowtie))
        val trimmed = Racetrack.trimLoops(bowtie)
        assertFalse("the trimmed border is simple", Racetrack.selfCrosses(trimmed))
        assertTrue("it keeps the crossing point", trimmed.any { kotlin.math.abs(it.x - 2f) < 0.01f && kotlin.math.abs(it.y - 2f) < 0.01f })
    }

    private fun ellipseTrack(rx: Float, ry: Float, n: Int = 60, cx: Float = 10f, cy: Float = 13f): Track =
        Track(
            (0 until n).map { i ->
                val a = Math.toRadians(-90.0 + 360.0 * i / n)
                Pt(cx + rx * Math.cos(a).toFloat(), cy + ry * Math.sin(a).toFloat())
            },
            start = Pt(cx, cy - ry),
        )



    /** A node of the lap search: the car, its crossing count, its depth and the node it came from. */
    private class LapNode(val car: Car, val crossings: Int, val depth: Int, val parent: LapNode?)

    /**
     * The shortest lap on [track] for one car alone: the other car stands nowhere, so no dot is
     * blocked. Breadth-first over the car's dot, speed and crossing count, so the first finish
     * found is the shortest lap. Null when the track cannot be lapped.
     */
    private fun shortestLap(track: Track): List<Car>? {
        val (fx, fy) = track.startLine.foxDot
        val nowhere = Car(-1, -1)
        val root = LapNode(Car(fx, fy), 0, 0, null)
        val seen = HashSet<String>()
        seen.add("$fx,$fy,0,0,0")
        val queue = ArrayDeque<LapNode>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val state = RacetrackState(tablet, track, fox = node.car, owl = nowhere, turn = 0, foxCrossings = node.crossings)
            for (m in Racetrack.moves(state, 0)) {
                val after = Racetrack.play(state, m) ?: continue
                if (after.finished(0)) {
                    val path = ArrayList<Car>()
                    path.add(after.fox)
                    var n: LapNode? = node
                    while (n != null) {
                        path.add(n.car)
                        n = n.parent
                    }
                    path.reverse()
                    return path
                }
                val next = Car(m.x, m.y, m.x - node.car.x, m.y - node.car.y)
                val key = "${next.x},${next.y},${next.dx},${next.dy},${after.foxCrossings}"
                if (seen.add(key)) queue.add(LapNode(next, after.foxCrossings, node.depth + 1, node))
            }
        }
        return null
    }

    /** Whether the lap really goes round: every centre point of the loop lies near a point of the driven path. */
    private fun goesAllTheWayRound(track: Track, path: List<Car>): Boolean {
        val points = ArrayList<Pt>()
        for (i in 0 until path.size - 1) {
            val a = path[i]
            val b = path[i + 1]
            val len = kotlin.math.hypot((b.x - a.x).toFloat(), (b.y - a.y).toFloat())
            val steps = maxOf(1, kotlin.math.ceil(len / 0.25f).toInt())
            for (k in 0 until steps) {
                val t = k.toFloat() / steps
                points.add(Pt(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
            }
        }
        points.add(Pt(path.last().x.toFloat(), path.last().y.toFloat()))
        return track.centre.all { c -> points.any { kotlin.math.hypot(it.x - c.x, it.y - c.y) <= Racetrack.ROAD_HALF + 0.6f } }
    }

    @Test
    fun everyReadyTrackLapsInSixteenToTwentyTwoMoves() {
        for (track in RacetrackTracks.ready) {
            val lap = shortestLap(track)
            assertNotNull("a ready track can be lapped", lap)
            assertTrue("a perfect lap takes 16 to 22 moves, took ${lap!!.size}", lap.size in 16..22)
            assertTrue("the shortest lap goes all the way round", goesAllTheWayRound(track, lap))
        }
    }

    @Test
    fun aDrawnTrackLapsTooAndGoesAllTheWayRound() {
        val result = Racetrack.trackFromStrokes(tablet, listOf(drawnEllipse(7f, 9f, -90.0, 360.0)))
        val track = (result as MoveResult.Accepted<*>).move as Track
        val lap = shortestLap(track)
        assertNotNull("a drawn track can be lapped", lap)
        assertTrue("the lap is a real lap, not a wiggle at the line", lap!!.size >= 8)
        assertTrue("the shortest lap goes all the way round", goesAllTheWayRound(track, lap))
    }

    /** Board pixels of a grid point. */
    private fun board(gx: Float, gy: Float): Pt {
        val s = Racetrack.cell(tablet)
        val o = Racetrack.origin(tablet)
        return Pt(o.x + gx * s, o.y + gy * s)
    }

    /** One pen stroke through the given grid points. */
    private fun pen(points: List<Pt>): Stroke = Stroke(points.map { pt(board(it.x, it.y).x, board(it.x, it.y).y) })

    /** An ellipse drawn round the grid centre, [fromDeg] to [fromDeg + sweepDeg], in [n] pen samples. */
    private fun drawnEllipse(rx: Float, ry: Float, fromDeg: Double, sweepDeg: Double, n: Int = 48, cx: Float = 10f, cy: Float = 13f): Stroke =
        pen((0..n).map { i ->
            val a = Math.toRadians(fromDeg + sweepDeg * i / n)
            val x = cx + rx * Math.cos(a).toFloat()
            val y = cy + ry * Math.sin(a).toFloat()
            Pt(x, y)
        })

    @Test
    fun aClosedLoopDrawnWithThePenBecomesATrack() {
        val result = Racetrack.trackFromStrokes(tablet, listOf(drawnEllipse(7f, 9f, -90.0, 360.0)))
        assertTrue("a closed pen loop is accepted: $result", result is MoveResult.Accepted<*>)
        val track = (result as MoveResult.Accepted<*>).move as Track
        assertTrue("the loop is long enough", Racetrack.loopLength(track.centre) >= Racetrack.MIN_TRACK_LENGTH)
        assertTrue("every centre point is on the road", track.centre.all { Racetrack.distanceTo(track, it) < 0.01f })
        assertTrue("the smoothed loop has many points", track.centre.size > 30)
        // A drawn track has a start line too: two dots on its road, side by side, and Fox can set off.
        val line = track.startLine
        val foxDot = Pt(line.foxDot.first.toFloat(), line.foxDot.second.toFloat())
        val owlDot = Pt(line.owlDot.first.toFloat(), line.owlDot.second.toFloat())
        assertTrue("Fox's start dot is on the road", Racetrack.onTrack(track, foxDot))
        assertTrue("Owl's start dot is on the road", Racetrack.onTrack(track, owlDot))
        assertTrue("different start dots", line.foxDot != line.owlDot)
        assertEquals("Fox stands on the start line", 0f, line.side(foxDot.x, foxDot.y), 0.001f)
        assertEquals("Owl stands on the start line", 0f, line.side(owlDot.x, owlDot.y), 0.001f)
        val race = Racetrack.start(tablet, track)
        assertTrue("Fox has somewhere to drive", Racetrack.moves(race, 0).isNotEmpty())
        assertTrue("Owl has somewhere to drive", Racetrack.moves(race, 1).isNotEmpty())
    }

    @Test
    fun aLoopThatIsNotClosedIsRefused() {
        val result = Racetrack.trackFromStrokes(tablet, listOf(drawnEllipse(7f, 9f, -90.0, 270.0)))
        assertEquals(MoveResult.Rejected("Draw one closed loop"), result)
    }

    @Test
    fun aLoopThatIsTooShortIsRefused() {
        val result = Racetrack.trackFromStrokes(tablet, listOf(drawnEllipse(3f, 3f, -90.0, 360.0, 32)))
        assertEquals(MoveResult.Rejected("The track is too short"), result)
    }

    @Test
    fun aLoopThatLeavesThePageIsRefused() {
        val result = Racetrack.trackFromStrokes(tablet, listOf(drawnEllipse(10f, 13f, -90.0, 360.0)))
        assertEquals(MoveResult.Rejected("The track leaves the page"), result)
    }

    @Test
    fun aLoopThatCrossesItselfIsRefused() {
        // A figure of eight: 48.9 cells long, closed, inside the page, crossing itself at (10, 13).
        val fig8 = pen((0 until 60).map { i ->
            val t = 2 * Math.PI * i / 60
            Pt(10f + 7f * Math.cos(t).toFloat(), 13f + 9f * Math.sin(t).toFloat() * Math.cos(t).toFloat())
        })
        assertEquals(MoveResult.Rejected("The track crosses itself"), Racetrack.trackFromStrokes(tablet, listOf(fig8)))
    }

    @Test
    fun aLoopWhoseTwoPartsComeTooCloseIsRefused() {
        // A long thin stadium: its two 11-cell legs run 3 cells apart, so their road edges would touch.
        val thin = drawnEllipse(1.5f, 11f, -90.0, 360.0, 60)
        assertEquals(MoveResult.Rejected("Two parts of the track are too close"), Racetrack.trackFromStrokes(tablet, listOf(thin)))
        // The same rule on the bare centreline: a 42-cell hairpin whose legs are 3 cells apart.
        val hairpin = listOf(Pt(4f, 3f), Pt(4f, 21f), Pt(7f, 21f), Pt(7f, 3f))
        assertEquals(42f, Racetrack.loopLength(hairpin), 0.01f)
        assertEquals("Two parts of the track are too close", Racetrack.trackRefusal(hairpin))
    }
}
