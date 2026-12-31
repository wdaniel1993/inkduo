package io.github.wdaniel1993.inkduo.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import io.github.wdaniel1993.inkduo.games.racetrack.PadOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h800dp-480dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RacetrackPadArrowTest {

    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun arrowScaleFitsBothWidthAndHeightAndCapsAtTwentyEightDpPerDot() {
        val d = 1f
        // Button 100 x 100 dp: frame ink (5.5 + 1) and 10 dp clear and 3 dp dot ink leave 30.5 dp each side.
        assertEquals("cap 28 dp when everything fits", 28f, PadMoveButton.arrowScale(100f, 100f, d, 1f, 1f, 28f), 0.01f)
        assertEquals("x extent shrinks together", 2f * 30.5f / 4f, PadMoveButton.arrowScale(100f, 100f, d, 4f, 1f, 28f), 0.01f)
        assertEquals("y extent shrinks together", 2f * 30.5f / 4f, PadMoveButton.arrowScale(100f, 100f, d, 1f, 4f, 28f), 0.01f)
        assertEquals("the tighter axis wins", 2f * 30.5f / 5f, PadMoveButton.arrowScale(100f, 100f, d, 2f, 5f, 28f), 0.01f)
        assertEquals("a short wide button is limited by its height", 2f * 10.5f / 2f, PadMoveButton.arrowScale(200f, 60f, d, 1f, 2f, 28f), 0.01f)
    }

    @Test
    fun theDrawnArrowIsCentredAndKeepsTenDpClearOfTheFrame() {
        val d = app.resources.displayMetrics.density
        val size = Design.dp(app, 88).toFloat()
        val b = PadMoveButton(app).apply {
            option = PadOption(side = 1, up = 0, vx = 4, vy = 0, move = null)
            cellScale = 28f * d
            maxDx = 4f
            maxDy = 1f
            isEnabled = true
        }
        b.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(size.toInt(), android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(size.toInt(), android.view.View.MeasureSpec.EXACTLY),
        )
        b.layout(0, 0, size.toInt(), size.toInt())
        val bmp = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
        b.draw(Canvas(bmp))
        var minX = Int.MAX_VALUE; var maxX = -1; var minY = Int.MAX_VALUE; var maxY = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) {
            if (Color.alpha(bmp.getPixel(x, y)) > 0 && Color.red(bmp.getPixel(x, y)) < 128) {
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
            }
        }
        assertTrue("the arrow drew ink", maxX > minX && maxY > minY)
        // The frame is the only ink near the edges; the arrow and tail lie clear of it.
        val frame = 5.5f * d + d
        val clear = frame + 10f * d
        val ends = b.arrowEnds(size, size)
        assertTrue("clear of the frame left: ${ends[0] / d} dp", ends[0] >= clear - 0.5f)
        assertTrue("clear of the frame right: ${(size - ends[2]) / d} dp", size - ends[2] >= clear - 0.5f)
        assertEquals("centred as a whole", size / 2f, (ends[0] + ends[2]) / 2f, 0.01f)
        assertEquals("centred as a whole", size / 2f, (ends[1] + ends[3]) / 2f, 0.01f)
        assertEquals("the 4-dot arrow is the 4-dot vector", 4f * PadMoveButton.arrowScale(size, size, d, 4f, 1f, 28f * d), ends[2] - ends[0], 0.01f)
    }
}
