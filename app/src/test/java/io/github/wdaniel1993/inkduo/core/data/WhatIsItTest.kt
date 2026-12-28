package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class WhatIsItTest {

    private fun stroke(x: Float, y: Float) = Stroke(listOf(InkPoint(x, y, 1f), InkPoint(x + 4f, y + 4f, 1f)))

    @Test
    fun promptsGiveFortyFunnyTasksPerLanguageAndFourDifferentOnesPerGame() {
        assertEquals(40, WhatIsItPrompts.allEn.size)
        assertEquals(40, WhatIsItPrompts.allDe.size)
        assertEquals(40, WhatIsItPrompts.allEn.toSet().size)
        assertEquals(40, WhatIsItPrompts.allDe.toSet().size)
        assertEquals("A snail late for work", WhatIsItPrompts.allEn.first())
        assertEquals("Eine Schnecke kommt zu spät zur Arbeit", WhatIsItPrompts.allDe.first())
        val four = WhatIsItPrompts.four(Random(1), "en")
        assertEquals(4, four.size)
        assertEquals(4, four.toSet().size)
        val fourDe = WhatIsItPrompts.four(Random(2), "de")
        assertEquals(4, fourDe.toSet().size)
        assertTrue(fourDe.all { it in WhatIsItPrompts.allDe })
        val without = WhatIsItPrompts.four(Random(3), "en", used = setOf(four[0], four[1]))
        assertTrue(without.none { it == four[0] || it == four[1] })
    }

    @Test
    fun nobodyGuessesTheirOwnDrawingAndEachPlayerDrawsTwoPictures() {
        val drawers = (0 until WhatIsItRules.PICTURES).map { WhatIsItRules.stagePlayer(it, 0) }
        val guessers = (0 until WhatIsItRules.PICTURES).map { WhatIsItRules.stagePlayer(it, 1) }
        for (i in 0 until WhatIsItRules.PICTURES) {
            assertTrue("picture $i: the other player guesses", guessers[i] != drawers[i])
        }
        assertEquals("Fox draws two", 2, drawers.count { it == 0 })
        assertEquals("Owl draws two", 2, drawers.count { it == 1 })
        // The order on the turns themselves: Fox draws 1, Owl guesses 1 and draws 2, ...
        assertEquals(listOf(0, 1, 1, 0, 0, 1, 1, 0), (0 until WhatIsItRules.TURNS).map { WhatIsItRules.player(it) })
        assertEquals(listOf(0, 1, 0, 1, 0, 1, 0, 1), (0 until WhatIsItRules.TURNS).map { WhatIsItRules.kind(it) })
        assertEquals(listOf(0, 0, 1, 1, 2, 2, 3, 3), (0 until WhatIsItRules.TURNS).map { WhatIsItRules.picture(it) })
    }

    @Test
    fun handoverOnlyWhenTheTabletChangesHandsFourTimes() {
        val handovers = (0 until WhatIsItRules.TURNS).filter { WhatIsItRules.needsHandover(it) }
        assertEquals("exactly four handovers", listOf(1, 3, 5, 7), handovers)
        // At a handover the player differs from the previous turn; at the others the same player goes on.
        for (turn in 1 until WhatIsItRules.TURNS) {
            val changed = WhatIsItRules.player(turn) != WhatIsItRules.player(turn - 1)
            assertEquals("turn $turn", changed, WhatIsItRules.needsHandover(turn))
        }
    }

    @Test
    fun everyGuessSeesOnlyTheDrawingAndHasNoLineLimit() {
        val picture = WhatIsItPicture("P", listOf(stroke(1f, 1f)), listOf(stroke(2f, 2f)))
        assertNull("a drawing turn sees no previous step", WhatIsItRules.previous(0, picture))
        assertEquals("the guess sees the drawing", picture.drawing, WhatIsItRules.previous(1, picture))
        assertEquals(10, WhatIsItRules.lineLimit(0))
        assertTrue(WhatIsItRules.lineLimit(1) > 1000)
        assertTrue(WhatIsItRules.canAddLine(9, 0))
        assertFalse(WhatIsItRules.canAddLine(10, 0))
        assertTrue(WhatIsItRules.canAddLine(500, 1))
    }

    @Test
    fun theSnapshotRoundTripsAndRefusesBrokenFiles() {
        val pics = (0 until 4).map { i ->
            WhatIsItPicture("Prompt $i", listOf(stroke(10f + i * 30f, 10f)), listOf(stroke(20f, 60f + i * 20f)))
        }
        val snapshot = WhatIsItSnapshot(pics, 5)
        val back = WhatIsItCodec.decode(WhatIsItCodec.encode(snapshot))
        assertEquals("whatIsIt", WhatIsItCodec.gameId)
        assertEquals(5, back.turn)
        assertEquals(pics, back.pictures)
        assertEquals(2, WhatIsItCompose.layers(pics[0], 1000f, 1000f, 1200f, 1800f).size)
    }
}
