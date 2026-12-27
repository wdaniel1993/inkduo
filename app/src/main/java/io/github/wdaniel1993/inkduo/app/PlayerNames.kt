package io.github.wdaniel1993.inkduo.app

import android.content.Context
import io.github.wdaniel1993.inkduo.R

/**
 * The two player names. Fox and Owl are the defaults; the Settings page can change them. Names are
 * trimmed and capped at [MAX_LEN] characters so a long name cannot break a card or a status line.
 * Rule texts that talk about "Fox" and "Owl" use [localize] so the current names appear there too.
 */
object PlayerNames {
    const val MAX_LEN = 14
    private const val PREFS = "inkduo"
    private const val KEY0 = "playerName0"
    private const val KEY1 = "playerName1"

    private fun key(player: Int) = if (player == 0) KEY0 else KEY1

    fun defaultName(context: Context, player: Int): String =
        context.getString(if (player == 0) R.string.player_a else R.string.player_b)

    fun name(context: Context, player: Int): String {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(player), null)
        val clean = saved?.trim()?.take(MAX_LEN).orEmpty()
        return clean.ifEmpty { defaultName(context, player) }
    }

    /** Stores [name] for [player]; a blank name restores the default (Fox / Owl). */
    fun set(context: Context, player: Int, name: String) {
        val clean = name.trim().take(MAX_LEN)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (clean.isEmpty()) remove(key(player)) else putString(key(player), clean)
        }.apply()
    }

    /** Replaces the default names inside a rule text or a fixed label with the current names. */
    fun localize(context: Context, text: String): String {
        val a = name(context, 0)
        val b = name(context, 1)
        return text.replace("Fox", a).replace("Owl", b)
    }
}
