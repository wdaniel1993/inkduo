package io.github.wdaniel1993.inkduo.app

import io.github.wdaniel1993.inkduo.R
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Every rule card stays short: at most three short sentences, and Blind Portrait says "hidden". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class RulesTextTest {

    private val rules = listOf(
        "rules_squiggle" to R.string.rules_squiggle,
        "rules_tictactoe" to R.string.rules_tictactoe,
        "rules_monster" to R.string.rules_monster,
        "rules_dotsandboxes" to R.string.rules_dotsandboxes,
        "rules_papersoccer" to R.string.rules_papersoccer,
        "rules_ultimate" to R.string.rules_ultimate,
        "rules_sim" to R.string.rules_sim,
        "rules_twohalves" to R.string.rules_twohalves,
        "rules_blindportrait" to R.string.rules_blindportrait,
        "rules_onelineeach" to R.string.rules_onelineeach,
        "rules_picturetelephone" to R.string.rules_picturetelephone,
        "rules_bridge" to R.string.rules_bridge,
    )

    @Test
    fun everyRuleCardHasAtMostThreeShortSentences() {
        val app = RuntimeEnvironment.getApplication()
        for ((name, id) in rules) {
            val text = app.getString(id)
            val sentences = text.split(Regex("[.!?](\\s|$)")).map { it.trim() }.filter { it.isNotEmpty() }
            assertTrue("$name has ${sentences.size} sentences: $text", sentences.size <= 3)
            assertTrue("$name is long (${text.length} chars): $text", text.length <= 230)
            for (sentence in sentences) assertTrue("$name has a long sentence: $sentence", sentence.length <= 100)
        }
    }

    @Test
    fun blindPortraitSaysTheInkIsHiddenNotThatThePageIsWiped() {
        val text = RuntimeEnvironment.getApplication().getString(R.string.rules_blindportrait)
        assertTrue("Blind Portrait says the ink stays hidden: $text", text.contains("hidden"))
        assertTrue("nothing is wiped: $text", !text.contains("wiped"))
    }
}
