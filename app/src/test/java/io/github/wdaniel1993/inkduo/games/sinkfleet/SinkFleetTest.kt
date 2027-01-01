package io.github.wdaniel1993.inkduo.games.sinkfleet

import io.github.wdaniel1993.inkduo.core.TestInk
import io.github.wdaniel1993.inkduo.core.data.parseJson
import io.github.wdaniel1993.inkduo.core.data.stringify
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.Random

class SinkFleetTest {

    private val area = Area(0f, 0f, 800f, 1168f)
    private val seas get() = SinkFleetGeometry.seas(area)

    // Deterministic legal fleets: rows 0, 2, 4, 6 for Fox and rows 1, 3, 5, 7 for Owl's own sea.
    private val foxFleet = listOf(listOf(0, 1, 2, 3), listOf(16, 17, 18), listOf(32, 33, 34), listOf(48, 49))
    private val owlFleet = listOf(listOf(9, 10, 11, 12), listOf(25, 26, 27), listOf(41, 42, 43), listOf(57, 58))

    private fun placing(starter: Int = 0): SinkFleetState =
        SinkFleet.start(GameOptions(area, mapOf("starter" to starter.toString())))

    private fun placeLine(state: SinkFleetState, cells: List<Int>): SinkFleetState {
        val sea = SinkFleetGeometry.seas(state.area).big
        val a = SinkFleetGeometry.cellCenter(sea, cells.first())
        val b = SinkFleetGeometry.cellCenter(sea, cells.last())
        val stroke = TestInk.line(a.x, a.y, b.x, b.y)
        val result = SinkFleet.readMove(state, listOf(stroke))
        assertTrue("expected $cells to be accepted: $result", result is MoveResult.Accepted)
        return SinkFleet.play(state, (result as MoveResult.Accepted).move)
    }

    private fun placeFleet(state: SinkFleetState, fleet: List<List<Int>>): SinkFleetState {
        var s = state
        for (ship in fleet) s = placeLine(s, ship)
        return s
    }

    private fun bothReady(starter: Int = 0): SinkFleetState {
        var s = placeFleet(placing(starter), foxFleet)
        s = SinkFleet.ready(s)
        s = placeFleet(s, owlFleet)
        return SinkFleet.ready(s)
    }

    private fun cross(state: SinkFleetState, cell: Int): Stroke {
        val sea = SinkFleetGeometry.seas(state.area).big
        val c = SinkFleetGeometry.cellCenter(sea, cell)
        val d = SinkFleetGeometry.cellSize(sea) * 0.3f
        return Stroke(
            listOf(
                TestInk.pt(c.x - d, c.y - d), TestInk.pt(c.x + d, c.y + d),
                TestInk.pt(c.x + d, c.y - d), TestInk.pt(c.x - d, c.y + d),
            ),
        )
    }

    private fun shoot(state: SinkFleetState, cells: List<Int>): SinkFleetState {
        var s = state
        for (cell in cells) {
            val result = SinkFleet.readMove(s, listOf(cross(s, cell)))
            assertTrue("expected shot $cell accepted: $result", result is MoveResult.Accepted)
            s = SinkFleet.play(s, (result as MoveResult.Accepted).move)
        }
        return s
    }

    @Test
    fun theSeasFitTheBoardAndKeepTheirShape() {
        val s = seas
        assertTrue("big sea inside the board", s.big.left >= area.left && s.big.right <= area.right && s.big.top >= area.top && s.big.bottom <= area.bottom)
        assertTrue("small sea inside the board", s.small.top >= s.big.bottom && s.small.bottom <= area.bottom + 0.01f)
        assertEquals("both seas are square", s.big.width, s.big.height, 0.01f)
        assertEquals("the small sea is square too", s.small.width, s.small.height, 0.01f)
        assertEquals(SinkFleetGeometry.SMALL_SCALE, s.small.width / s.big.width, 0.01f)
        assertEquals("big sea centred", area.left + area.width / 2f, (s.big.left + s.big.right) / 2f, 0.01f)
    }

    @Test
    fun theSeasKeepARowFreeAboveAndBelowSoTheyNeverRestOnTheBoardEdge() {
        // A tall, tight board (height-limited, like 600 x 800 dp and every landscape window):
        // the button row sits right below the board, so the seas keep EDGE_PAD of the height free.
        val tight = Area(0f, 0f, 400f, 500f)
        val s = SinkFleetGeometry.seas(tight)
        val pad = tight.height * SinkFleetGeometry.EDGE_PAD
        assertTrue("the big sea starts below the top pad: ${s.big.top}", s.big.top >= pad - 0.01f)
        assertTrue("the small sea ends above the bottom pad: ${s.small.bottom} in ${tight.height}", s.small.bottom <= tight.height - pad + 0.01f)
        assertTrue("the seas are still as large as the pad allows", s.big.width >= (tight.height - 2 * pad) / (1f + SinkFleetGeometry.GAP_SCALE + SinkFleetGeometry.SMALL_SCALE) - 0.01f)
    }

    @Test
    fun aHorizontalAndAVerticalLinePlaceShips() {
        var s = placeLine(placing(), listOf(16, 17, 18, 19))
        assertEquals(listOf(Ship(listOf(16, 17, 18, 19))), s.fleets[0])
        s = placeLine(s, listOf(5, 13, 21))
        assertEquals(listOf(Ship(listOf(5, 13, 21))), listOf(s.fleets[0][1]))
        assertEquals(SinkPhase.PLACE, s.phase)
        assertEquals(0, s.turn)
    }

    @Test
    fun shipRulesAreRefusedWithTheirReasons() {
        var s = placeLine(placing(), listOf(16, 17, 18, 19)) // the 4
        // 5 cells: not a size in the fleet
        val five = lineStroke(listOf(32, 33, 34, 35, 36))
        assertEquals(SinkFleet.MSG_SHIP_LENGTH, (SinkFleet.readMove(s, listOf(five)) as MoveResult.Rejected).message)
        // a tap: one cell only
        val c = SinkFleetGeometry.cellCenter(seas.big, 40)
        val tap = Stroke(listOf(TestInk.pt(c.x, c.y)))
        assertEquals(SinkFleet.MSG_SHIP_LENGTH, (SinkFleet.readMove(s, listOf(tap)) as MoveResult.Rejected).message)
        // a diagonal wiggle across two rows is not a straight line
        val a = SinkFleetGeometry.cellCenter(seas.big, 24)
        val b = SinkFleetGeometry.cellCenter(seas.big, 33)
        val diagonal = TestInk.line(a.x, a.y, b.x, b.y)
        assertEquals(SinkFleet.MSG_STRAIGHT, (SinkFleet.readMove(s, listOf(diagonal)) as MoveResult.Rejected).message)
        // touching, corner included: row 2 cells 20,21 (2) touches the 4 at 16..19 at its corner (row 3? no:
        // 20 is one cell below 19?) -> 16..19 is row 2, so put the 2-ship in row 3 cells 20,21 instead
        s = placeLine(s, listOf(32, 33, 34)) // the first 3, row 4
        val touchSide = lineStroke(listOf(40, 41)) // row 5, next to the row-4 ship
        assertEquals(SinkFleet.MSG_TOUCH, (SinkFleet.readMove(s, listOf(touchSide)) as MoveResult.Rejected).message)
        val touchCorner = lineStroke(listOf(43, 44)) // row 5 cols 3,4: 43 touches 34 at a corner
        assertEquals(SinkFleet.MSG_TOUCH, (SinkFleet.readMove(s, listOf(touchCorner)) as MoveResult.Rejected).message)
        // the second 3 is still there, the 2 is not used yet: place the 2, then no 2 left
        s = placeLine(s, listOf(56, 57))
        val anotherTwo = lineStroke(listOf(62, 63))
        assertEquals(SinkFleet.MSG_NO_SHIP, (SinkFleet.readMove(s, listOf(anotherTwo)) as MoveResult.Rejected).message)
        // a stroke starting outside the sea
        val out = TestInk.line(seas.big.left - SinkFleetGeometry.cellSize(seas.big), seas.big.top + 2f, seas.big.left + 100f, seas.big.top + 2f)
        assertEquals(SinkFleet.MSG_INSIDE, (SinkFleet.readMove(placing(), listOf(out)) as MoveResult.Rejected).message)
    }

    private fun lineStroke(cells: List<Int>): Stroke {
        val a = SinkFleetGeometry.cellCenter(seas.big, cells.first())
        val b = SinkFleetGeometry.cellCenter(seas.big, cells.last())
        return TestInk.line(a.x, a.y, b.x, b.y)
    }

    @Test
    fun placeThemForMeFillsTheRestAndEveryFleetIsLegal() {
        val seeded = placeLine(placing(), listOf(0, 1, 2, 3))
        for (seed in 1L..40L) {
            val filled = SinkFleet.autoPlace(seeded, Random(seed))
            assertTrue(SinkFleet.fleetComplete(filled, 0))
            assertEquals(SHIP_SIZES.sorted(), filled.fleets[0].map { it.size }.sorted())
            assertEquals("the placed ship stays", listOf(0, 1, 2, 3), filled.fleets[0][0].cells)
            for (i in filled.fleets[0].indices) for (j in i + 1 until filled.fleets[0].size) {
                assertFalse("ships never touch", SinkFleet.touchesAny(filled.fleets[0][i].cells, listOf(filled.fleets[0][j].cells)))
            }
            val whole = SinkFleet.randomFleet(Random(seed * 7))
            assertEquals(SHIP_SIZES.sorted(), whole.map { it.size }.sorted())
        }
    }

    @Test
    fun readyPassesTheTabletThenStartsWithTheStarter() {
        var s = placeFleet(placing(starter = 1), foxFleet)
        assertFalse("the fleet is not ready before Ready", s.ready[0])
        s = SinkFleet.ready(s)
        assertTrue(s.ready[0])
        assertFalse(s.ready[1])
        assertEquals(1, s.turn)
        assertEquals(SinkPhase.PLACE, s.phase)
        s = placeFleet(s, owlFleet)
        s = SinkFleet.ready(s)
        assertEquals(SinkPhase.SHOOT, s.phase)
        assertEquals("the starter shoots first", 1, s.turn)
        assertEquals(emptyList<Int>(), s.pending)
    }

    @Test
    fun readyNeedsTheWholeFleet() {
        val s = placeLine(placing(), listOf(16, 17, 18, 19))
        assertFalse(SinkFleet.fleetComplete(s, 0))
        try {
            SinkFleet.ready(s)
            fail("an incomplete fleet cannot be ready")
        } catch (expected: IllegalArgumentException) {
            // expected
        }
    }

    @Test
    fun threeShotsResolveTogetherOnTheThird() {
        var s = bothReady()
        // Fox (player 0, star of this game) shoots at Owl's sea (9..12, 25..27, 41..43, 57, 58)
        val shot1 = 9 // hit
        val shot2 = 0 // miss
        val shot3 = 25 // hit
        s = shoot(s, listOf(shot1))
        assertEquals(listOf(9), s.pending)
        assertEquals(emptyList<Int>(), s.shots[1])
        assertEquals("results are not shown after the first shot", SinkPhase.SHOOT, s.phase)
        s = shoot(s, listOf(shot2))
        assertEquals(listOf(9, 0), s.pending)
        assertEquals(SinkPhase.SHOOT, s.phase)
        // the same cell twice is refused, and a cross spanning two cells is not a shot
        assertEquals(SinkFleet.MSG_ALREADY_SHOT, (SinkFleet.readMove(s, listOf(cross(s, 9))) as MoveResult.Rejected).message)
        val c0 = SinkFleetGeometry.cellCenter(seas.big, 14)
        val c1 = SinkFleetGeometry.cellCenter(seas.big, 15)
        val wide = TestInk.line(c0.x, c0.y, c1.x, c1.y)
        assertEquals(SinkFleet.MSG_ONE_CELL, (SinkFleet.readMove(s, listOf(wide)) as MoveResult.Rejected).message)
        s = shoot(s, listOf(shot3))
        assertEquals(SinkPhase.RESULTS, s.phase)
        assertEquals(emptyList<Int>(), s.pending)
        assertEquals(listOf(9, 0, 25), s.shots[1])
        assertEquals("all three results are there together", SinkFleet.sunkShips(s, 1), emptyList<Ship>())
        // no shot while the results are on screen
        assertEquals(SinkFleet.MSG_DONE_FIRST, (SinkFleet.readMove(s, listOf(cross(s, 20))) as MoveResult.Rejected).message)
        // Done passes the turn to Owl
        s = SinkFleet.done(s)
        assertEquals(SinkPhase.SHOOT, s.phase)
        assertEquals(1, s.turn)
        assertEquals(listOf(1, 0), s.turns)
    }

    @Test
    fun sunkShipsShowTheirCellsAndFewerThanThreeCellsLeftFiresAtThose() {
        // Owl's 2-ship is at 57, 58: sink it in one turn
        var s = bothReady()
        s = shoot(s, listOf(57, 58, 63))
        assertEquals(SinkPhase.RESULTS, s.phase)
        assertEquals(listOf(Ship(listOf(57, 58))), SinkFleet.sunkShips(s, 1))
        // 62 cells shot already: only two are left, so a turn is two shots
        var late = bothReady()
        val all = (0 until 64).toList()
        late = late.copy(shots = listOf(emptyList(), all.take(62)), pending = emptyList())
        assertEquals(2, SinkFleet.shotsThisTurn(late))
        late = shoot(late, listOf(62))
        assertEquals(SinkPhase.SHOOT, late.phase)
        late = shoot(late, listOf(63))
        assertEquals(SinkPhase.RESULTS, late.phase)
        assertEquals(listOf(62, 63), late.shots[1].takeLast(2))
    }

    @Test
    fun theStarterSwapsEachGame() {
        assertEquals(1, SinkFleet.rematch(placing(starter = 0)).starter)
        assertEquals(0, SinkFleet.rematch(placing(starter = 1)).starter)
        assertEquals(SinkPhase.PLACE, SinkFleet.rematch(bothReady(starter = 1)).phase)
        assertEquals(0, SinkFleet.rematch(bothReady(starter = 1)).starter)
    }

    /** Both fleets placed, [hits0]/[hits1] cells already shot at each player's sea. */
    private fun shooting(
        starter: Int = 0,
        turn: Int = starter,
        hits0: List<Int> = emptyList(),
        hits1: List<Int> = emptyList(),
        turns: List<Int> = listOf(0, 0),
        pending: List<Int> = emptyList(),
    ): SinkFleetState = bothReady(starter).copy(
        turn = turn,
        shots = listOf(hits0, hits1),
        turns = turns,
        pending = pending,
    )

    @Test
    fun theOtherPlayerGetsOneLastTurnWhenTheStarterSinksFirst() {
        // Fox (starter) has sunk all of Owl's fleet but one cell (27); Owl has sunk nothing yet.
        val owlAlmost = owlFleet.flatten().filter { it != 27 }
        var s = shooting(starter = 0, turn = 0, hits1 = owlAlmost, turns = listOf(2, 1))
        s = shoot(s, listOf(27, 0, 1))
        assertEquals(SinkPhase.RESULTS, s.phase)
        assertTrue(SinkFleet.allSunk(s, 1))
        s = SinkFleet.done(s)
        assertEquals("Owl still gets the last turn", SinkPhase.SHOOT, s.phase)
        assertEquals(1, s.turn)
        assertEquals(listOf(3, 1), s.turns)
        assertNull(SinkFleet.outcome(s))
        // Owl misses everything: Fox wins when the last turn is closed
        s = shoot(s, listOf(5, 6, 7))
        s = SinkFleet.done(s)
        assertEquals(SinkPhase.OVER, s.phase)
        assertEquals(Outcome.Winner(0), SinkFleet.outcome(s))
    }

    @Test
    fun aLastTurnThatSinksTheStarterTooIsADraw() {
        val owlAlmost = owlFleet.flatten().filter { it != 27 }
        val foxAlmost = foxFleet.flatten().filter { it != 49 }
        var s = shooting(starter = 0, turn = 0, hits1 = owlAlmost, hits0 = foxAlmost, turns = listOf(2, 1))
        s = shoot(s, listOf(27, 0, 1))
        s = SinkFleet.done(s)
        assertEquals(1, s.turn)
        s = shoot(s, listOf(49, 5, 6))
        assertEquals(SinkPhase.RESULTS, s.phase)
        assertTrue(SinkFleet.allSunk(s, 0) && SinkFleet.allSunk(s, 1))
        s = SinkFleet.done(s)
        assertEquals(SinkPhase.OVER, s.phase)
        assertEquals(Outcome.Draw, SinkFleet.outcome(s))
    }

    @Test
    fun theSecondPlayerSinkingFirstEndsTheGameAtOnce() {
        // Owl (not the starter) sinks Fox's fleet on its own turn: both have had the same turns.
        val foxAlmost = foxFleet.flatten().filter { it != 49 }
        var s = shooting(starter = 0, turn = 1, hits0 = foxAlmost, turns = listOf(1, 0))
        s = shoot(s, listOf(49, 5, 6))
        s = SinkFleet.done(s)
        assertEquals(SinkPhase.OVER, s.phase)
        assertEquals(Outcome.Winner(1), SinkFleet.outcome(s))
        assertEquals(listOf(1, 1), s.turns)
    }

    @Test
    fun theViewHoldsOnlyWhatAPlayerMaySee() {
        // Owl's view: shots 0 landed on Fox's sea (Owl fired cell 8, a miss); Fox fired at Owl
        // (cells 9 hit and 0 miss) — both visible to Owl.
        val s = shooting(turn = 1, hits0 = listOf(8), hits1 = listOf(9, 0))
        val view = SinkFleet.viewFor(s, 1)
        assertEquals(owlFleet, view.ownShips)
        assertEquals("the shots that landed on Owl's own sea", listOf(9, 0), view.shotsReceived)
        assertEquals("the shots Owl fired", listOf(8), view.shotsFired)
        assertEquals("cell 8 was a miss", emptyList<Int>(), view.hits)
        assertEquals(emptyList<List<Int>>(), view.sunkShips)
        // The same revealed history with a different hidden Fox fleet gives the very same view.
        val otherFleet = listOf(listOf(4, 5, 6, 7), listOf(20, 21, 22), listOf(36, 37, 38), listOf(52, 53))
        val changed = s.copy(fleets = listOf(otherFleet.map { Ship(it) }, s.fleets[1]))
        assertEquals(view, SinkFleet.viewFor(changed, 1))
        // Only when a shot reveals something does the view change: 5 is a hit in the other fleet.
        val hitThere = changed.copy(shots = listOf(listOf(5), listOf(9, 0)))
        assertEquals(listOf(5), SinkFleet.viewFor(hitThere, 1).hits)
    }

    @Test
    fun theCodecRoundTripsVerticalAndRandomFleetsToo() {
        // A vertical ship runs in steps of GRID in the cell list: it was refused at decode once.
        val vertical = listOf(listOf(0, 8, 16, 24), listOf(2, 10, 18), listOf(4, 12, 20), listOf(6, 14))
        val placedV = SinkFleet.ready(placeFleet(placing(), vertical))
        val back = SinkFleetCodec.decode(SinkFleetCodec.encode(placedV))
        assertEquals(vertical, back.fleets[0].map { it.cells })
        val rnd = java.util.Random(7)
        for (seed in 1..30) {
            val fleet = SinkFleet.randomFleet(java.util.Random(seed.toLong())).map { it.cells }
            var s = SinkFleet.start(GameOptions(area, mapOf("starter" to "0")))
            for (ship in fleet) s = SinkFleet.play(s, SinkMove.Place(ship))
            s = SinkFleet.ready(s)
            val again = SinkFleetCodec.decode(SinkFleetCodec.encode(s))
            assertEquals("random fleet $seed (${fleet}) comes back whole", fleet, again.fleets[0].map { it.cells })
            // And a whole game with random fleets on both sides.
            var full = SinkFleet.autoPlace(s, rnd)
            full = SinkFleet.ready(full)
            assertEquals("a full random game decodes", full.fleets, SinkFleetCodec.decode(SinkFleetCodec.encode(full)).fleets)
        }
    }

    @Test
    fun theCodecRoundTripsEveryPhaseAndRefusesBrokenStates() {
        val states = listOf(
            placing(),
            placeLine(placing(starter = 1), listOf(16, 17, 18, 19)),
            SinkFleet.ready(placeFleet(placing(), foxFleet)),
            bothReady(starter = 1),
            shoot(bothReady(), listOf(9)),
            shoot(bothReady(), listOf(9, 0, 25)),
            SinkFleet.done(shoot(bothReady(), listOf(9, 0, 25))),
            SinkFleet.done(shoot(shooting(starter = 0, turn = 1, hits0 = foxFleet.flatten().filter { it != 49 }, turns = listOf(1, 0)), listOf(49, 5, 6))),
        )
        for (state in states) {
            val text = SinkFleetCodec.encode(state).stringify()
            assertEquals("round trip of ${state.phase}", state, SinkFleetCodec.decode(parseJson(text)))
        }
        val good = bothReady(starter = 1)

        fun refused(label: String, state: SinkFleetState) {
            try {
                SinkFleetCodec.decode(parseJson(SinkFleetCodec.encode(state).stringify()))
                fail("should refuse: $label")
            } catch (expected: RuntimeException) {
                // expected
            }
        }
        refused("both ready while placing", placing().copy(ready = listOf(true, true)))
        refused("a ship that is not straight", good.copy(fleets = listOf(listOf(Ship(listOf(0, 1, 2, 9))), good.fleets[1])))
        refused("a ship off the sea", good.copy(fleets = listOf(good.fleets[0], listOf(Ship(listOf(57, 66)), Ship(listOf(9, 10, 11, 12)), Ship(listOf(25, 26, 27)), Ship(listOf(41, 42, 43))))))
        refused("a ship out of line", good.copy(fleets = listOf(good.fleets[0], listOf(Ship(listOf(9, 10, 11, 12)), Ship(listOf(25, 26, 27)), Ship(listOf(41, 42, 43)), Ship(listOf(56, 58))))))
        refused("two touching ships", good.copy(fleets = listOf(good.fleets[0], listOf(Ship(listOf(9, 10, 11, 12)), Ship(listOf(13, 14, 15)), Ship(listOf(41, 42, 43)), Ship(listOf(57, 58))))))
        refused("a shot twice", good.copy(shots = listOf(emptyList(), listOf(9, 9))))
        refused("pending too long", good.copy(pending = listOf(0, 1, 2)))
        refused("a shot out of the sea", good.copy(shots = listOf(listOf(70), emptyList())))
        refused("winner without the end", good.copy(winner = 0))
        refused("shots while placing", placing().copy(shots = listOf(listOf(0), emptyList())))
        // A draw state needs both fleets sunk.
        val draw = SinkFleet.done(
            shoot(
                SinkFleet.done(
                    shoot(
                        shooting(
                            starter = 0, turn = 0,
                            hits1 = owlFleet.flatten().filter { it != 27 },
                            hits0 = foxFleet.flatten().filter { it != 49 },
                            turns = listOf(2, 1),
                        ),
                        listOf(27, 0, 1),
                    ),
                ),
                listOf(49, 5, 6),
            ),
        )
        assertEquals(Outcome.Draw, SinkFleet.outcome(draw))
        assertEquals(draw, SinkFleetCodec.decode(parseJson(SinkFleetCodec.encode(draw).stringify())))
        refused("a draw with one fleet afloat", draw.copy(shots = listOf(emptyList(), draw.shots[1])))
    }

    @Test
    fun geometryMapsCellsBackAndForth() {
        val sea = seas.big
        val cs = SinkFleetGeometry.cellSize(sea)
        for (cell in 0 until 64) {
            val c = SinkFleetGeometry.cellCenter(sea, cell)
            assertEquals(cell, SinkFleetGeometry.cellAt(sea, c.x, c.y))
            val rect = SinkFleetGeometry.cellRect(sea, cell)
            assertEquals(cs, rect.width, 0.001f)
            assertEquals(c.x, (rect.left + rect.right) / 2f, 0.001f)
            assertEquals(c.y, (rect.top + rect.bottom) / 2f, 0.001f)
        }
        assertNull(SinkFleetGeometry.cellAt(sea, sea.left - cs, sea.top))
        assertEquals(0, SinkFleetGeometry.cellAt(sea, sea.left - cs * 0.3f, sea.top))
    }

    @Test
    fun theBoardDoesNotDependOnThePhase() {
        // The same area gives the same seas whichever phase: the ink/cell mapping is stable.
        val a = SinkFleetGeometry.seas(area)
        val b = SinkFleetGeometry.seas(bothReady().area)
        assertEquals(a, b)
        assertNotEquals(a.big, a.small)
    }
}
