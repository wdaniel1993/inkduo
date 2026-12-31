package io.github.wdaniel1993.inkduo.games.sprouts

import io.github.wdaniel1993.inkduo.core.TestInk
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.Outcome
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SproutsTest {

    private val tablet = Area(48f, 220f, 944f, 1180f)
    private val phone = Area(16f, 140f, 344f, 620f)

    /** A stroke through the given points. */
    private fun stroke(vararg pts: Pt): Stroke = Stroke(pts.map { TestInk.pt(it.x, it.y) })

    /** A stroke along a straight line from [from] to [to], sampled every few px like a pen stroke. */
    private fun straight(from: Pt, to: Pt): Stroke {
        val steps = 40
        return Stroke((0..steps).map { i ->
            val t = i.toFloat() / steps
            TestInk.pt(from.x + (to.x - from.x) * t, from.y + (to.y - from.y) * t)
        })
    }

    private fun accept(state: SproutsState, stroke: Stroke): SproutsMove {
        val r = Sprouts.readMove(state, listOf(stroke))
        assertTrue("expected accepted, was $r", r is MoveResult.Accepted)
        return (r as MoveResult.Accepted).move
    }

    private fun refusal(state: SproutsState, stroke: Stroke): String {
        val r = Sprouts.readMove(state, listOf(stroke))
        assertTrue("expected refused, was $r", r is MoveResult.Rejected)
        return (r as MoveResult.Rejected).message
    }

    @Test
    fun aGameStartsWithThreeFourOrFiveDots() {
        assertEquals(listOf(3, 4, 5), Sprouts.DOT_COUNTS)
        assertEquals(listOf(3, 4), Sprouts.PHONE_DOT_COUNTS)
        val s = Sprouts.start(tablet)
        assertEquals(3, s.dots.size)
        assertEquals(0, s.turn)
        assertTrue("no ink yet", s.lines.isEmpty())
        for (d in s.dots) assertEquals("a start dot has all three ends free", 3, d.free)
        for (n in listOf(4, 5)) {
            val g = Sprouts.start(tablet, n)
            assertEquals(n, g.dots.size)
            assertEquals(n, g.startCount)
        }
    }

    @Test
    fun theStartDotsSitOnACircleInsideTheBoard() {
        for (area in listOf(tablet, phone)) {
            for (n in listOf(3, 4, 5)) {
                val s = Sprouts.start(area, n)
                val cx = (area.left + area.right) / 2f
                val cy = (area.top + area.bottom) / 2f
                for (d in s.dots) {
                    assertTrue("inside the board", d.x in area.left..area.right && d.y in area.top..area.bottom)
                    assertEquals(area.minSide * Sprouts.START_RADIUS, hypot(d.x - cx, d.y - cy), 0.5f)
                }
            }
        }
    }

    @Test
    fun aLineBetweenTwoDotsPutsANewDotOnItAndUsesTwoEnds() {
        val s = Sprouts.start(tablet)
        val move = accept(s, straight(s.dot(0), s.dot(1)))
        assertEquals(0, move.a)
        assertEquals(1, move.b)
        val after = Sprouts.play(s, move)
        assertEquals("one new dot", 4, after.dots.size)
        val m = after.dots[3]
        assertEquals("the new dot already has two ends used", 2, m.ends)
        assertEquals(1, m.free)
        assertEquals(1, after.dots[0].ends)
        assertEquals(1, after.dots[1].ends)
        assertEquals(0, after.dots[2].ends)
        assertEquals("turn passes", 1, after.turn)
        assertEquals(1, after.moves)
        assertEquals("two halves", 2, after.lines.size)
        assertEquals("half one", 0, after.lines[0].a)
        assertEquals(3, after.lines[0].b)
        assertEquals("half two", 3, after.lines[1].a)
        assertEquals(1, after.lines[1].b)
    }

    @Test
    fun aDotTakesThreeLineEndsAndFullDotsAreFull() {
        val s = Sprouts.start(tablet)
        var g = s
        // Three lines from dot 0: to 1, to 2, and one more to the new dot on the first line.
        g = Sprouts.play(g, accept(g, straight(g.dot(0), g.dot(1))))
        g = Sprouts.play(g, accept(g, straight(g.dot(0), g.dot(2))))
        assertEquals(2, g.dots[0].ends)
        assertFalse(g.dots[0].full)
        // Third end: dot 0 to the new dot (index 3) with a route round the right of the triangle.
        val target = g.dot(3)
        val bow = listOf(g.dot(0), Pt(700f, 430f), Pt(700f, 560f), target)
        g = Sprouts.play(g, accept(g, stroke(*bow.toTypedArray())))
        assertTrue("three ends make the dot full", g.dots[0].full)
        assertEquals(3, g.dots[0].ends)
        val before = g
        assertEquals("That dot is full", refusal(before, straight(before.dot(0), before.dot(2))))
    }

    @Test
    fun aLoopUsesTwoEndsOnTheSameDot() {
        val s = Sprouts.start(tablet)
        val d = s.dot(0)
        val r = representativeGap(s)
        // A loop above the top dot: a small circle sitting on the dot.
        val circle = (0..72).map { i ->
            val th = Math.toRadians(i * 5.0)
            TestInk.pt(d.x + r * 2f * sin(th).toFloat(), d.y - r * 2f + r * 2f * cos(th).toFloat())
        }
        val move = accept(s, Stroke(circle))
        assertEquals(0, move.a)
        assertEquals(0, move.b)
        val after = Sprouts.play(s, move)
        assertEquals("a loop uses two ends", 2, after.dots[0].ends)
        assertEquals(4, after.dots.size)
        val m = after.dots[3]
        assertEquals(2, m.ends)
        assertEquals("the new dot sits above the dot", true, m.y < d.y)
    }

    @Test
    fun aStrokeMustStartAndEndOnDots() {
        val s = Sprouts.start(tablet)
        val off = Pt(s.dot(0).x + 3f * Sprouts.snap(tablet), s.dot(0).y)
        assertEquals("Start the line on a dot", refusal(s, stroke(off, s.dot(1))))
        assertEquals("End the line on a dot", refusal(s, stroke(s.dot(0), off)))
    }

    @Test
    fun aLineThatCrossesALineIsRefused() {
        val s = Sprouts.start(tablet, 4)
        val g = Sprouts.play(s, accept(s, straight(s.dot(0), s.dot(2))))
        val mid = g.dot(4)
        val bowed = stroke(g.dot(3), Pt(mid.x - 60f, mid.y + 160f), Pt(mid.x, mid.y + 170f), Pt(mid.x + 60f, mid.y + 160f), g.dot(1))
        assertEquals("The line crosses or touches a line", refusal(g, bowed))
    }

    @Test
    fun aLineThatComesTooCloseToALineIsRefused() {
        val s = Sprouts.start(tablet)
        val a = s.dot(0)
        val b = s.dot(1)
        val g = Sprouts.play(s, accept(s, straight(a, b)))
        val gap = Sprouts.gap(tablet)
        // A line from dot 0 to dot 2 that runs within half a gap of the first line.
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        val nx = -dy / len
        val ny = dx / len
        val near = Pt(a.x + dx * 0.4f + nx * gap * 0.5f, a.y + dy * 0.4f + ny * gap * 0.5f)
        assertEquals("Too close to another line", refusal(g, stroke(a, near, g.dot(2))))
    }

    @Test
    fun aLineThatComesTooCloseToADotIsRefused() {
        val s = Sprouts.start(tablet)
        val gap = Sprouts.gap(tablet)
        // From dot 0 to dot 1 through a point half a gap above dot 2: clear of the dot's own
        // circle, but well inside the gap.
        val d2 = s.dot(2)
        val way = Pt(d2.x, d2.y - gap * 0.55f)
        assertEquals("Too close to a dot", refusal(s, stroke(s.dot(0), way, s.dot(1))))
    }

    @Test
    fun aLineThatComesTooCloseToItselfIsRefused() {
        val s = Sprouts.start(tablet)
        val gap = Sprouts.gap(tablet)
        val a = s.dot(0)
        val b = s.dot(1)
        // Out to the right, a short step down, straight back left half a gap below the first leg,
        // then down to dot 1: the two legs never cross, they are just too close.
        val out = Pt(a.x + 200f, a.y)
        val down = Pt(a.x + 200f, a.y + gap * 0.55f)
        val back = Pt(a.x + 20f, a.y + gap * 0.55f)
        assertEquals("The line is too close to itself", refusal(s, stroke(a, out, down, back, b)))
    }

    @Test
    fun aLineThatTouchesAnotherDotIsRefused() {
        val s = Sprouts.start(tablet)
        val g = Sprouts.play(s, accept(s, straight(s.dot(0), s.dot(2))))
        // A bowed line from dot 1 to dot 2 that passes right over the new dot in the middle.
        val mid = g.dot(3)
        val bowed = stroke(g.dot(1), Pt(mid.x + 40f, mid.y + 20f), Pt(mid.x, mid.y + 4f), g.dot(2))
        assertEquals("The line crosses or touches a dot", refusal(g, bowed))
    }

    @Test
    fun aLineThatCrossesItselfIsRefused() {
        val s = Sprouts.start(tablet, 4)
        // From the top dot out to the right, across and back to the bottom dot, crossing its own
        // first leg on the way.
        val g = s
        val a = g.dot(0)
        val b = g.dot(2)
        val loopBack = stroke(
            a, Pt(a.x + 120f, a.y + 60f), Pt(a.x + 140f, a.y + 200f),
            Pt(a.x - 60f, a.y + 200f), Pt(a.x - 40f, a.y + 60f), Pt(a.x + 30f, a.y + 120f), b,
        )
        assertEquals("The line crosses itself", refusal(g, loopBack))
    }

    @Test
    fun theLineSnapsOntoItsDotsAndKeepsItsRoute() {
        val s = Sprouts.start(tablet)
        val a = s.dot(0)
        val b = s.dot(1)
        // A stroke that starts and ends slightly off the dots and bows a little.
        val snap = Sprouts.snap(tablet)
        val raw = ArrayList<InkPoint>()
        val bow = Pt((a.x + b.x) / 2f + 40f, (a.y + b.y) / 2f - 40f)
        for (i in 0..40) {
            val t = i / 40f
            val x = (1 - t) * (1 - t) * a.x + 2 * (1 - t) * t * bow.x + t * t * b.x
            val y = (1 - t) * (1 - t) * a.y + 2 * (1 - t) * t * bow.y + t * t * b.y
            raw.add(TestInk.pt(x + (if (i == 0) snap * 0.3f else 0f), y + (if (i == 40) -snap * 0.3f else 0f)))
        }
        val move = accept(s, Stroke(raw))
        assertEquals("start snapped", a.x, move.points.first().x, 0.01f)
        assertEquals(a.y, move.points.first().y, 0.01f)
        assertEquals("end snapped", b.x, move.points.last().x, 0.01f)
        assertEquals(b.y, move.points.last().y, 0.01f)
        // Every interior point stays close to the drawn curve: the route is not changed.
        for (p in move.points) {
            val t = ((p.x - a.x) * (b.x - a.x) + (p.y - a.y) * (b.y - a.y)) / ((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y))
            val straightX = a.x + t * (b.x - a.x)
            val straightY = a.y + t * (b.y - a.y)
            val toBow = hypot(p.x - bow.x, p.y - bow.y)
            val toChord = hypot(p.x - straightX, p.y - straightY)
            assertTrue("the point lies on the drawn bow", toBow + toChord <= hypot(a.x - bow.x, a.y - bow.y) + hypot(b.x - bow.x, b.y - bow.y) + 2f)
        }
    }

    @Test
    fun theTurnPassesAndTheOtherPlayerStartsTheRematch() {
        val s = Sprouts.start(tablet)
        val g = Sprouts.play(s, accept(s, straight(s.dot(0), s.dot(1))))
        assertEquals(1, g.turn)
        val again = Sprouts.rematch(g)
        assertEquals("same number of dots", 3, again.dots.size)
        assertEquals("the other player starts", 1, again.starter)
        assertEquals(1, again.turn)
        assertTrue(again.lines.isEmpty())
        assertEquals(0, again.moves)
        val third = Sprouts.rematch(again)
        assertEquals(0, third.starter)
    }

    @Test
    fun theNewDotSitsNearTheMiddleWhereThereIsMostRoom() {
        val s = Sprouts.start(tablet)
        val a = s.dot(0)
        val b = s.dot(1)
        // A line that swings far to the right and passes the middle: the new dot should be near
        // the middle of the route rather than at one end.
        val move = accept(s, straight(a, b))
        val after = Sprouts.play(s, move)
        val m = after.dots[3]
        val mid = Pt((a.x + b.x) / 2f, (a.y + b.y) / 2f)
        assertTrue("new dot near the middle of the line", hypot(m.x - mid.x, m.y - mid.y) < Sprouts.gap(tablet) * 2f)
    }

    @Test
    fun aFinishedGameGoesToThePlayerWhoDrewTheLastLine() {
        var s = Sprouts.start(tablet)
        var guard = 0
        while (guard < 12) {
            val move = SproutsTestSupport.firstMove(s) ?: break
            s = Sprouts.play(s, move)
            guard++
        }
        assertNull("still running before the check", Sprouts.outcome(s))
        assertFalse("no line is left", SproutsSearch.anyMove(s))
        val done = Sprouts.finish(s)
        val outcome = Sprouts.outcome(done)
        assertTrue(outcome is Outcome.Winner)
        assertEquals("the player who drew the last line", 1 - done.turn, (outcome as Outcome.Winner).player)
        assertNull("a stroke after the end is refused", Sprouts.readMove(done, listOf(straight(done.dot(0), done.dot(1)))) as? MoveResult.Accepted)
    }

    @Test
    fun aFinishedGameTakesNoMoreMoves() {
        val s = Sprouts.finish(Sprouts.start(tablet))
        assertEquals("The game is over", refusal(s, straight(s.dot(0), s.dot(1))))
        assertEquals(s, Sprouts.play(s, SproutsMove(0, 1, listOf(s.dot(0), s.dot(1)))))
        assertEquals("winner is the other player", 1, ((Sprouts.outcome(s) as Outcome.Winner).player))
    }

    private fun representativeGap(s: SproutsState): Float = Sprouts.gap(s.area)
}
