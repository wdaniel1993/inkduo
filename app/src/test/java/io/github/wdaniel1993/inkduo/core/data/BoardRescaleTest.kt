package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonster
import io.github.wdaniel1993.inkduo.games.squiggle.Squiggle
import io.github.wdaniel1993.inkduo.games.sprouts.SproutLine
import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * Every game that keeps pixel coordinates in its save (state geometry, ink, undo steps, drawn
 * routes) takes the same board fit when its save is opened on another window: one uniform scale,
 * centred, never stretched — and fitting back and forth does not wear the save down.
 */
class BoardRescaleTest {

    private val home = Area(0f, 0f, 1000f, 1000f)
    private val wide = Area(0f, 0f, 800f, 600f)
    private val stroke = Stroke(listOf(InkPoint(100f, 120f, 1f), InkPoint(700f, 800f, 1f)))

    @Test
    fun sproutDotsAndRoutesMoveTogether() {
        val start = Sprouts.start(home, 3)
        val line = SproutLine(0, 1, listOf(start.dots[0].position, Pt(500f, 500f), start.dots[1].position))
        val saved = start.copy(lines = listOf(line))
        val fitted = Sprouts.rescale(saved, wide)
        val f = BoardFit.between(home, wide)
        for (i in saved.dots.indices) {
            val want = f.map(saved.dots[i].position)
            assertEquals(want.x, fitted.dots[i].x, 0.01f)
            assertEquals(want.y, fitted.dots[i].y, 0.01f)
        }
        val route = fitted.lines.single().points
        assertEquals(fitted.dots[0].x, route.first().x, 0.01f)
        assertEquals(fitted.dots[0].y, route.first().y, 0.01f)
        assertEquals(fitted.dots[1].x, route.last().x, 0.01f)
        assertEquals(fitted.dots[1].y, route.last().y, 0.01f)
        assertEquals(f.map(start.area).width, fitted.area.width, 0.01f)
    }

    @Test
    fun squiggleLinesAndFinishedPicturesTakeTheSameFrame() {
        val saved = Squiggle.start(home).copy(
            squiggle = stroke,
            additions = listOf(stroke),
            pictures = listOf(io.github.wdaniel1993.inkduo.games.squiggle.SquigglePicture(stroke, listOf(stroke), "A tree")),
        )
        val fitted = Squiggle.rescale(saved, wide)
        val f = BoardFit.between(home, wide)
        val want = f.map(stroke)
        assertEquals(want.points, fitted.squiggle!!.points)
        assertEquals(want.points, fitted.additions.single().points)
        assertEquals(want.points, fitted.pictures.single().squiggle.points)
        assertEquals(want.points, fitted.pictures.single().additions.single().points)
        assertEquals("A tree", fitted.pictures.single().title)
    }

    @Test
    fun monsterPartsAndNamedCreaturesMoveTogether() {
        val saved = FoldedMonster.start(home).copy(
            parts = listOf(listOf(stroke), listOf(stroke)),
            creatures = listOf(io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterCreature("Boo", listOf(listOf(stroke)), 0)),
        )
        val fitted = FoldedMonster.rescale(saved, wide)
        val want = BoardFit.between(home, wide).map(stroke)
        assertTrue(fitted.parts.flatten().all { it.points == want.points })
        assertTrue(fitted.creatures.single().parts.flatten().all { it.points == want.points })
        assertEquals("Boo", fitted.creatures.single().name)
    }

    @Test
    fun aGrowingMapFittedToAnotherWindowAndBackLoosesNothing() {
        var state = GrowingMapRules.newMap(1000f, 1000f).copy(coast = listOf(stroke))
        val sizes = listOf(800f to 600f, 600f to 800f, 360f to 640f, 1280f to 800f, 992f to 750f)
        repeat(20) { round ->
            val (w, h) = sizes[round % sizes.size]
            state = GrowingMapRules.rescale(state, w, h)
        }
        state = GrowingMapRules.rescale(state, 1000f, 1000f)
        val end = state.coast.single()
        for ((a, b) in stroke.points.zip(end.points)) {
            val moved = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
            assertTrue("point moved $moved px after 20 window changes", moved <= 1.0)
        }
        // Back on the map's own board it fills the board again: the frame is dropped.
        assertNull("back home the map fills its board again", state.frame)
    }

    @Test
    fun aGrowingMapOnAnotherWindowKeepsItsShapeCentred() {
        val saved = GrowingMapRules.newMap(1000f, 1000f).copy(coast = listOf(stroke))
        val fitted = GrowingMapRules.rescale(saved, 800f, 600f)
        val frame = fitted.frame
        assertNotNull("a map that does not fill the new board keeps its own frame", frame)
        assertEquals(600f, frame!!.width, 0.01f)
        assertEquals(600f, frame.height, 0.01f)
        assertEquals(100f, frame.left, 0.01f)
        assertEquals(0f, frame.top, 0.01f)
        // The codec keeps the frame: the next open on the home board fits from it again.
        val decoded = GrowingMapCodec.decode(GrowingMapCodec.encode(fitted))
        assertEquals(frame, decoded.frame)
    }

    @Test
    fun aTogetherSaveOnAnotherWindowIsFittedToTheBoard() {
        val saved = TwoHalvesSnapshot(
            prompt = "Two cats",
            phase = 0,
            groups = listOf(listOf(stroke)),
            foxGroups = 1,
            leftLayers = 0,
            area = home,
        )
        val decoded = TwoHalvesCodec.decode(TwoHalvesCodec.encode(saved))
        assertEquals(home, decoded.area)
        val fitted = decoded.fitInto(wide)
        val want = BoardFit.between(home, wide).map(stroke)
        assertEquals(want.points, fitted.groups.single().single().points)
        val frame = fitted.area!!
        assertEquals(600f, frame.width, 0.01f)
        assertEquals(100f, frame.left, 0.01f)
        // A save from before window fitting (no area) is left alone.
        val old = TwoHalvesSnapshot("Two cats", 0, listOf(listOf(stroke)), 1, 0)
        assertNull("an old save has no area", TwoHalvesCodec.decode(TwoHalvesCodec.encode(old)).area)
        assertEquals(old.groups, old.fitInto(wide).groups)
    }

    @Test
    fun oneLineAndPortraitAndWhatIsItSavesCarryTheirBoardRectangleToo() {
        val one = OneLineSnapshot("A ship", listOf(stroke), home)
        val oneFitted = OneLineEachCodec.decode(OneLineEachCodec.encode(one)).fitInto(wide)
        assertEquals(BoardFit.between(home, wide).map(stroke).points, oneFitted.lines.single().points)

        val portrait = PortraitSnapshot(0, listOf(stroke), emptyList(), home)
        val portraitFitted = BlindPortraitCodec.decode(BlindPortraitCodec.encode(portrait)).fitInto(wide)
        assertEquals(BoardFit.between(home, wide).map(stroke).points, portraitFitted.fox.single().points)

        val picture = WhatIsItPicture("A fox", listOf(stroke), listOf(stroke))
        val what = WhatIsItSnapshot(listOf(picture, picture, picture, picture), 1, home)
        val whatFitted = WhatIsItCodec.decode(WhatIsItCodec.encode(what)).fitInto(wide)
        assertEquals(BoardFit.between(home, wide).map(stroke).points, whatFitted.pictures[0].drawing.single().points)
        assertEquals(BoardFit.between(home, wide).map(stroke).points, whatFitted.pictures[0].guess.single().points)
    }
}
