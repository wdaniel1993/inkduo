package io.github.wdaniel1993.inkduo.core.bot

/** The three strengths offered against Owl. */
enum class BotLevel { EASY, MEDIUM, HARD }

/**
 * One interface for every game bot: the current state, a level and a seed go in; one legal move
 * comes out (or null when the game is over). Bots only use the game's own rules to build moves;
 * the seed makes every choice repeat in tests.
 */
interface Bot<S, M> {
    fun move(state: S, level: BotLevel, seed: Long): M?
}
