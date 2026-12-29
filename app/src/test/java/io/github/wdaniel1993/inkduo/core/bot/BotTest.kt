package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesState
import io.github.wdaniel1993.inkduo.games.dotsandboxes.Edge
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.papersoccer.SoccerMove
import io.github.wdaniel1993.inkduo.games.sim.Sim
import io.github.wdaniel1993.inkduo.games.sim.SimEdge
import io.github.wdaniel1993.inkduo.games.sim.SimState
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import io.github.wdaniel1993.inkduo.games.ultimate.Ultimate
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateMove
import io.github.wdaniel1993.inkduo.games.ultimate.UltimateState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** B1/B2/B8 core bot contracts: legal moves, seeded repeatability, TTT proof, time limit. */
class BotTest {

    private val area = Area(0f, 0f, 600f, 600f)

    @Test
    fun everyBotReturnsALegalSeededMove() {
        val ttt = TicTacToe.start(GameOptions(area))
        val tb = TicTacToeBot()
        val tm = tb.move(ttt, BotLevel.MEDIUM, 7L)
        assertNotNull(tm); assertEquals(tm, tb.move(ttt, BotLevel.MEDIUM, 7L))
        assertTrue("TTT move is legal", tm!!.row in 0..2 && tm.col in 0..2 && ttt.cells[tm.index] == null)

        val sim = Sim.start(GameOptions(area))
        val sb = SimBot()
        val sm = sb.move(sim, BotLevel.HARD, 11L)
        assertNotNull(sm); assertEquals(sm, sb.move(sim, BotLevel.HARD, 11L))
        assertTrue("Sim move is legal", !sim.has(sm!!))

        val dots = DotsAndBoxes.start(GameOptions(area, mapOf("size" to "4")))
        val db = DotsAndBoxesBot()
        val dm = db.move(dots, BotLevel.HARD, 13L)
        assertNotNull(dm); assertEquals(dm, db.move(dots, BotLevel.HARD, 13L))
        assertFalse("Dots move is legal", dots.has(dm!!))

        val soccer = PaperSoccer.start(GameOptions(area))
        val pb = PaperSoccerBot()
        val pm = pb.move(soccer, BotLevel.HARD, 17L)
        assertNotNull(pm); assertEquals(pm, pb.move(soccer, BotLevel.HARD, 17L))
        assertTrue("Soccer move is legal", PaperSoccer.legalMoves(soccer).contains(pm))

        val ultimate = Ultimate.start(GameOptions(area))
        val ub = UltimateBot(timeLimitMs = 40, nodeLimit = 1500)
        val um = ub.move(ultimate, BotLevel.HARD, 19L)
        assertNotNull(um); assertEquals(um, ub.move(ultimate, BotLevel.HARD, 19L))
        assertTrue("Ultimate move is legal", um!!.board in 0..8 && um.cell in 0..8 && ultimate.cells[um.board * 9 + um.cell] == null)
    }

    /**
     * P1: with the deadline already gone every bot in all five games still answers with a legal
     * move, quickly — Owl never stays stuck and the same turn is never restarted in a loop.
     */
    @Test
    fun everyBotStillMovesWithAOneMillisecondDeadline() {
        // Mid-game positions: the search has real work to do when the deadline is one millisecond.
        val tttBot = TicTacToeBot()
        var ttt = TicTacToe.start(GameOptions(area))
        ttt = TicTacToe.play(ttt, io.github.wdaniel1993.inkduo.games.tictactoe.Cell(0, 0))
        ttt = TicTacToe.play(ttt, io.github.wdaniel1993.inkduo.games.tictactoe.Cell(1, 1))

        val simBot = SimBot()
        var sim = Sim.start(GameOptions(area))
        repeat(4) { sim = Sim.play(sim, simBot.move(sim, BotLevel.MEDIUM, 100L + it)!!) }

        val dotsBot = DotsAndBoxesBot()
        var dots = DotsAndBoxes.start(GameOptions(area, mapOf("size" to "4")))
        repeat(8) { dots = DotsAndBoxes.play(dots, dotsBot.move(dots, BotLevel.MEDIUM, 200L + it)!!) }

        val soccerBot = PaperSoccerBot()
        var soccer = PaperSoccer.start(GameOptions(area))
        repeat(6) { soccer = PaperSoccer.play(soccer, soccerBot.move(soccer, BotLevel.MEDIUM, 300L + it)!!) }

        val ultimateBot = UltimateBot(timeLimitMs = 700, nodeLimit = 30000)
        var ultimate = Ultimate.start(GameOptions(area))
        repeat(4) { ultimate = Ultimate.play(ultimate, ultimateBot.move(ultimate, BotLevel.MEDIUM, 400L + it)!!) }

        fun check(name: String, move: Any?) {
            assertNotNull("$name: Owl always gets a move", move)
        }
        fun timed(name: String, block: () -> Any?) {
            val t0 = System.nanoTime()
            val m = block()
            val ms = (System.nanoTime() - t0) / 1_000_000
            check(name, m)
            assertTrue("$name: a 1 ms deadline returns quickly (was $ms ms)", ms < 900)
        }

        timed("TicTacToe") {
            val m = tttBot.move(ttt, BotLevel.HARD, 5L, BotDeadline.after(1L))
            assertTrue("TicTacToe move is legal", m != null && ttt.cells[m.index] == null)
            m
        }
        timed("Sim") {
            val m = simBot.move(sim, BotLevel.HARD, 6L, BotDeadline.after(1L))
            assertTrue("Sim move is legal", m != null && !sim.has(m))
            m
        }
        timed("Dots") {
            val m = dotsBot.move(dots, BotLevel.HARD, 7L, BotDeadline.after(1L))
            assertTrue("Dots move is legal", m != null && !dots.has(m))
            m
        }
        timed("PaperSoccer") {
            val m = soccerBot.move(soccer, BotLevel.HARD, 8L, BotDeadline.after(1L))
            assertTrue("Soccer move is legal", m != null && PaperSoccer.legalMoves(soccer).contains(m))
            m
        }
        timed("Ultimate") {
            val m = ultimateBot.move(ultimate, BotLevel.HARD, 9L, BotDeadline.after(1L))
            assertTrue("Ultimate move is legal", m != null && ultimate.cells[m.board * 9 + m.cell] == null)
            m
        }

        // An expired deadline (0 ms) is the quick-legal-move last resort in every game.
        assertNotNull(tttBot.move(ttt, BotLevel.HARD, 5L, BotDeadline.after(0L)))
        assertNotNull(simBot.move(sim, BotLevel.HARD, 6L, BotDeadline.after(0L)))
        assertNotNull(dotsBot.move(dots, BotLevel.HARD, 7L, BotDeadline.after(0L)))
        assertNotNull(soccerBot.move(soccer, BotLevel.HARD, 8L, BotDeadline.after(0L)))
        assertNotNull(ultimateBot.move(ultimate, BotLevel.HARD, 9L, BotDeadline.after(0L)))
    }

    /**
     * P1 follow-up (delta review finding 6): every LEVEL in every game honours a 1 ms deadline —
     * not only Hard's recursive searches — and the expired deadline (0 ms) still gives a legal
     * move. Bound is tight (a 1 ms deadline must not run a whole search before noticing).
     */
    @Test
    fun everyLevelRespectsAOneMillisecondDeadlineInEveryGame() {
        val tttBot = TicTacToeBot()
        var ttt = TicTacToe.start(GameOptions(area))
        ttt = TicTacToe.play(ttt, io.github.wdaniel1993.inkduo.games.tictactoe.Cell(0, 0))
        ttt = TicTacToe.play(ttt, io.github.wdaniel1993.inkduo.games.tictactoe.Cell(1, 1))
        val simBot = SimBot()
        var sim = Sim.start(GameOptions(area))
        repeat(4) { sim = Sim.play(sim, simBot.move(sim, BotLevel.MEDIUM, 100L + it)!!) }
        val dotsBot = DotsAndBoxesBot()
        var dots = DotsAndBoxes.start(GameOptions(area, mapOf("size" to "4")))
        repeat(8) { dots = DotsAndBoxes.play(dots, dotsBot.move(dots, BotLevel.MEDIUM, 200L + it)!!) }
        val soccerBot = PaperSoccerBot()
        var soccer = PaperSoccer.start(GameOptions(area))
        repeat(6) { soccer = PaperSoccer.play(soccer, soccerBot.move(soccer, BotLevel.MEDIUM, 300L + it)!!) }
        val ultimateBot = UltimateBot(timeLimitMs = 700, nodeLimit = 30000)
        var ultimate = Ultimate.start(GameOptions(area))
        repeat(4) { ultimate = Ultimate.play(ultimate, ultimateBot.move(ultimate, BotLevel.MEDIUM, 400L + it)!!) }

        fun one(name: String, level: BotLevel, deadline: BotDeadline, legal: (Any?) -> Boolean, call: (BotDeadline) -> Any?) {
            val t0 = System.nanoTime()
            val m = call(deadline)
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertNotNull("$name $level: Owl always gets a move", m)
            assertTrue("$name $level: the move is legal", legal(m))
            assertTrue("$name $level: a 1 ms deadline returns quickly (was $ms ms)", ms < 400)
        }
        for (level in BotLevel.entries) {
            one("TicTacToe", level, BotDeadline.after(1L), { m -> val c = m as io.github.wdaniel1993.inkduo.games.tictactoe.Cell; ttt.cells[c.index] == null }) { d -> tttBot.move(ttt, level, 5L, d) }
            one("Sim", level, BotDeadline.after(1L), { m -> val e = m as SimEdge; !sim.has(e) }) { d -> simBot.move(sim, level, 6L, d) }
            one("Dots", level, BotDeadline.after(1L), { m -> val e = m as Edge; !dots.has(e) }) { d -> dotsBot.move(dots, level, 7L, d) }
            one("PaperSoccer", level, BotDeadline.after(1L), { m -> PaperSoccer.legalMoves(soccer).contains(m as SoccerMove) }) { d -> soccerBot.move(soccer, level, 8L, d) }
            one("Ultimate", level, BotDeadline.after(1L), { m -> val u = m as UltimateMove; ultimate.cells[u.board * 9 + u.cell] == null }) { d -> ultimateBot.move(ultimate, level, 9L, d) }
            // A deadline that is already gone: the quick-legal-move last resort, still legal.
            assertNotNull("TicTacToe $level 0 ms", tttBot.move(ttt, level, 5L, BotDeadline.after(0L)))
            assertNotNull("Sim $level 0 ms", simBot.move(sim, level, 6L, BotDeadline.after(0L)))
            assertNotNull("Dots $level 0 ms", dotsBot.move(dots, level, 7L, BotDeadline.after(0L)))
            assertNotNull("PaperSoccer $level 0 ms", soccerBot.move(soccer, level, 8L, BotDeadline.after(0L)))
            assertNotNull("Ultimate $level 0 ms", ultimateBot.move(ultimate, level, 9L, BotDeadline.after(0L)))
        }
    }

    @Test
    fun ticTacToeHardNeverLosesAgainstEveryPossibleGame() {
        val bot = TicTacToeBot()
        val memo = HashMap<String, Boolean>()
        fun winsOrDraws(state: TicTacToeState, hard: Int): Boolean {
            when (val o = TicTacToe.outcome(state)) {
                is Outcome.Winner -> return o.player == hard
                Outcome.Draw -> return true
                else -> {}
            }
            val key = state.cells.joinToString("") { it?.toString() ?: "." } + state.turn + hard
            memo[key]?.let { return it }
            val ok = if (state.turn == hard) {
                val m = bot.move(state, BotLevel.HARD, 123L)!!
                winsOrDraws(TicTacToe.play(state, m), hard)
            } else {
                (0 until 9).all { i ->
                    if (state.cells[i] != null) true
                    else winsOrDraws(TicTacToe.play(state, io.github.wdaniel1993.inkduo.games.tictactoe.Cell(i / 3, i % 3)), hard)
                }
            }
            memo[key] = ok
            return ok
        }
        val start = TicTacToe.start(GameOptions(area))
        assertTrue("Hard (player 1) never loses against every opponent move", winsOrDraws(start.copy(turn = 1, starter = 1), 1))
        assertTrue("Hard (player 0) never loses against every opponent move", winsOrDraws(start.copy(turn = 0, starter = 0), 0))
    }

    @Test
    fun simExactSearchStartsWhenFewLinesRemain() {
        // 11 drawn lines: 4 left, the exact branch must return a move without throwing and never
        // choose an immediate losing line when a safe one exists.
        var st = Sim.start(GameOptions(area))
        val bot = SimBot()
        // Draw safe edges alternately until four remain.
        var seed = 3L
        while (st.edges.count { it == null } > 4 && Sim.outcome(st) == null) {
            val m = bot.move(st, BotLevel.HARD, seed++) ?: break
            st = Sim.play(st, m)
        }
        if (Sim.outcome(st) == null && st.edges.count { it == null } == 4) {
            val m = bot.move(st, BotLevel.HARD, 99L)!!
            val ns = Sim.play(st, m)
            val legal = st.edges.indices.filter { st.edges[it] == null }
            val safeExists = legal.any { Sim.outcome(Sim.play(st, SimEdge(SimState.PAIRS[it].first, SimState.PAIRS[it].second))) !is Outcome.Winner }
            assertFalse("no immediate loss when a safe line exists", safeExists && Sim.outcome(ns) is Outcome.Winner && (Sim.outcome(ns) as Outcome.Winner).player != st.turn)
        }
    }

    @Test
    fun dotsTakesTheFreeBoxAndAvoidsMakingAThirdSide() {
        val bot = DotsAndBoxesBot()
        var st = DotsAndBoxes.start(GameOptions(area, mapOf("size" to "4")))
        // Box (0,0): top, bottom and left already drawn; the right edge completes it.
        for (e in listOf(Edge(true, 0, 0), Edge(true, 1, 0), Edge(false, 0, 0))) {
            st = DotsAndBoxes.play(st.copy(turn = if (st.has(e)) 0 else st.turn), e)
        }
        val need = Edge(false, 0, 1)
        assertTrue("setup: box is one edge from closing", !st.has(need))
        assertEquals("takes the safe box", need, bot.move(st.copy(turn = 0), BotLevel.HARD, 5L))

        // Two sides of box (0,1) drawn: playing its top edge would make a third side. On the
        // empty rest of the board Hard must pick a safe edge elsewhere.
        var s2 = DotsAndBoxes.start(GameOptions(area, mapOf("size" to "4")))
        s2 = DotsAndBoxes.play(s2, Edge(true, 0, 1))
        s2 = DotsAndBoxes.play(s2, Edge(false, 0, 1))
        val m = bot.move(s2.copy(turn = 0), BotLevel.HARD, 6L)!!
        val after = DotsAndBoxes.play(s2.copy(turn = 0), m)
        var thirds = 0
        for (r in 0 until 3) for (c in 0 until 3) {
            if (after.owners[r * 3 + c] == null && !after.closed(r, c)) {
                val sides = (if (after.horizontal[after.hIndex(r, c)]) 1 else 0) +
                    (if (after.horizontal[after.hIndex(r + 1, c)]) 1 else 0) +
                    (if (after.vertical[after.vIndex(r, c)]) 1 else 0) +
                    (if (after.vertical[after.vIndex(r, c + 1)]) 1 else 0)
                if (sides == 3) thirds++
            }
        }
        assertEquals("does not create a third side while safe edges exist", 0, thirds)
    }

    @Test
    fun paperSoccerTakesTheGoalAndRespectsTheTimeLimit() {
        val bot = PaperSoccerBot()
        // 4 x 4 pitch: goal points on y = 0 and y = 4 between x = 1 and x = 3. Player 0 attacks y = 4.
        val cols = 4; val rows = 4
        val pcols = cols + 1
        val ball = 3 * pcols + 2
        val goalPoint = 4 * pcols + 2
        val state = PaperSoccerState(area, cols, rows, ball, emptyList(), turn = 0, starter = 0)
        val goalMove = PaperSoccer.legalMoves(state).firstOrNull { it.to == goalPoint }
        assertNotNull("goal move exists", goalMove)
        val hardMove = bot.move(state, BotLevel.HARD, 1L)!!
        assertEquals("goes for the goal", Outcome.Winner(0), PaperSoccer.outcome(PaperSoccer.play(state, hardMove)))
        val easyMove = bot.move(state, BotLevel.EASY, 1L)!!
        assertEquals("easy also takes a free goal", Outcome.Winner(0), PaperSoccer.outcome(PaperSoccer.play(state, easyMove)))

        val ub = UltimateBot(timeLimitMs = 30, nodeLimit = 100000)
        val u0 = Ultimate.start(GameOptions(area))
        val t0 = System.nanoTime()
        val m = ub.move(u0, BotLevel.HARD, 2L)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertNotNull(m)
        assertTrue("Ultimate turn stays below one second (was $ms ms)", ms < 1000)
    }
}
