package io.github.wdaniel1993.inkduo.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** The stored drawing prompts of the Together games. */
class PromptsTest {

    @Test
    fun aboutSixtyShortPromptsAreStoredInTheApp() {
        assertTrue("about sixty prompts, got ${Prompts.all.size}", Prompts.all.size in 55..70)
        assertTrue("no prompt is blank", Prompts.all.all { it.isNotBlank() })
        assertTrue("no prompt is very long", Prompts.all.all { it.length <= 40 })
        assertTrue("every prompt is different", Prompts.all.distinct().size == Prompts.all.size)
    }

    @Test
    fun thePromptIsChosenFromTheListAndIsRepeatable() {
        assertEquals(Prompts.all[0], Prompts.pick(0))
        assertEquals(Prompts.all[1], Prompts.pick(1))
        assertEquals("wraps around", Prompts.all[0], Prompts.pick(Prompts.all.size.toLong()))
        assertEquals("negative seeds still land in the list", Prompts.all.last(), Prompts.pick(-1))
        val random = Random(7)
        repeat(20) {
            assertTrue(Prompts.next(random) in Prompts.all)
        }
    }
}
