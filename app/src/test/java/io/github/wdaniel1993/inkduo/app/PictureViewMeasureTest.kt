package io.github.wdaniel1993.inkduo.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * PictureView in [PictureView.fillWidth] mode (a Growing Map on the picture page and the reveal):
 * the measure contract (spec modes, padding), the padded draw box, a layout request when the
 * picture is set after attach, and the PNG size of a very tall map.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w600dp-h900dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PictureViewMeasureTest {

    private val app get() = RuntimeEnvironment.getApplication()

    private fun picture(w: Float = 1000f, h: Float = 1500f) = GalleryPicture(
        id = 1L, game = "growingMap", title = "Map", createdAt = 1L,
        width = w, height = h,
        layers = listOf(DrawnStroke(InkStyle.SOLID, Stroke(listOf(InkPoint(100f, 100f, 1f), InkPoint(200f, 200f, 1f))))),
    )

    private fun measure(view: View, w: Int, h: Int) {
        view.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.UNSPECIFIED))
    }

    @Test
    fun measuresAtThePagesWidthAndThePicturesOwnShape() {
        val view = PictureView(app).apply {
            fillWidth = true
            picture = picture()
        }
        measure(view, 800, 0)
        assertEquals(800, view.measuredWidth)
        assertEquals(1200, view.measuredHeight)
    }

    @Test
    fun anUnspecifiedWidthFallsBackToTheViewsMinimumInsteadOfZero() {
        val view = PictureView(app).apply {
            minimumWidth = 300
            fillWidth = true
            picture = picture()
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        assertEquals(300, view.measuredWidth)
        assertEquals(450, view.measuredHeight)
    }

    @Test
    fun anUnspecifiedWidthKeepsRoomForPadding() {
        val view = PictureView(app).apply {
            minimumWidth = 300
            setPadding(40, 0, 20, 0)
            fillWidth = true
            picture = picture()
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        assertEquals("the minimum is the content width, padding comes on top", 360, view.measuredWidth)
        assertEquals("content is 300 wide, 1.5 times as tall", 450, view.measuredHeight)
    }

    @Test
    fun aHeightLimitIsHonoured() {
        val view = PictureView(app).apply {
            fillWidth = true
            picture = picture()
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.AT_MOST),
        )
        assertEquals("an AT_MOST height clamps the picture", 500, view.measuredHeight)
        view.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.EXACTLY),
        )
        assertEquals(500, view.measuredHeight)
    }

    @Test
    fun aHeightCappedViewLetterboxesInsteadOfSquashingThePicture() {
        val view = PictureView(app).apply {
            fillWidth = true
            picture = picture()
        }
        view.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(500, View.MeasureSpec.AT_MOST),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        // 1000 x 1500 fitted into 800 x 500: 333 px wide, centred between x = 233 and x = 566.
        var darkAtEdges = 0
        var darkInMiddle = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            if (android.graphics.Color.red(bitmap.getPixel(x, y)) >= 100) continue
            if (x < 180 || x > 620) darkAtEdges++ else darkInMiddle++
        }
        assertEquals("nothing is stretched into the side strips", 0, darkAtEdges)
        assertTrue("the picture is drawn in the centred box: $darkInMiddle", darkInMiddle > 20)
    }

    @Test
    fun paddingStaysFreeOfInkAndOutOfTheMeasuredHeight() {
        val view = PictureView(app).apply {
            setPadding(40, 60, 40, 20)
            fillWidth = true
            picture = picture()
        }
        measure(view, 800, 0)
        assertEquals("width keeps the page width", 800, view.measuredWidth)
        // ceil((800 - 80) * 1.5) + 60 + 20
        assertEquals(1080 + 80, view.measuredHeight)
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        var darkInTopPad = 0
        var darkInLeftPad = 0
        var darkInside = 0
        for (y in 0 until bitmap.height) for (x in 0 until bitmap.width) {
            if (android.graphics.Color.red(bitmap.getPixel(x, y)) >= 100) continue
            if (y < 60) darkInTopPad++
            if (x < 40) darkInLeftPad++
            if (x in 40 until 760 && y in 60 until bitmap.height - 20) darkInside++
        }
        assertEquals("no ink in the top padding", 0, darkInTopPad)
        assertEquals("no ink in the left padding", 0, darkInLeftPad)
        assertTrue("the picture is drawn inside the padded box: $darkInside", darkInside > 20)
    }

    @Test
    fun settingThePictureOrFillWidthAfterAttachAsksForALayout() {
        val view = PictureView(app)
        measure(view, 800, 0)
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        assertFalse("laid out", view.isLayoutRequested)
        view.picture = picture()
        assertTrue("setting the picture asks for a layout", view.isLayoutRequested)
        measure(view, 800, 0)
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        assertFalse(view.isLayoutRequested)
        view.fillWidth = true
        assertTrue("turning on fillWidth asks for a layout", view.isLayoutRequested)
    }

    @Test
    fun aVeryTallMapNarrowsItsPngInsteadOfSquashingIt() {
        val tall = picture(1200f, 7000f)
        val (w, h) = PngExport.pngSize(tall)
        assertEquals("the height cap holds", 6000, h)
        assertTrue("the width narrows rather than the picture squashing: $w x $h", w < 1400)
        val pictureRatio = tall.width / tall.height
        assertTrue("the PNG keeps the picture's shape", abs(w.toFloat() / h - pictureRatio) < 0.001f)
        val normal = PngExport.pngSize(picture(1200f, 1800f))
        assertEquals(1400 to 2100, normal)
    }
}
