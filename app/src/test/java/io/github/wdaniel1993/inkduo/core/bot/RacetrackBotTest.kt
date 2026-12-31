package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.games.racetrack.Car
import io.github.wdaniel1993.inkduo.games.racetrack.Racetrack
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackMove
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackState
import io.github.wdaniel1993.inkduo.games.racetrack.RacetrackTracks
import io.github.wdaniel1993.inkduo.games.racetrack.Track
import java.util.Random
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The Racetrack bot: the moves-left table (exact shortest lap from every dot, speed and crossing
 * state, built in the background), Hard playing off it, Medium looking a few moves ahead, Easy
 * braking too late now and then, and all three levels legal, seeded and inside the deadline.
 */
class RacetrackBotTest {

    private val area = Area(48f, 220f, 944f, 1180f)
    private val bot = RacetrackBot()

    /**
     * The bot never builds the moves-left table itself — a race preloads it on the background
     * thread — so the tests warm the three ready tables the same way (and time that one build).
     */
    @Before
    fun warmTheReadyTables() {
        val fresh = RacetrackTracks.ready.filter { RacetrackDistances.cached(it) == null }
        if (fresh.isEmpty()) return
        val t0 = System.nanoTime()
        for (t in fresh) RacetrackDistances.of(t)
        val ms = (System.nanoTime() - t0) / 1_000_000
        println("TABLE | ${fresh.size} ready track table(s) built in $ms ms")
    }

    // --- the moves-left table ---

    /**
     * The shortest lap for one car alone, found independently of the table: a breadth-first
     * search (by moves, a crash counting as one) over the car's dot, speed and crossing count
     * with the game's own [Racetrack.moves] and [Racetrack.crossing].
     */
    private fun shortestLap(track: Track): Int {
        val (fx, fy) = track.startLine.foxDot
        val nowhere = Car(-1, -1)
        class Node(val car: Car, val crossings: Int, val depth: Int)
        val seen = HashSet<String>()
        seen.add("$fx,$fy,0,0,0")
        val queue = java.util.PriorityQueue<Node>(compareBy { it.depth })
        queue.add(Node(Car(fx, fy), 0, 0))
        while (queue.isNotEmpty()) {
            val node = queue.poll() ?: break
            val state = RacetrackState(area, track, fox = node.car, owl = nowhere, turn = 0, foxCrossings = node.crossings)
            for (m in Racetrack.moves(state, 0)) {
                val nc = Car(m.x, m.y, m.x - node.car.x, m.y - node.car.y)
                val c = node.crossings + Racetrack.crossing(track, node.car, nc)
                if (c >= Racetrack.LAP) return node.depth + 1
                val after = RacetrackState(area, track, fox = nc, owl = nowhere, turn = 0, foxCrossings = c)
                // No dot left next turn: the car crashes, one lost turn, speed back to zero.
                val stuck = Racetrack.moves(after, 0).isEmpty()
                val car = if (stuck) nc.copy(dx = 0, dy = 0) else nc
                val key = "${car.x},${car.y},${car.dx},${car.dy},$c"
                if (seen.add(key)) queue.add(Node(car, c, node.depth + 1 + if (stuck) 1 else 0))
            }
        }
        return -1
    }

    @Test
    fun theTableGivesTheExactShortestLapOnEveryReadyTrack() {
        val result = RacetrackTracks.ready.map { it to RacetrackDistances.of(it) }
        println("TABLE | states ${result.map { it.second.states }}")
        for ((track, table) in result) {
            val race = Racetrack.start(area, track)
            val lap = shortestLap(track)
            assertTrue("a ready track laps in 16 to 22 moves", lap in 16..22)
            assertEquals("the table's moves left from the start equals the shortest lap", lap, table.movesLeft(race.fox, 0))
            assertTrue("the table covers the whole state space", table.states > 1000)
        }
    }

    @Test
    fun theFastRulesMatchTheGamesOwnRulesOnWholeGames() {
        val rng = Random(7)
        for (track in RacetrackTracks.ready) {
            val table = RacetrackDistances.of(track)
            repeat(3) { game ->
                var st = Racetrack.start(area, track)
                var ply = 0
                var stalled = false
                while (Racetrack.outcome(st) == null && ply < 600) {
                    val p = st.turn
                    val fast = table.moves(st, p)
                    assertEquals("fast moves are the game's moves", Racetrack.moves(st, p), fast)
                    if (fast.isEmpty()) {
                        stalled = true
                        break
                    }
                    for (m in fast) {
                        assertEquals("fast play is the game's play (${track.centre.size} pts)", Racetrack.play(st, m), table.play(st, m))
                    }
                    val m = fast[rng.nextInt(fast.size)]
                    val after = Racetrack.play(st, m)
                    assertNotNull(after)
                    st = after!!
                    ply++
                }
                assertFalse("game $game on a ready track does not stall", stalled)
            }
        }
    }

    @Test
    fun theTableSatisfiesTheBellmanRuleOnReachableStates() {
        val rng = Random(11)
        var checked = 0
        for (track in RacetrackTracks.ready) {
            val table = RacetrackDistances.of(track)
            var st = Racetrack.start(area, track)
            while (Racetrack.outcome(st) == null && checked < 400) {
                val p = st.turn
                val legal = Racetrack.moves(st, p)
                if (legal.isNotEmpty() && !st.lastChance && st.crossings(p) >= -1 && st.crossings(1 - p) >= -1) {
                    val d = table.movesLeft(st.car(p), st.crossings(p))
                    var best = RacetrackTable.INF
                    var clampHit = false
                    for (m in legal) {
                        val after = Racetrack.play(st, m) ?: continue
                        if (after.crossings(p) < -1) clampHit = true
                        val car = after.car(p)
                        // A crash applied inside play (the car already reset to speed zero) cost a turn of its own.
                        val crashedInPlay = car.dx != m.x - st.car(p).x || car.dy != m.y - st.car(p).y
                        val v = if (after.finished(p)) 1 else {
                            val nd = table.movesLeft(car, after.crossings(p))
                            when {
                                nd >= RacetrackTable.INF -> RacetrackTable.INF
                                crashedInPlay -> 2 + nd
                                else -> 1 + nd
                            }
                        }
                        if (v < best) best = v
                    }
                    if (!clampHit) {
                        assertEquals("moves left is one more than the best move's", best, d)
                        checked++
                    }
                }
                st = Racetrack.play(st, legal[rng.nextInt(legal.size)]) ?: break
            }
        }
        assertTrue("enough positions checked", checked > 100)
    }

    // --- Hard, Medium, Easy ---

    /** A whole game between two levels; returns the outcome and how many moves the winner took. */
    private fun play(a: BotLevel, b: BotLevel, track: Track, seed: Long): Triple<Outcome?, Int, Int> {
        var st = Racetrack.start(area, track)
        var ply = 0
        while (Racetrack.outcome(st) == null && ply < 600) {
            val level = if (st.turn == 0) a else b
            val m = bot.move(st, level, seed + ply) ?: break
            st = Racetrack.play(st, m) ?: break
            ply++
        }
        return Triple(Racetrack.outcome(st), st.foxCrossings, st.owlCrossings)
    }

    @Test
    fun hardFinishesEveryReadyTrackInTheOptimalNumberOfMovesAndWinsAgainstEasy() {
        for (track in RacetrackTracks.ready) {
            val table = RacetrackDistances.of(track)
            val optimal = table.movesLeft(Racetrack.start(area, track).fox, 0)
            for (seed in 1L..4L) {
                var st = Racetrack.start(area, track)
                var hardMoves = 0
                var ply = 0
                while (Racetrack.outcome(st) == null && ply < 600) {
                    val m = bot.move(st, if (st.turn == 0) BotLevel.HARD else BotLevel.EASY, seed * 37 + ply) ?: break
                    // Hard never crashes: it always drives on to a dot.
                    if (st.turn == 0) {
                        assertTrue("Hard has a legal move", Racetrack.moves(st, 0).contains(m))
                        hardMoves++
                    }
                    st = Racetrack.play(st, m) ?: break
                    ply++
                }
                assertEquals("Hard beats Easy (${track.centre.size} pts, seed $seed)", Outcome.Winner(0), Racetrack.outcome(st))
                assertTrue(
                    "Hard finishes in at most the optimal lap plus the blocked-dot detour ($hardMoves vs $optimal)",
                    hardMoves <= optimal + 2,
                )
            }
        }
    }

    @Test
    fun hardTakesTheFinishWhenTheLineIsWithinOneMove() {
        val track = RacetrackTracks.oval
        val line = track.startLine
        val foxDot = line.foxDot
        val owlDot = line.owlDot
        // Fox one move behind the line at speed 2: the cross is on offer.
        val state = RacetrackState(
            area, track,
            fox = Car(8, foxDot.second, 2, 0),
            owl = Car(owlDot.first, owlDot.second, 0, 0),
            turn = 0,
            foxCrossings = 0,
        )
        val finish = Racetrack.moves(state, 0).firstOrNull { m ->
            val a = Racetrack.play(state, m) ?: return@firstOrNull false
            a.finished(0)
        }
        assertNotNull("a finishing move is on offer", finish)
        val m = bot.move(state, BotLevel.HARD, 3L)!!
        val after = Racetrack.play(state, m)!!
        assertTrue("Hard crosses the line", after.finished(0))
    }

    @Test
    fun mediumAndEasyPlayLegalGamesToTheEndOnEveryTrack() {
        for (track in RacetrackTracks.ready) {
            for (seed in 1L..2L) {
                val (outcome, foxC, owlC) = play(BotLevel.MEDIUM, BotLevel.EASY, track, seed * 101)
                assertNotNull("Medium vs Easy finished (${track.centre.size} pts, seed $seed)", outcome)
                assertTrue("somebody lapped", maxOf(foxC, owlC) >= 1)
            }
        }
    }

    @Test
    fun easyBrakesTooLateNowAndThen() {
        // Easy's moves on the oval: some leave its own car with no dot to drive to next turn (it
        // brakes too late), others are safe — both happen in a normal game.
        val track = RacetrackTracks.oval
        val table = RacetrackDistances.of(track)
        var lateBrakes = 0
        var safe = 0
        for (seed in 1L..3L) {
            var st = Racetrack.start(area, track)
            var ply = 0
            while (Racetrack.outcome(st) == null && ply < 600) {
                val p = st.turn
                val m = bot.move(st, BotLevel.EASY, seed * 13 + ply) ?: break
                val after = Racetrack.play(st, m) ?: break
                if (!after.finished(p) && !after.over) {
                    if (table.moves(after, p).isEmpty()) lateBrakes++ else safe++
                }
                st = after
                ply++
            }
        }
        println("EASY | late brakes $lateBrakes, safe moves $safe")
        assertTrue("Easy brakes too late sometimes ($lateBrakes)", lateBrakes > 0)
        assertTrue("Easy is not always late ($safe)", safe > 0)
    }

    // --- legibility, seeding, deadline ---

    private fun midGame(track: Track, seed: Long): RacetrackState {
        var st = Racetrack.start(area, track)
        repeat(6) { st = Racetrack.play(st, bot.move(st, BotLevel.HARD, seed + it)!!)!! }
        return st
    }

    @Test
    fun everyLevelReturnsALegalSeededMoveAndNullWhenTheRaceIsOver() {
        val st = midGame(RacetrackTracks.oval, 5L)
        for (level in BotLevel.entries) {
            val a = bot.move(st, level, 42L)
            val b = bot.move(st, level, 42L)
            assertNotNull("$level gives a move", a)
            assertEquals("$level is seeded", a, b)
            assertTrue("$level move is legal", Racetrack.moves(st, st.turn).contains(a))
        }
        val done = RacetrackState(
            area, RacetrackTracks.oval,
            fox = Car(11, 3, 1, 0), owl = Car(12, 5, 0, 0), turn = 0, foxCrossings = 1, lastChance = true, over = true,
        )
        assertNotNull("the fixture is over", Racetrack.outcome(done))
        for (level in BotLevel.entries) assertNull("$level: no move once over", bot.move(done, level, 42L))
    }

    @Test
    fun everyLevelRespectsAOneMillisecondDeadline() {
        val st = midGame(RacetrackTracks.circuit, 9L)
        for (level in BotLevel.entries) {
            val t0 = System.nanoTime()
            val m = bot.move(st, level, 6L, BotDeadline.after(1L))
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertNotNull("$level still moves with 1 ms", m)
            assertTrue("$level move is legal", Racetrack.moves(st, st.turn).contains(m))
            assertTrue("$level returns quickly with 1 ms (was $ms ms)", ms < 400)
            assertNotNull("$level still moves with 0 ms", bot.move(st, level, 6L, BotDeadline.after(0L)))
        }
    }

    @Test
    fun hardValuesTheEnemysLastMoveFromTheEnemysSide() {
        // The ring's start line is the vertical x = 10; past it is x > 10. Fox has finished on
        // (11, 4), one cell past the line. Owl, behind the line at speed 3, can cross to x = 10
        // (Fox would win) or to x = 12 (Owl is further past the line and wins). The value of the
        // last-chance state for Fox is the enemy's best reply, so it is a loss — taking the
        // maximum over Owl's replies made Hard walk into a finish the enemy could pass.
        val ring = Track(listOf(Pt(2f, 4f), Pt(18f, 4f), Pt(18f, 22f), Pt(2f, 22f)), start = Pt(10f, 4f))
        val table = RacetrackDistances.of(ring)
        val lastChance = RacetrackState(
            area, ring,
            fox = Car(11, 4, dx = 2, dy = 0),
            owl = Car(8, 5, dx = 3, dy = 0),
            turn = 1,
            foxCrossings = 1,
            lastChance = true,
        )
        assertEquals("Owl's best reply wins, so the value for Fox is a loss", -1_000_000, bot.value(lastChance, 0, table))
    }

    @Test
    fun theBotNeverBuildsTheTableItself() {
        // A track the cache knows nothing about: even with a generous deadline the bot answers at
        // once with a legal move and leaves the table to the background preload.
        val loop = (0 until 50).map { i ->
            val a = Math.toRadians(-90.0 + 360.0 * i / 50)
            Pt(10f + 5.3f * Math.cos(a).toFloat(), 13f + 7.3f * Math.sin(a).toFloat())
        }
        val fresh = Track(loop, loop.first())
        assertNull("nothing cached for the fresh track", RacetrackDistances.cached(fresh))
        val st = RacetrackState(area, fresh, fox = Car(10, 6), owl = Car(15, 13), turn = 0)
        assertTrue("the fixture has legal moves", Racetrack.moves(st, 0).isNotEmpty())
        for (level in BotLevel.entries) {
            val m = bot.move(st, level, 3L, BotDeadline.after(5_000L))
            assertNotNull("$level still moves", m)
            assertTrue("$level move is legal", Racetrack.moves(st, 0).contains(m))
        }
        assertNull("the bot did not build the table itself", RacetrackDistances.cached(fresh))
    }

    @Test
    fun theTableRefusesTheGapLineTheRulesRefuse() {
        // Legs 4.2 cells apart: a vertical move across the gap leaves the road for a sliver, and
        // the table has to refuse it exactly as Racetrack.lineOnTrack does.
        val narrow = Track(listOf(Pt(2f, 4f), Pt(18f, 4f), Pt(18f, 8.2f), Pt(2f, 8.2f)), start = Pt(10f, 4f))
        assertFalse("the rules refuse the gap line", Racetrack.lineOnTrack(narrow, Pt(10f, 6f), Pt(10f, 7f)))
        val table = RacetrackDistances.of(narrow)
        assertFalse("the table refuses the same gap line", table.edge(10, 6, 10, 7))
        assertTrue("the table keeps a line along the leg", table.edge(5, 4, 7, 4))
    }

    @Test
    fun theTableIsBuiltOnABackgroundThread() {
        // A track of its own so the cache has nothing for it: preload must return at once and
        // fill the cache from its own thread.
        val loop = (0 until 48).map { i ->
            val a = Math.toRadians(-90.0 + 360.0 * i / 48)
            Pt(10f + 5.5f * Math.cos(a).toFloat(), 13f + 7.5f * Math.sin(a).toFloat())
        }
        val fresh = Track(loop, loop.first())
        assertNull("nothing cached for the fresh track", RacetrackDistances.cached(fresh))
        val done = CountDownLatch(1)
        val thread = AtomicReference<String>()
        val t0 = System.nanoTime()
        RacetrackDistances.preload(fresh) {
            thread.set(Thread.currentThread().name)
            done.countDown()
        }
        assertTrue("preload returns before the table is built", System.nanoTime() - t0 < 50_000_000L)
        assertTrue("the table arrived", done.await(10, TimeUnit.SECONDS))
        assertEquals("built on the inkduo-racetrack-table thread", "inkduo-racetrack-table", thread.get())
        assertNotNull("and then it is cached", RacetrackDistances.cached(fresh))
        assertFalse("the caller thread is not the table thread", thread.get() == Thread.currentThread().name)
    }
}
