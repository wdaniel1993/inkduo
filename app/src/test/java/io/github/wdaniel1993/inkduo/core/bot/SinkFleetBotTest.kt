package io.github.wdaniel1993.inkduo.core.bot

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleet
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetPlayerView
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetState
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkMove
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class SinkFleetBotTest {

    private val area = Area(0f, 0f, 800f, 1168f)

    /** A well-mixed generator: Java's Random with sequential seeds repeats its first value. */
    private fun rng(seed: Long): Random = Random(seed * 6364136223846793005L + 1442695040888963407L)

    private fun view(
        shotsFired: List<Int> = emptyList(),
        hits: List<Int> = emptyList(),
        sunk: List<List<Int>> = emptyList(),
        pending: List<Int> = emptyList(),
        shotsReceived: List<Int> = emptyList(),
    ) = SinkFleetPlayerView(
        ownShips = listOf(listOf(0, 1, 2, 3)),
        shotsReceived = shotsReceived,
        shotsFired = shotsFired,
        pending = pending,
        hits = hits,
        sunkShips = sunk,
    )

    @Test
    fun mediumFollowsUpAnOpenHit() {
        val v = view(shotsFired = listOf(27, 0, 1), hits = listOf(27))
        val neighbours = setOf(27 - 8, 27 + 8, 27 - 1, 27 + 1)
        for (seed in 1L..60L) {
            val cell = SinkFleetBot.shoot(v, BotLevel.MEDIUM, rng(seed))
            assertTrue("medium goes beside the hit, got $cell", cell in neighbours)
        }
        // A sink closes the ship: no open hit left, so medium hunts anywhere unshot.
        val closed = v.copy(sunkShips = listOf(listOf(25, 26, 27)))
        val any = (1L..60L).map { SinkFleetBot.shoot(closed, BotLevel.MEDIUM, rng(it)) }.toSet()
        assertTrue("medium hunts at random without an open hit", any.size > 5)
        assertTrue("never a shot cell", any.none { it in closed.shotsFired })
    }

    @Test
    fun easyOftenMissesTheChance() {
        val v = view(shotsFired = listOf(27, 0, 1, 2), hits = listOf(27))
        val neighbours = setOf(27 - 8, 27 + 8, 27 - 1, 27 + 1)
        var follow = 0
        val runs = 600
        for (seed in 1L..runs.toLong()) {
            if (SinkFleetBot.shoot(v, BotLevel.EASY, rng(seed)) in neighbours) follow++
        }
        val rate = follow.toFloat() / runs
        assertTrue("easy follows up only now and then: $rate", rate > 0.15f && rate < 0.40f)
    }

    @Test
    fun hardShootsWhereTheMostPossibleShipsFit() {
        // Every cell missed except 27 and 28: only the 2-ship can still fit, and it fits there.
        val missed = (0 until 64).filter { it != 27 && it != 28 }
        val vNoHit = view(shotsFired = missed)
        for (seed in 1L..30L) {
            assertTrue("hard picks a cell the last ship still fits in", SinkFleetBot.shoot(vNoHit, BotLevel.HARD, rng(seed)) in setOf(27, 28))
        }
        // A known sunk ship blocks the cells touching it: with the 4-ship sunk in row 0, the
        // densest cells sit in the open water below, never beside the wreck.
        val wreck = listOf(0, 1, 2, 3)
        val blockedByWreck = (0..11).toSet().filter { it !in wreck }.toSet() + wreck
        val vSunk = view(shotsFired = wreck + listOf(16), hits = wreck, sunk = listOf(wreck))
        for (seed in 1L..30L) {
            val cell = SinkFleetBot.shoot(vSunk, BotLevel.HARD, rng(seed))
            assertTrue("hard avoids the cells beside a sunk ship: $cell", cell !in blockedByWreck)
            assertTrue("never a shot cell", cell !in vSunk.shotsFired)
        }
    }

    @Test
    fun theBotNeverShootsAPendingCell() {
        val v = view(shotsFired = listOf(0), pending = listOf(9, 10))
        for (level in BotLevel.entries) {
            for (seed in 1L..20L) {
                val cell = SinkFleetBot.shoot(v, level, rng(seed))
                assertTrue("$level shot $cell again", cell != 0 && cell != 9 && cell != 10 && cell in 0 until 64)
            }
        }
    }

    @Test
    fun theBotCannotSeeTheHiddenShips() {
        fun placed(humanFleet: List<List<Int>>, shots: List<Int>): SinkFleetState {
            var s = SinkFleet.start(GameOptions(area, mapOf("starter" to "1")))
            for (ship in humanFleet) {
                s = SinkFleet.play(s, SinkMove.Place(ship))
            }
            s = SinkFleet.ready(s)
            for (ship in listOf(listOf(9, 10, 11, 12), listOf(25, 26, 27), listOf(41, 42, 43), listOf(57, 58))) {
                s = SinkFleet.play(s, SinkMove.Place(ship))
            }
            s = SinkFleet.ready(s)
            // Both games: the bot's shots at the human's sea (shots[0]) are the same misses.
            return s.copy(turn = 1, shots = listOf(shots, emptyList()))
        }
        val fleetA = listOf(listOf(0, 1, 2, 3), listOf(16, 17, 18), listOf(32, 33, 34), listOf(48, 49))
        val fleetB = listOf(listOf(4, 5, 6, 7), listOf(20, 21, 22), listOf(36, 37, 38), listOf(52, 53))
        // Same revealed history: two misses on cells neither fleet uses.
        val misses = listOf(8, 15)
        val a = placed(fleetA, misses)
        val b = placed(fleetB, misses)
        assertEquals("only the hidden fleet differs", SinkFleet.viewFor(a, 1), SinkFleet.viewFor(b, 1))
        val bot = SinkFleetBot()
        for (level in BotLevel.entries) {
            for (seed in 1L..40L) {
                // The runner's seed hashes the whole state (hidden fleets too), so the bot must
                // not let a different seed change an answer for the same view.
                val moveA = bot.move(a, level, seed)
                val moveB = bot.move(b, level, seed * 7919L + 13L)
                assertNotNull(moveA)
                assertEquals("$level must not see the hidden fleet (seed $seed)", moveA, moveB)
            }
        }
        // A revealed hit does change the answer: the view and the shots differ.
        val oneHit = placed(fleetA, listOf(2))
        val oneHitB = placed(fleetB, listOf(2))
        assertEquals(listOf(2), SinkFleet.viewFor(oneHit, 1).hits)
        assertEquals(emptyList<Int>(), SinkFleet.viewFor(oneHitB, 1).hits)
    }

    @Test
    fun theBotOnlyMovesWhenItIsItsTurnToShoot() {
        val bot = SinkFleetBot()
        val placing = SinkFleet.start(GameOptions(area))
        assertNull("no move while placing", bot.move(placing, BotLevel.HARD, 1L))
        var s = SinkFleet.start(GameOptions(area, mapOf("starter" to "0")))
        for (ship in listOf(listOf(0, 1, 2, 3), listOf(16, 17, 18), listOf(32, 33, 34), listOf(48, 49))) s = SinkFleet.play(s, SinkMove.Place(ship))
        s = SinkFleet.ready(s)
        for (ship in listOf(listOf(9, 10, 11, 12), listOf(25, 26, 27), listOf(41, 42, 43), listOf(57, 58))) s = SinkFleet.play(s, SinkMove.Place(ship))
        s = SinkFleet.ready(s)
        assertNull("not Owl's turn", bot.move(s, BotLevel.HARD, 1L))
        val owlTurn = s.copy(turn = 1)
        val move = bot.move(owlTurn, BotLevel.MEDIUM, 7L)
        assertNotNull(move)
        val next = SinkFleet.play(owlTurn, move!!)
        assertEquals(SinkPhase.SHOOT, next.phase)
        assertEquals(1, next.pending.size)
    }

    private data class GameResult(val winner: Int?, val shotsFired: List<Int>)

    /** One game between two levels: player 0 plays [level0], player 1 plays [level1]. */
    private fun play(seed: Long, level0: BotLevel, level1: BotLevel): GameResult {
        var s = SinkFleet.start(GameOptions(area, mapOf("starter" to ((seed and 1L).toInt()).toString())))
        val placing = Random(seed * 17 + 3)
        s = SinkFleet.autoPlace(s, placing)
        s = SinkFleet.ready(s)
        s = SinkFleet.autoPlace(s, placing)
        s = SinkFleet.ready(s)
        val rng = Random(seed * 31 + 11)
        var guard = 0
        while (s.phase != SinkPhase.OVER && guard++ < 400) {
            s = when (s.phase) {
                SinkPhase.SHOOT -> {
                    val level = if (s.turn == 0) level0 else level1
                    val view = SinkFleet.viewFor(s, s.turn)
                    SinkFleet.play(s, SinkMove.Shoot(SinkFleetBot.shoot(view, level, rng)))
                }
                SinkPhase.RESULTS -> SinkFleet.done(s)
                else -> error("unexpected phase ${s.phase}")
            }
        }
        val winner = (SinkFleet.outcome(s) as? Outcome.Winner)?.player
        // shots[target] belongs to the other player's shots: player 0 fired at sea 1.
        return GameResult(winner, listOf(s.shots[1].size, s.shots[0].size))
    }

    @Test
    fun theTournamentOrdersTheLevelsAndEveryGameFinishes() {
        val pairs = listOf(
            Triple("Hard", BotLevel.HARD, BotLevel.MEDIUM),
            Triple("Hard", BotLevel.HARD, BotLevel.EASY),
            Triple("Medium", BotLevel.MEDIUM, BotLevel.EASY),
        )
        for ((betterName, better, worse) in pairs) {
            var betterWins = 0
            var worseWins = 0
            var draws = 0
            var maxShots = 0
            for (game in 1..200) {
                val seed = game * 1009L + 13L
                val betterFirst = game % 2 == 0
                val result = if (betterFirst) play(seed, better, worse) else play(seed, worse, better)
                val betterIndex = if (betterFirst) 0 else 1
                when (result.winner) {
                    betterIndex -> betterWins++
                    null -> draws++
                    else -> worseWins++
                }
                assertTrue("${better.name} v ${worse.name} game $game: ${result.shotsFired} shots", result.shotsFired.all { it in 0..64 })
                maxShots = maxOf(maxShots, result.shotsFired.max())
                assertTrue("both sides fired at most 64 shots", result.shotsFired.sum() <= 128)
            }
            println(
                "$betterName vs ${worse.name}: $betterName $betterWins, ${worse.name} $worseWins, draws $draws, " +
                    "max shots by one side $maxShots",
            )
            val rate = betterWins.toFloat() / 200f
            val floor = when {
                better == BotLevel.HARD && worse == BotLevel.EASY -> 0.70f
                else -> 0.55f
            }
            assertTrue("$betterName must beat ${worse.name}: $rate", rate >= floor)
            assertTrue("$betterName must win more than it loses against ${worse.name}", betterWins > worseWins)
        }
    }
}
