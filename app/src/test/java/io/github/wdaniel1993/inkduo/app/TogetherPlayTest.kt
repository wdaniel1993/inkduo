package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.DialogInterface
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

/** The three Together games driven through their real screens: handover, drawing, reveal, gallery. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class TogetherPlayTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearGallery()
    }

    @Test
    fun twoHalvesDrawsBothHalvesKeepsThemApartAndSavesThePicture() {
        val controller = open(TwoHalvesActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            assertEquals("handover first: nothing drawn yet", 0, board.strokeCount)
            assertNotNull("the handover offers I'm ready", button(activity, "I'm ready"))
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            // Fox draws in the left half.
            stroke(board, w * 0.1f, h * 0.3f, w * 0.3f, h * 0.5f)
            frame(activity)
            assertEquals("Fox's stroke is kept", 1, board.strokeCount)
            // A stroke across the seam is refused: it belongs to neither half.
            stroke(board, w * 0.45f, h * 0.4f, w * 0.55f, h * 0.6f)
            assertEquals("Draw in your half", statusText(activity))
            frame(activity)
            assertEquals("the cross-seam stroke never entered the board", 1, board.strokeCount)
            // Done passes the tablet to Owl.
            button(activity, "Done")!!.performClick()
            assertNotNull("Owl gets the handover", button(activity, "I'm ready"))
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertNotNull("Owl sees only a strip of Fox's half", board.revealStrip)
            stroke(board, w * 0.7f, h * 0.3f, w * 0.9f, h * 0.5f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("the reveal page shows", findReveal(activity.window.decorView))
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val gallery = Store(app).loadGallery()
        assertEquals("the picture is in the gallery", 1, gallery.size)
        assertEquals("twoHalves", gallery[0].game)
        assertEquals("both halves are in the picture", 2, gallery[0].layers.size)
    }

    @Test
    fun blindPortraitKeepsTheInkHiddenAndRevealsBothDrawings() {
        val controller = open(BlindPortraitActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertTrue("blind: the page hides committed ink", board.hideInk)
            stroke(board, w * 0.2f, h * 0.2f, w * 0.6f, h * 0.5f)
            frame(activity)
            assertEquals("nothing of Fox's drawing shows on the board", 0, board.strokeCount)
            assertEquals("nor any live ink: the board region is blank", 0, darkPixelsIn(activity, board))
            button(activity, "Done")!!.performClick()
            assertNotNull("Owl gets the handover", button(activity, "I'm ready"))
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            stroke(board, w * 0.3f, h * 0.7f, w * 0.8f, h * 0.4f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("the reveal page shows", findReveal(activity.window.decorView))
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val gallery = Store(app).loadGallery()
        assertEquals(1, gallery.size)
        assertEquals("blindPortrait", gallery[0].game)
        assertEquals("both portraits are in the picture", 2, gallery[0].layers.size)
        // Owl's drawing sits in the right half of the combined picture.
        val owlX = gallery[0].layers[1].stroke.points.first().x
        assertTrue("the second portrait is on the right", owlX >= gallery[0].width / 2f)
    }

    @Test
    fun oneLineEachDrawsTwelveLinesInTurnWithoutHandoversAndUndo() {
        val controller = open(OneLineEachActivity::class.java)
        try {
            val activity = controller.get()
            val board = findBoard(activity.window.decorView)!!
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            assertTrue("nothing is secret: no handover page at the start", button(activity, "I'm ready") == null)
            assertEquals("Line 1 of 12", statusText(activity))
            stroke(board, w * 0.15f, h * 0.3f, w * 0.2f, h * 0.42f)
            frame(activity)
            assertEquals(1, board.strokeCount)
            assertEquals("Line 2 of 12", statusText(activity))
            assertEquals("the active card is Owl now", 1, cardViews(activity).first { it.active }.player)
            stroke(board, w * 0.25f, h * 0.3f, w * 0.3f, h * 0.42f)
            frame(activity)
            assertEquals(2, board.strokeCount)
            // Undo takes back the last line and gives the turn back to Owl.
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals(1, board.strokeCount)
            assertEquals("Line 2 of 12", statusText(activity))
            assertEquals(1, cardViews(activity).first { it.active }.player)
            // Finish the twelve lines; no handover pages in between.
            for (i in board.strokeCount until OneLineEachActivity.TOTAL_LINES) {
                assertTrue("no handover between lines", button(activity, "Done") == null)
                val x = w * (0.15f + (i % 6) * 0.06f)
                stroke(board, x, h * 0.32f, x + w * 0.04f, h * 0.44f)
                frame(activity)
            }
            assertEquals("twelve lines are kept", 12, board.strokeCount)
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("after twelve lines the picture is named", dialog)
            dialog!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            assertNotNull("the reveal page shows", findReveal(activity.window.decorView))
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val gallery = Store(app).loadGallery()
        assertEquals(1, gallery.size)
        assertEquals("oneLineEach", gallery[0].game)
        assertEquals("all twelve lines are in the picture", 12, gallery[0].layers.size)
        assertTrue("the picture has a title", gallery[0].title.isNotBlank())
    }

    // ---------- helpers ----------

    private fun <T : Activity> open(cls: Class<T>): ActivityController<T> {
        val controller = Robolectric.buildActivity(cls).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(controller.get())
        return controller
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        repeat(2) {
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, pageWidth, pageHeight)
            shadowOf(Looper.getMainLooper()).idle()
        }
        decor.draw(Canvas(Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun cardViews(activity: Activity): List<PlayerCardView> {
        val out = ArrayList<PlayerCardView>()
        fun walk(v: View) {
            if (v is PlayerCardView) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    /** Dark pixels inside the board's rectangle of the drawn frame (the underlay of a blank page is 0). */
    private fun darkPixelsIn(activity: Activity, board: InkBoardView): Int {
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        val loc = IntArray(2)
        board.getLocationInWindow(loc)
        var dark = 0
        for (y in loc[1] until minOf(loc[1] + board.height, pageHeight)) {
            for (x in loc[0] until minOf(loc[0] + board.width, pageWidth)) {
                if (bitmap.getPixel(x, y) and 0xFFFFFF != 0xFFFFFF) dark++
            }
        }
        bitmap.recycle()
        return dark
    }

    private fun findReveal(view: View): RevealView? {
        if (view is RevealView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findReveal(view.getChildAt(i))?.let { return it }
        return null
    }

    /** A button with [label] that is actually shown (its whole parent chain is visible). */
    private fun button(activity: Activity, label: String): Button? {
        fun visible(v: View): Boolean {
            var cur: View? = v
            while (cur != null) {
                if (cur.visibility != View.VISIBLE) return false
                cur = cur.parent as? View
            }
            return true
        }
        fun walk(v: View): Button? {
            if (!visible(v)) return null
            if (v is Button && v.text.toString() == label) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun statusText(activity: Activity): String {
        fun walk(v: View): View? {
            if (v.tag == BoardGameActivity.STATUS_TAG) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return (walk(activity.window.decorView) as? TextView)?.text?.toString() ?: ""
    }

    private fun stroke(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Suppress("unused")
    private fun assertNotShown(activity: Activity, label: String) = assertFalse(button(activity, label) != null)
}
