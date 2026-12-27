package io.github.wdaniel1993.inkduo.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A saved picture is really drawn on the Picture screen (it used to be an empty page). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PictureDrawTest {

    @Test
    fun aSavedPictureIsDrawnOnThePictureScreen() {
        val app = RuntimeEnvironment.getApplication()
        Store(app).clearGallery()
        val picture = GalleryPicture(
            id = 900L,
            game = "squiggle",
            title = "A drawn picture",
            createdAt = 1_000L,
            width = 600f,
            height = 600f,
            layers = listOf(
                DrawnStroke(
                    InkStyle.SOLID,
                    Stroke(listOf(InkPoint(100f, 100f, 1f), InkPoint(500f, 500f, 1f))),
                ),
                DrawnStroke(
                    InkStyle.DASHED,
                    Stroke(listOf(InkPoint(500f, 100f, 1f), InkPoint(100f, 500f, 1f))),
                ),
            ),
        )
        Store(app).addPicture(picture)
        val intent = android.content.Intent(app, PictureActivity::class.java).putExtra(PictureActivity.EXTRA_ID, 900L)
        val controller = Robolectric.buildActivity(PictureActivity::class.java, intent).setup()
        try {
            val activity = controller.get()
            val decor = activity.window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1440, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, 1080, 1440)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            val view = findPictureView(decor)
            assertTrue("the Picture screen holds a PictureView", view != null)
            assertTrue("the PictureView has a size", view!!.width > 100 && view.height > 100)
            val bitmap = Bitmap.createBitmap(1080, 1440, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bitmap))
            val off = IntArray(2)
            view.getLocationInWindow(off)
            var ink = 0
            for (y in off[1] until minOf(off[1] + view.height, 1440)) {
                for (x in off[0] until minOf(off[0] + view.width, 1080)) {
                    if ((bitmap.getPixel(x, y) and 0xFFFFFF) != 0xFFFFFF) ink++
                }
            }
            bitmap.recycle()
            assertEquals("the view holds the picture", 2, view.picture?.layers?.size)
            assertTrue("the picture is drawn inside its view: $ink ink pixels", ink > 500)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Store(app).clearGallery()
        }
    }

    private fun findPictureView(view: View): PictureView? {
        if (view is PictureView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findPictureView(view.getChildAt(i))?.let { return it }
        return null
    }
}
