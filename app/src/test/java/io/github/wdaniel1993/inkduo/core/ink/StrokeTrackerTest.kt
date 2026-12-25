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
        tracker.down(0, false, 10f, 10f, 1f) // palm rests first
        assertFalse(tracker.tracking)
        tracker.pointerDown(1, true, 20f, 20f, 0.5f) // pen arrives
        assertTrue(tracker.tracking)
        assertEquals(1, tracker.active)
        tracker.move(emptyList(), 21f, 20f, 0.5f)
        val stroke = tracker.up(22f, 20f, 0.5f)
        assertEquals(3, stroke?.points?.size)
        assertEquals(20f, stroke?.points?.first()?.x)
    }

    @Test
    fun secondPointerIsIgnoredWhileAStrokeIsActive() {
        tracker.down(0, true, 1f, 1f, 1f)
        tracker.pointerDown(1, true, 9f, 9f, 1f) // a second pen/finger mid-stroke
        tracker.move(emptyList(), 2f, 2f, 1f)
        val stroke = tracker.up(3f, 3f, 1f)
        assertEquals(listOf(1f, 2f, 3f), stroke?.points?.map { it.x })
    }

    @Test
    fun pointerUpOnlyEndsTheStrokesOwnPointer() {
        tracker.down(0, false, 0f, 0f, 0f)
        tracker.pointerDown(7, true, 1f, 1f, 1f)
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
