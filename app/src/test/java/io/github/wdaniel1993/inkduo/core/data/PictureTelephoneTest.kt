package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class PictureTelephoneTest {

    private fun stroke(x: Float, y: Float) = Stroke(listOf(InkPoint(x, y, 1f), InkPoint(x + 4f, y + 4f, 1f)))

    @Test
    fun promptsGiveFortyFunnyTasksPerLanguage() {
        assertEquals(40, TelephonePrompts.allEn.size)
        assertEquals(40, TelephonePrompts.allDe.size)
        assertEquals("no duplicate English prompts", 40, TelephonePrompts.allEn.toSet().size)
        assertEquals("no duplicate German prompts", 40, TelephonePrompts.allDe.toSet().size)
        assertTrue(TelephonePrompts.allEn.all { it.isNotBlank() })
        assertTrue(TelephonePrompts.allDe.all { it.isNotBlank() })
        assertEquals("one subject with one twist", "A snail late for work", TelephonePrompts.allEn.first())
        assertEquals("Eine Schnecke kommt zu spät zur Arbeit", TelephonePrompts.allDe.first())
    }

    @Test
    fun theTwoChainsGetTwoDifferentPromptsInTheDeviceLanguage() {
        val (a, b) = TelephonePrompts.two(Random(1), "de")
        assertTrue(a != b)
        assertTrue(a in TelephonePrompts.allDe && b in TelephonePrompts.allDe)
        val (c, d) = TelephonePrompts.two(Random(2), "en", used = setOf("A snail late for work"))
        assertTrue(c != d && c !in setOf("A snail late for work"))
        assertTrue(c in TelephonePrompts.allEn && d in TelephonePrompts.allEn)
    }

    @Test
    fun turnOrderMatchesTheRules() {
        // Fox draws prompt 1, Owl prompt 2, Fox describes Owl's drawing, Owl describes Fox's,
        // then Fox draws Owl's sentence and Owl draws Fox's sentence.
        assertEquals(listOf(0, 1, 0, 1, 0, 1), (0 until TelephoneRules.TURNS).map { TelephoneRules.player(it) })
        assertEquals(listOf(0, 1, 1, 0, 1, 0), (0 until TelephoneRules.TURNS).map { TelephoneRules.chain(it) })
        assertEquals(listOf(0, 0, 1, 1, 2, 2), (0 until TelephoneRules.TURNS).map { TelephoneRules.kind(it) })
    }

    @Test
    fun aDrawingTakesTenLinesAndASentenceHasNoLimit() {
        assertEquals(10, TelephoneRules.lineLimit(0))
        assertEquals(10, TelephoneRules.lineLimit(2))
        assertTrue(TelephoneRules.lineLimit(1) > 1000)
        assertTrue(TelephoneRules.canAddLine(9, 0))
        assertFalse(TelephoneRules.canAddLine(10, 0))
        assertTrue(TelephoneRules.canAddLine(500, 1))
    }

    @Test
    fun everyTurnSeesOnlyTheStepBeforeItsOwn() {
        val chain = TelephoneChain(
            prompt = "P",
            drawing1 = listOf(stroke(1f, 1f)),
            sentence = listOf(stroke(2f, 2f)),
            drawing2 = listOf(stroke(3f, 3f)),
        )
        assertNull("a first drawing sees no previous step", TelephoneRules.previous(0, chain))
        assertEquals("the sentence sees the drawing", chain.drawing1, TelephoneRules.previous(2, chain))
        assertEquals("the last drawing sees the sentence", chain.sentence, TelephoneRules.previous(4, chain))
    }

    @Test
    fun theSnapshotRoundTripsAndRefusesBrokenFiles() {
        val chains = listOf(
            TelephoneChain("A snail late for work", listOf(stroke(10f, 10f)), listOf(stroke(20f, 20f)), listOf(stroke(30f, 30f))),
            TelephoneChain("Eine Katze mit Angst vor Milch", listOf(stroke(40f, 40f))),
        )
        val snapshot = TelephoneSnapshot(chains, 4)
        val back = PictureTelephoneCodec.decode(PictureTelephoneCodec.encode(snapshot))
        assertEquals(4, back.turn)
        assertEquals(2, back.chains.size)
        assertEquals(chains[0], back.chains[0])
        assertEquals(chains[1].prompt, back.chains[1].prompt)
        assertTrue(back.chains[1].sentence.isEmpty())

        fun broken(json: Json) = runCatching { PictureTelephoneCodec.decode(json) }.isFailure
        assertTrue("turn out of range", broken(PictureTelephoneCodec.encode(snapshot).let { j ->
            obj("turn" to Json.Num(9.0), "chains" to (j as Json.Obj).arr("chains"))
        }))
        assertTrue("only one chain", broken(obj("turn" to Json.Num(0.0), "chains" to arr(listOf()))))
        assertTrue("blank prompt", broken(PictureTelephoneCodec.encode(TelephoneSnapshot(listOf(TelephoneChain(" "), TelephoneChain("x")), 0))))
    }

    @Test
    fun theComposedPictureHasDrawingSentenceDrawingCards() {
        val chain = TelephoneChain(
            prompt = "P",
            drawing1 = listOf(stroke(100f, 100f)),
            sentence = listOf(stroke(300f, 500f)),
            drawing2 = listOf(stroke(600f, 900f)),
        )
        val layers = TelephoneCompose.layers(chain, 1000f, 1000f, 1200f, 1800f)
        assertEquals(3, layers.size)
        val band = 600f
        val y0 = layers[0].stroke.points.first().y
        val y1 = layers[1].stroke.points.first().y
        val y2 = layers[2].stroke.points.first().y
        assertTrue("drawing 1 in the top band", y0 >= 0f && y0 < band)
        assertTrue("sentence in the middle band", y1 >= band && y1 < 2 * band)
        assertTrue("drawing 2 in the bottom band", y2 >= 2 * band && y2 <= 3 * band)
        // Each step keeps its own caption line at the top of its band: no ink in the caption zone.
        val captionZone = band * 0.17f
        for (layer in layers) for (p in layer.stroke.points) {
            val rel = p.y % band
            assertTrue("ink in the caption line: ${p.y}", rel >= captionZone - 1f)
        }
        for (layer in layers) for (p in layer.stroke.points) {
            assertTrue("inside the picture width", p.x in 0f..1200f)
            assertTrue("inside the picture height", p.y in 0f..1800f)
        }
    }
}
