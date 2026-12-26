package io.github.wdaniel1993.inkduo.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.MotionEvent
import android.view.View
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.StrokeListener
import io.github.wdaniel1993.inkduo.core.ink.basic.BasicInkSurface
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A blind page (Blind Portrait) shows no ink at all — not even the live stroke while the pen is down. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BlindInkTest {

    @Test
    fun aBlindBoardDrawsNoLiveInkEvenWhileThePenIsDown() {
        val view = InkBoardView(RuntimeEnvironment.getApplication())
        view.hideInk = true
        val fallback = BasicInkSurface(view)
        view.fallback = fallback
        fallback.open(Rect(0, 0, 400, 400), emptyList(), object : StrokeListener {
            override fun onStroke(stroke: Stroke) = Unit
        })
        fallback.setInputEnabled(true)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 400, 400)
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, 50f, 50f, 0)
        view.onTouchEvent(down)
        down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, 300f, 300f, 0)
        view.onTouchEvent(move)
        move.recycle()
        val bitmap = Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        var ink = 0
        for (y in 0 until 400) for (x in 0 until 400) {
            if ((bitmap.getPixel(x, y) and 0xFFFFFF) != 0xFFFFFF) ink++
        }
        bitmap.recycle()
        assertEquals("the page is white: not one live ink pixel", 0, ink)
    }
}
