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
        Store(app).clearSession(TwoHalvesActivity.GAME_ID)
        Store(app).clearSession(BlindPortraitActivity.GAME_ID)
        Store(app).clearSession(OneLineEachActivity.GAME_ID)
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
            // A stroke that STARTS in Fox's half may run over the seam: it is cut off at the seam.
            stroke(board, w * 0.45f, h * 0.4f, w * 0.7f, h * 0.6f)
            frame(activity)
            assertEquals("the crossing stroke is accepted and cut at the seam", 2, board.strokeCount)
            assertEquals("no refusal for a stroke that starts in the own half", "", statusText(activity))
            // A stroke that leaves the half and comes back becomes two pieces; Undo takes both.
            polyline(board, Pair(w * 0.45f, h * 0.7f), Pair(w * 0.7f, h * 0.78f), Pair(w * 0.4f, h * 0.85f))
            frame(activity)
            assertEquals("a stroke that returns is two pieces, cut at the crossing points", 4, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo removes all pieces of that one stroke", 2, board.strokeCount)
            polyline(board, Pair(w * 0.45f, h * 0.7f), Pair(w * 0.7f, h * 0.78f), Pair(w * 0.4f, h * 0.85f))
            frame(activity)
            assertEquals(4, board.strokeCount)
            // Done passes the tablet to Owl.
            button(activity, "Done")!!.performClick()
            assertNotNull("Owl gets the handover", button(activity, "I'm ready"))
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertNotNull("Owl sees only a strip of Fox's half", board.revealStrip)
            stroke(board, w * 0.7f, h * 0.3f, w * 0.5f, h * 0.5f)
            frame(activity)
            assertEquals("Owl's stroke starts in her half and is cut at the seam", 5, board.strokeCount)
            // A stroke that starts in Fox's half is Owl's wrong half.
            stroke(board, w * 0.2f, h * 0.6f, w * 0.4f, h * 0.7f)
            assertEquals("Draw in your half", statusText(activity))
            frame(activity)
            assertEquals("the wrong-half stroke never entered the board", 5, board.strokeCount)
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
        assertEquals("four Fox pieces and one Owl piece are in the picture", 5, gallery[0].layers.size)
        // The seam cut is real: Fox's pieces end at the crossing point, Owl's start there.
        val seam = gallery[0].width / 2f
        val layers = gallery[0].layers
        assertTrue("Fox's pieces are on the left half only", layers.take(4).all { l -> l.stroke.points.all { it.x <= seam + 0.5f } })
        assertTrue("the crossing stroke was cut at the seam", layers[1].stroke.points.last().x > seam - 1f)
        assertTrue("the returning stroke gave a second piece", layers[2].stroke.points.last().x > seam - 1f && layers[3].stroke.points.first().x > seam - 1f)
        assertTrue(
            "no piece runs along the seam",
            layers.all { l ->
                l.stroke.points.zipWithNext().none { (a, b) ->
                    Math.abs(a.x - seam) < 0.01f && Math.abs(b.x - seam) < 0.01f && Math.abs(a.y - b.y) > 1f
                }
            },
        )
        assertTrue("Owl's piece is on the right half only", layers[4].stroke.points.all { it.x >= seam - 0.5f })
        assertEquals("Fox's strokes are solid", io.github.wdaniel1993.inkduo.core.game.InkStyle.SOLID, layers[0].style)
        assertEquals("Owl's stroke is solid too", io.github.wdaniel1993.inkduo.core.game.InkStyle.SOLID, layers[4].style)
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
            assertTrue("the live ink flag is off while drawing blind", board.hideInk)
            assertTrue("the raw surface was told to hide ink", !activity.inkVisibleNow())
            // Sleep and wake in the middle of drawing: the raw ink must stay hidden.
            controller.pause().stop()
            controller.start().resume()
            frame(activity)
            assertEquals("no ink after wake", 0, board.strokeCount)
            assertTrue("the raw surface is still told to hide ink after wake", !activity.inkVisibleNow())
            button(activity, "Done")!!.performClick()
            assertNotNull("Owl gets the handover", button(activity, "I'm ready"))
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            stroke(board, w * 0.3f, h * 0.7f, w * 0.8f, h * 0.4f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("the reveal page shows", findReveal(activity.window.decorView))
            assertTrue("ink is visible again after the reveal", activity.inkVisibleNow())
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
            // Nothing reaches the board behind the dialog.
            stroke(board, w * 0.6f, h * 0.6f, w * 0.7f, h * 0.7f)
            frame(activity)
            assertEquals("no thirteenth line behind the dialog", 12, board.strokeCount)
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

    @Test
    fun twoHalvesHalfFinishedPictureSurvivesClosingTheApp() {
        val first = open(TwoHalvesActivity::class.java)
        val w: Float
        val h: Float
        try {
            val activity = first.get()
            val board = findBoard(activity.window.decorView)!!
            w = board.width.toFloat()
            h = board.height.toFloat()
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            stroke(board, w * 0.1f, h * 0.3f, w * 0.3f, h * 0.5f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            first.pause().stop()
            first.destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals("nothing is in the gallery yet", 0, Store(app).loadGallery().size)
        val second = open(TwoHalvesActivity::class.java)
        try {
            val activity = second.get()
            val board = findBoard(activity.window.decorView)!!
            assertNotNull("reopened in the middle: Owl's handover is back", button(activity, "I'm ready"))
            assertEquals("Fox's stroke came back", 1, board.strokeCount)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            stroke(board, w * 0.7f, h * 0.3f, w * 0.9f, h * 0.5f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("the reveal page shows", findReveal(activity.window.decorView))
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val gallery = Store(app).loadGallery()
        assertEquals("both halves are in the saved picture", 2, gallery.single().layers.size)
    }

    @Test
    fun oneLineEachHalfFinishedPictureSurvivesClosingTheApp() {
        val first = open(OneLineEachActivity::class.java)
        val w: Float
        val h: Float
        try {
            val activity = first.get()
            val board = findBoard(activity.window.decorView)!!
            w = board.width.toFloat()
            h = board.height.toFloat()
            for (i in 0 until 3) {
                stroke(board, w * (0.15f + i * 0.06f), h * 0.32f, w * (0.2f + i * 0.06f), h * 0.44f)
                frame(activity)
            }
            assertEquals(3, board.strokeCount)
            first.pause().stop()
            first.destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val second = open(OneLineEachActivity::class.java)
        try {
            val activity = second.get()
            val board = findBoard(activity.window.decorView)!!
            assertEquals("the three lines came back", 3, board.strokeCount)
            assertEquals("the next line is line 4", "Line 4 of 12", statusText(activity))
            assertEquals("Owl's turn after three lines", 1, cardViews(activity).first { it.active }.player)
            // Finish the picture: nine more lines, then name it.
            for (i in board.strokeCount until OneLineEachActivity.TOTAL_LINES) {
                val x = w * (0.15f + (i % 6) * 0.06f)
                stroke(board, x, h * 0.32f, x + w * 0.04f, h * 0.44f)
                frame(activity)
            }
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the name dialog opens after the twelfth line", dialog)
            dialog!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals("all twelve lines are saved", 12, Store(app).loadGallery().single().layers.size)
    }

    @Test
    fun blindPortraitHalfFinishedPictureSurvivesClosingTheApp() {
        val first = open(BlindPortraitActivity::class.java)
        val w: Float
        val h: Float
        try {
            val activity = first.get()
            val board = findBoard(activity.window.decorView)!!
            w = board.width.toFloat()
            h = board.height.toFloat()
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            stroke(board, w * 0.2f, h * 0.2f, w * 0.6f, h * 0.5f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            first.pause().stop()
            first.destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val second = open(BlindPortraitActivity::class.java)
        try {
            val activity = second.get()
            val board = findBoard(activity.window.decorView)!!
            assertNotNull("reopened: Owl's handover is back", button(activity, "I'm ready"))
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertTrue("blind after restore too", board.hideInk && !activity.inkVisibleNow())
            stroke(board, w * 0.3f, h * 0.7f, w * 0.8f, h * 0.4f)
            frame(activity)
            assertEquals("still nothing visible", 0, board.strokeCount)
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("the reveal page shows", findReveal(activity.window.decorView))
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        val picture = Store(app).loadGallery().single()
        assertEquals("Fox's saved portrait and Owl's are both in the picture", 2, picture.layers.size)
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
            if (v is Button && (v.text.toString() == label || v.contentDescription?.toString() == label)) return v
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

    /** One pen-down..pen-up polyline through [pts]. */
    private fun polyline(board: InkBoardView, vararg pts: Pair<Float, Float>) {
        var time = 1000L
        val down = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        for (i in 1 until pts.size) {
            time += 10
            val move = MotionEvent.obtain(1000L, time, MotionEvent.ACTION_MOVE, pts[i].first, pts[i].second, 0)
            board.dispatchTouchEvent(move)
            move.recycle()
        }
        time += 10
        val up = MotionEvent.obtain(1000L, time, MotionEvent.ACTION_UP, pts.last().first, pts.last().second, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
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
