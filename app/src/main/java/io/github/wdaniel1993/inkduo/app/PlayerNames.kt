package io.github.wdaniel1993.inkduo.app

import android.content.Context
import io.github.wdaniel1993.inkduo.R

/**
 * The two player names. Fox and Owl are the defaults; the Settings page can change them. Names are
 * trimmed and capped at [MAX_LEN] characters so a long name cannot break a card or a status line.
 * Rule texts and fixed labels name the players through string placeholders, never by replacing
 * the words "Fox" and "Owl" in finished text.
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
}
