package io.github.wdaniel1993.inkduo.app

import android.content.Context

/** Best stars per bridge (bit 1 vehicle, bit 2 ink, bit 4 bonus) and failed test counts. */
class BridgeProgress(context: Context) {
    private val prefs = context.getSharedPreferences("inkduo", Context.MODE_PRIVATE)

    fun stars(level: Int): Int = prefs.getInt("bridgeStars_$level", 0)

    /** Keeps the best result: stars only ever grow. */
    fun award(level: Int, bits: Int): Int {
        val best = stars(level) or bits
        if (best != stars(level)) prefs.edit().putInt("bridgeStars_$level", best).commit()
        return best
    }

    fun fails(level: Int): Int = prefs.getInt("bridgeFails_$level", 0)

    fun addFail(level: Int): Int {
        val n = fails(level) + 1
        prefs.edit().putInt("bridgeFails_$level", n).commit()
        return n
    }

    /** A bridge opens after the previous one has its first star, or three failed tests. */
    fun unlocked(level: Int): Boolean =
        level == 0 || stars(level - 1) >= 1 || fails(level - 1) >= 3
}
