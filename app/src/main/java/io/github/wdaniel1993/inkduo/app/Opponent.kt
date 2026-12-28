package io.github.wdaniel1993.inkduo.app

import android.content.Context
import io.github.wdaniel1993.inkduo.core.bot.BotLevel

/** Who plays a duel: two people on the tablet, or the human Fox against the Owl bot. */
enum class DuelMode { TWO, OWL }

data class DuelChoice(val mode: DuelMode = DuelMode.TWO, val level: BotLevel = BotLevel.MEDIUM)

/** Remembers the last choice per duel screen so Start is one tap; Owl games have their own keys. */
object OpponentPrefs {
    private const val PREFS = "inkduo"

    fun choice(context: Context, baseKey: String): DuelChoice {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val mode = if (p.getString("duelMode_$baseKey", "two") == "owl") DuelMode.OWL else DuelMode.TWO
        val level = runCatching { BotLevel.valueOf(p.getString("duelLevel_$baseKey", "") ?: "") }.getOrDefault(BotLevel.MEDIUM)
        return DuelChoice(mode, level)
    }

    fun save(context: Context, baseKey: String, choice: DuelChoice) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("duelMode_$baseKey", if (choice.mode == DuelMode.OWL) "owl" else "two")
            .putString("duelLevel_$baseKey", choice.level.name)
            .apply()
    }

    fun sessionKey(baseKey: String, mode: DuelMode): String = if (mode == DuelMode.OWL) "$baseKey-owl" else baseKey
    fun scoreKey(baseKey: String, mode: DuelMode): String = if (mode == DuelMode.OWL) "$baseKey-owl" else baseKey
}
