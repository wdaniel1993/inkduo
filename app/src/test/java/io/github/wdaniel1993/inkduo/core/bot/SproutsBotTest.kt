package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsMove
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsSearch
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsState
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsTestSupport
import java.util.Random
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Sprouts bot: real lines from the same search that decides whether a line is left, the
 * parity value per free-space component, two levels (Hard plays as Medium) inside the turn
 * deadline, and a move whenever the search still finds a line.
 */
class SproutsBotTest {

    private val tablet = Area(48f, 220f, 1180f, 944f)
    private val bot = SproutsBot()

    private fun midGame(n: Int, seed: Long, moves: Int): SproutsState {
        var s = Sprouts.start(tablet, n)
        val rng = Random(seed)
        repeat(moves) {
            val m = SproutsSearch.randomMove(s, rng) ?: return s
            s = Sprouts.play(s, m)
        }
        return s
    }

    private fun playOut(a: BotLevel, b: BotLevel, n: Int, starter: Int, seed: Long): SproutsState {
        var st = Sprouts.start(tablet, n, starter = starter)
        var ply = 0
        while (!st.over && ply < 3 * n) {
            val level = if (st.turn == 0) a else b
            val m = bot.move(st, level, seed * 131 + ply) ?: break
            st = Sprouts.play(st, m)
            ply++
            if (!SproutsSearch.anyMove(st)) {
                st = Sprouts.finish(st)
                break
            }
        }
        return st
    }

    @Test
    fun everyLevelPlaysALegalSeededMoveAndNullWhenTheGameIsOver() {
        val s = midGame(3, 11L, 2)
        for (level in BotLevel.entries) {
            val a = bot.move(s, level, 42L)
            val b = bot.move(s, level, 42L)
            assertNotNull("$level gives a move", a)
            assertEquals("$level is seeded", a, b)
            assertTrue("$level move is legal ink", Sprouts.readMove(s, listOf(SproutsTestSupport.stroke(a!!))) is io.github.wdaniel1993.inkduo.core.game.MoveResult.Accepted)
        }
        val done = Sprouts.finish(s)
        for (level in BotLevel.entries) assertNull("$level: no move once over", bot.move(done, level, 42L))
    }

    @Test
    fun everyLevelRespectsAOneMillisecondDeadline() {
        val s = midGame(3, 9L, 2)
        for (level in BotLevel.entries) {
            val t0 = System.nanoTime()
            val m = bot.move(s, level, 6L, BotDeadline.after(1L))
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertNotNull("$level still moves with 1 ms", m)
            assertTrue("$level returns quickly with 1 ms (was $ms ms)", ms < 400)
            assertNotNull("$level still moves with 0 ms", bot.move(s, level, 6L, BotDeadline.after(0L)))
        }
    }

    @Test
    fun aGamePlayedByBotsReachesARealEnd() {
        for (n in listOf(3, 4)) {
            val end = playOut(BotLevel.MEDIUM, BotLevel.EASY, n, starter = 0, seed = n.toLong())
            assertTrue("a $n-dot game ends", end.over)
            assertTrue("it took real moves (${end.moves})", end.moves >= 2 * n)
            assertFalse("no line is left at the end", SproutsSearch.anyMove(end))
        }
    }

    /**
     * Owl never stands in a position the search still gives a line in: the ring scan the bot used
     * to read its links from missed lines, and a 5-dot game stopped with a line left. Every move
     * here must be there — the tournament asserts the same over 200 games, this is the short check.
     */
    @Test
    fun owlMovesWhereverTheSearchStillFindsALine() {
        for (n in listOf(3, 4, 5)) {
            for (starter in listOf(0, 1)) {
                var s = Sprouts.start(tablet, n, starter = starter)
                var ply = 0
                while (!s.over && ply < 3 * n) {
                    val level = if (ply % 2 == 0) BotLevel.MEDIUM else BotLevel.EASY
                    val m = bot.move(s, level, 17L * n + ply, BotDeadline.after(300L))
                    assertNotNull("$level moves at $n dots, ply $ply", m)
                    s = Sprouts.play(s, m!!)
                    ply++
                    if (!SproutsSearch.anyMove(s)) {
                        s = Sprouts.finish(s)
                        break
                    }
                }
                assertTrue("the $n-dot game (starter $starter) ends", s.over)
            }
        }
    }

    /**
     * Owl's lines look for open space: away from its own dots a line keeps about two gaps from
     * every line already on the board where there is room for it, instead of hugging them.
     */
    @Test
    fun owlTakesTheOpenSpaceRouteInsteadOfHuggingALine() {
        val gap = Sprouts.gap(tablet)
        var s = Sprouts.start(tablet, 4)
        val first = SproutsSearch.line(s, SproutsSearch.links(s).first { it.a != it.b })!!
        s = Sprouts.play(s, first)
        val m = bot.move(s, BotLevel.MEDIUM, 5L, BotDeadline.after(300L))!!
        assertNull("Owl's line passes the gap rule", Sprouts.gapRefusal(s, m.a, m.b, m.points))
        val own = listOf(s.dot(m.a), s.dot(m.b))
        var away = 0
        for (p in m.points) {
            if (own.any { hypot(p.x - it.x, p.y - it.y) < 4.2f * gap }) continue
            away++
            for (line in s.lines) {
                val d = Sprouts.polylineDistance(p, line.points)
                assertTrue("Owl's line keeps about two gaps from the line on the board (was $d < ${1.8f * gap})", d >= 1.8f * gap)
            }
        }
        assertTrue("some of Owl's line runs away from its own dots ($away points)", away >= 5)
    }

    /** Owl draws soft curves: the direction turns a little from point to point, never a hard corner. */
    @Test
    fun owlDrawsASoftCurveNotHardCorners() {
        val s = Sprouts.start(tablet, 4)
        for (seed in listOf(7L, 8L, 9L)) {
            val m = bot.move(s, BotLevel.MEDIUM, seed, BotDeadline.after(300L))!!
            assertTrue("the line has a real route (${m.points.size} points)", m.points.size >= 10)
            var worst = 0.0
            for (i in 1 until m.points.size - 1) {
                val ax = m.points[i].x - m.points[i - 1].x
                val ay = m.points[i].y - m.points[i - 1].y
                val bx = m.points[i + 1].x - m.points[i].x
                val by = m.points[i + 1].y - m.points[i].y
                val ang = Math.toDegrees(Math.atan2(Math.abs((ax * by - ay * bx).toDouble()), (ax * bx + ay * by).toDouble()))
                if (ang > worst) worst = ang
            }
            assertTrue("seed $seed: a soft curve, no hard corner (worst turn ${"%.1f".format(worst)} degrees)", worst < 15.0)
        }
    }
}
