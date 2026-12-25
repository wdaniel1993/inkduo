package io.github.wdaniel1993.inkduo.core.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AreaTest {

    @Test
    fun insetTakesTheMarginOffEverySide() {
        assertEquals(Area(20f, 30f, 180f, 230f), Area(0f, 10f, 200f, 250f).inset(20f))
    }

    @Test
    fun fitAspectKeepsTheSquareBoardSquareInsideAPortraitView() {
        val board = Area(0f, 0f, 1080f, 1440f).inset(64f)
        val square = board.fitAspect(1f)
        assertEquals(square.width, square.height, 0.01f)
        assertEquals(board.width, square.width, 0.01f)
        assertEquals(board.left, square.left, 0.01f)
        assertEquals(board.top + (board.height - square.height) / 2f, square.top, 0.01f)
    }

    @Test
    fun fitAspectOfAPaperSoccerPitchHasSquareCells() {
        val board = Area(0f, 0f, 1080f, 1440f).inset(64f)
        val pitch = board.fitAspect(8f / 10f)
        assertEquals(pitch.width / 8f, pitch.height / 10f, 0.01f)
        assertTrue(pitch.width <= board.width + 0.01f && pitch.height <= board.height + 0.01f)
        assertTrue(pitch.left >= board.left && pitch.top >= board.top)
    }

    @Test
    fun fitAspectCentresThePitchOnAWideView() {
        val wide = Area(0f, 0f, 2000f, 600f)
        val pitch = wide.fitAspect(8f / 10f)
        assertEquals(480f, pitch.width, 0.01f)
        assertEquals(600f, pitch.height, 0.01f)
        assertEquals(760f, pitch.left, 0.01f)
    }

    @Test
    fun isCloseToAllowsTwoPixelsOfDriftAndRefusesMore() {
        val board = Area(0f, 0f, 1080f, 1432f)
        assertTrue(board.isCloseTo(Area(0f, 0f, 1079f, 1430f)))
        assertTrue(!board.isCloseTo(Area(0f, 0f, 1080f, 1400f)))
        assertTrue(!board.isCloseTo(Area(0f, 0f, 1080f, 1470f)))
    }
}
