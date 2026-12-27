package io.github.wdaniel1993.inkduo.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrokeTrackerTest {

    private val tracker = StrokeTracker()

    @Test
    fun downMoveUpYieldsTheStrokeWithHistoryInOrder() {
        tracker.down(0, true, 1f, 2f, 0.5f)
        tracker.move(listOf(InkPoint(1.5f, 2.5f, 0.5f)), 3f, 4f, 0.6f)
        val stroke = tracker.up(5f, 6f, 0.7f)
        assertEquals(
            listOf(InkPoint(1f, 2f, 0.5f), InkPoint(1.5f, 2.5f, 0.5f), InkPoint(3f, 4f, 0.6f), InkPoint(5f, 6f, 0.7f)),
            stroke?.points,
        )
        assertFalse(tracker.tracking)
        assertNull("a finished stroke is not handed out twice", tracker.up(0f, 0f, 0f))
    }

    @Test
    fun fingerFirstThenPenPointerDownStartsTheStroke() {
        tracker.down(0, false, 10f, 10f, 1f) // palm rests first, finger drawing off
        assertFalse(tracker.tracking)
        assertEquals(StrokeTracker.PointerResult.STARTED, tracker.pointerDown(1, true, 20f, 20f, 0.5f, pen = true))
        assertTrue(tracker.tracking)
        assertEquals(1, tracker.active)
        tracker.move(emptyList(), 21f, 20f, 0.5f)
        val stroke = tracker.up(22f, 20f, 0.5f)
        assertEquals(3, stroke?.points?.size)
        assertEquals(20f, stroke?.points?.first()?.x)
    }

    @Test
    fun aPenCancelsAFingerStrokeAndTakesOver() {
        tracker.down(0, true, 1f, 1f, 1f) // a finger draws (finger drawing on)
        tracker.move(emptyList(), 2f, 2f, 1f)
        assertEquals(StrokeTracker.PointerResult.REPLACED, tracker.pointerDown(5, true, 30f, 30f, 0.6f, pen = true))
        assertEquals("the pen pointer is active", 5, tracker.active)
        assertEquals("the finger samples are gone", listOf(30f), tracker.live.map { it.x })
        tracker.move(emptyList(), 31f, 30f, 0.6f)
        val stroke = tracker.up(32f, 30f, 0.6f)
        assertEquals("only the pen's stroke is produced", listOf(30f, 31f, 32f), stroke?.points?.map { it.x })
    }

    @Test
    fun aRestingPalmFollowedByThePenDrawsOnlyThePenStroke() {
        // With finger drawing on, the palm landing first starts a finger stroke ...
        tracker.down(0, true, 5f, 5f, 1f)
        assertTrue(tracker.tracking)
        // ... which the pen cancels and replaces.
        assertEquals(StrokeTracker.PointerResult.REPLACED, tracker.pointerDown(1, true, 40f, 40f, 0.5f, pen = true))
        tracker.move(emptyList(), 41f, 40f, 0.5f)
        val stroke = tracker.up(42f, 40f, 0.5f)
        assertEquals(listOf(40f, 41f, 42f), stroke?.points?.map { it.x })
    }

    @Test
    fun aSecondFingerCancelsTheFingerStrokeAndFurtherFingersAreIgnored() {
        tracker.down(0, true, 1f, 1f, 1f)
        tracker.move(emptyList(), 2f, 2f, 1f)
        assertEquals(StrokeTracker.PointerResult.CANCELLED, tracker.pointerDown(1, true, 9f, 9f, 1f))
        assertFalse("the finger stroke is cancelled", tracker.tracking)
        assertTrue("its samples are dropped", tracker.live.isEmpty())
        assertNull("lifting the cancelled stroke yields nothing", tracker.pointerUp(1))
        assertEquals(
            "a third finger of the same gesture is ignored",
            StrokeTracker.PointerResult.IGNORED,
            tracker.pointerDown(2, true, 10f, 10f, 1f),
        )
        assertFalse(tracker.tracking)
        // The gesture ends with ACTION_UP; a new gesture may draw again.
        assertNull(tracker.up(0f, 0f, 0f))
        tracker.down(3, true, 20f, 20f, 1f)
        assertTrue(tracker.tracking)
    }

    @Test
    fun aPalmOrFingerDoesNotDisturbThePenStroke() {
        tracker.down(0, true, 1f, 1f, 1f, pen = true)
        tracker.move(emptyList(), 2f, 2f, 1f)
        assertEquals(StrokeTracker.PointerResult.IGNORED, tracker.pointerDown(1, true, 9f, 9f, 1f))
        assertEquals("the pen pointer keeps drawing", 0, tracker.active)
        tracker.move(emptyList(), 3f, 3f, 1f)
        val stroke = tracker.up(4f, 4f, 1f)
        assertEquals(listOf(1f, 2f, 3f, 4f), stroke?.points?.map { it.x })
    }

    @Test
    fun aSecondPenPointerIsIgnoredWhileAPenStrokeIsActive() {
        tracker.down(0, true, 1f, 1f, 1f, pen = true)
        assertEquals(StrokeTracker.PointerResult.IGNORED, tracker.pointerDown(1, true, 9f, 9f, 1f, pen = true))
        tracker.move(emptyList(), 2f, 2f, 1f)
        val stroke = tracker.up(3f, 3f, 1f)
        assertEquals(listOf(1f, 2f, 3f), stroke?.points?.map { it.x })
    }

    @Test
    fun pointerUpOnlyEndsTheStrokesOwnPointer() {
        tracker.down(0, false, 0f, 0f, 0f)
        tracker.pointerDown(7, true, 1f, 1f, 1f, pen = true)
        assertNull("another pointer lifting does not end the stroke", tracker.pointerUp(0))
        assertTrue(tracker.tracking)
        val stroke = tracker.pointerUp(7)
        assertEquals(1, stroke?.points?.size)
        assertFalse(tracker.tracking)
    }

    @Test
    fun cancelAndPointerLossDropTheStroke() {
        tracker.down(0, true, 1f, 1f, 1f)
        tracker.move(emptyList(), 2f, 2f, 1f)
        tracker.cancel()
        assertFalse(tracker.tracking)
        assertNull(tracker.up(3f, 3f, 1f))
        assertTrue(tracker.live.isEmpty())
    }

    @Test
    fun eventsWithoutAnActiveStrokeAreHarmless() {
        tracker.move(emptyList(), 1f, 1f, 1f)
        assertEquals(0, tracker.live.size)
        assertNull(tracker.pointerUp(3))
        tracker.down(2, false, 0f, 0f, 0f)
        assertFalse(tracker.tracking)
        assertTrue(tracker.live.isEmpty())
    }
}
