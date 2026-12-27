package io.github.wdaniel1993.inkduo.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/** Prompts: German on a German device, English otherwise, same count and freely translated. */
class PromptsTest {

    @Test
    fun theGermanListHasOneTranslationPerEnglishPromptAndNothingIsBlank() {
        assertEquals("one German prompt per English prompt", Prompts.all.size, Prompts.allDe.size)
        assertTrue("sixty prompts or more", Prompts.all.size >= 60)
        assertTrue("no blank English prompt", Prompts.all.all { it.isNotBlank() })
        assertTrue("no blank German prompt", Prompts.allDe.all { it.isNotBlank() })
        // Freely translated, not copied: almost every German prompt differs from its English one.
        val same = Prompts.all.indices.count { Prompts.all[it] == Prompts.allDe[it] }
        assertTrue("the German list is translated, not copied", same == 0)
    }

    @Test
    fun aGermanDeviceGetsGermanPromptsAndEveryOtherLanguageEnglish() {
        assertEquals(Prompts.allDe, Prompts.forLanguage("de"))
        assertEquals(Prompts.allDe, Prompts.forLanguage("de-AT"))
        assertEquals("English stays the fallback", Prompts.all, Prompts.forLanguage("en"))
        assertEquals(Prompts.all, Prompts.forLanguage("fr"))
        assertEquals(Prompts.all, Prompts.forLanguage(""))
        val chosen = Prompts.next(Random(7), "de")
        assertTrue("the chosen German prompt is from the German list", chosen in Prompts.allDe)
        assertNotEquals("and it is not an English one", chosen, Prompts.next(Random(7), "en"))
    }

    @Test
    fun theSameSeedAsksTheSamePromptInEitherLanguage() {
        assertEquals(Prompts.pick(42, "en"), Prompts.pick(42, "en"))
        assertEquals(Prompts.pick(42, "de"), Prompts.pick(42, "de"))
        assertEquals("same index in both lists", Prompts.all.indexOf(Prompts.pick(42, "en")), Prompts.allDe.indexOf(Prompts.pick(42, "de")))
        assertEquals("negative seeds work too", Prompts.all[Math.floorMod(-3, Prompts.all.size).toInt()], Prompts.pick(-3, "en"))
    }
}
