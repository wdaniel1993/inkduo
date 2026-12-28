package io.github.wdaniel1993.inkduo.core.bot

/** The three strengths offered against Owl. */
enum class BotLevel { EASY, MEDIUM, HARD }

/**
 * The cutoff for one bot turn: expired once the wall-clock deadline has passed or the search
 * thread was interrupted (the player left, restarted or took the move back). A bot that sees it
 * stops searching and returns its best move so far; with nothing searched it plays a legal move.
 * The same deadline spans the whole turn (bounces and extra boxes included).
 */
class BotDeadline(val endNanos: Long) {
    fun expired(): Boolean = System.nanoTime() >= endNanos || Thread.currentThread().isInterrupted

    companion object {
        /** A deadline [ms] from now (0 = already expired, the quick-legal-move case). */
        fun after(ms: Long): BotDeadline = BotDeadline(System.nanoTime() + ms * 1_000_000L)

        /** No limit (unit tests and benchmarks that want the full search). */
        val NONE = BotDeadline(Long.MAX_VALUE)
    }
}

/**
 * One interface for every game bot: the current state, a level, a seed and a [deadline] go in;
 * one legal move comes out (or null only when the game is over). Bots only use the game's own
 * rules to build moves; the seed makes every choice repeat in tests; every bot returns a legal
 * move by the deadline, so Owl always moves.
 */
interface Bot<S, M> {
    fun move(state: S, level: BotLevel, seed: Long, deadline: BotDeadline = BotDeadline.NONE): M?
}

/** Search value meaning "the deadline hit, throw the partial result away and keep the best so far". */
internal const val SEARCH_ABORTED = Int.MIN_VALUE
