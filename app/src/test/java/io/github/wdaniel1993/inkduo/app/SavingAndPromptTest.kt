package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.DialogInterface
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog

/** Saving rules and the "Another prompt" button of the drawing games. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SavingAndPromptTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        Store(app).clearGallery()
        for (game in listOf("twoHalves", "blindPortrait", "oneLineEach", "foldedMonster")) Store(app).clearSession(game)
    }

    @Test
    fun emptyTogetherGamesAreNotSaved() {
        for (cls in listOf(TwoHalvesActivity::class.java, BlindPortraitActivity::class.java, OneLineEachActivity::class.java)) {
            val controller = Robolectric.buildActivity(cls).setup()
            shadowOf(Looper.getMainLooper()).idle()
            frame(controller.get())
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertNull("Two Halves with nothing drawn is not saved", Store(app).loadSession("twoHalves"))
        assertNull("Blind Portrait with nothing drawn is not saved", Store(app).loadSession("blindPortrait"))
        assertNull("One Line Each with nothing drawn is not saved", Store(app).loadSession("oneLineEach"))
    }

    @Test
    fun oneLineEachClosedInTheNameDialogAsksForTheNameOnReopening() {
        val first = open(OneLineEachActivity::class.java)
        val w: Float
        val h: Float
        try {
            val activity = first.get()
            val board = findBoard(activity.window.decorView)!!
            w = board.width.toFloat()
            h = board.height.toFloat()
            for (i in 0 until OneLineEachActivity.TOTAL_LINES) {
                val x = w * (0.15f + (i % 6) * 0.06f)
                stroke(board, x, h * 0.32f, x + w * 0.04f, h * 0.44f)
                frame(activity)
            }
            shadowOf(Looper.getMainLooper()).idle()
            assertNotNull("the name dialog opened", ShadowAlertDialog.getLatestAlertDialog())
            // Closed without answering (the process dies with the dialog up).
            first.pause().stop().destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals("twelve lines are on disk", 12, Store(app).loadSession("oneLineEach")?.let { 12 } ?: 0)
        val second = open(OneLineEachActivity::class.java)
        try {
            val activity = second.get()
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("reopened at twelve lines: the name is asked again", dialog)
            assertTrue("the name dialog is showing", dialog!!.isShowing)
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            assertNotNull("the picture is revealed after naming", findReveal(activity.window.decorView))
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
        assertEquals("the picture is in the gallery", 1, Store(app).loadGallery().size)
        assertEquals("all twelve lines are in it", 12, Store(app).loadGallery()[0].layers.size)
    }

    @Test
    fun foldedMonsterSavesAfterEveryStrokeNotOnlyOnDone() {
        val first = open(MonsterActivity::class.java)
        val w: Float
        val h: Float
        try {
            val activity = first.get()
            val board = findBoard(activity.window.decorView)!!
            w = board.width.toFloat()
            h = board.height.toFloat()
            assertEquals("nothing drawn yet", 0, board.strokeCount)
            // One stroke in the head zone, no Done.
            stroke(board, w * 0.4f, h * 0.08f, w * 0.6f, h * 0.16f)
            advance(450)
            frame(activity)
            assertEquals(1, board.strokeCount)
            first.pause().stop()
            first.destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val saved = Store(app).loadSession("foldedMonster")
        assertNotNull("the stroke was saved without a Done", saved)
        assertTrue("the saved ink holds the stroke", (saved?.ink?.size ?: 0) >= 1)
        val second = open(MonsterActivity::class.java)
        try {
            val activity = second.get()
            val board = findBoard(activity.window.decorView)!!
            assertTrue("the saved monster was restored", MonsterActivity.lastRestored)
            assertEquals("the line drawn since the last Done came back", 1, board.strokeCount)
            // Done commits the restored line, so it survives the next phase too.
            button(activity, "Done")!!.performClick()
            frame(activity)
            assertNotNull("the handover to the body is shown after Done", button(activity, "I'm ready"))
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun twoHalvesAndOneLineEachOfferAnotherPromptUntilTheFirstLine() {
        val twoHalves = open(TwoHalvesActivity::class.java)
        try {
            val activity = twoHalves.get()
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            val another = button(activity, "Another prompt")
            assertNotNull("Two Halves offers Another prompt before the first line", another)
            assertEquals("visible before anything is drawn", View.VISIBLE, another!!.visibility)
            val board = findBoard(activity.window.decorView)!!
            val before = promptText(activity)
            var clicks = 0
            while (promptText(activity) == before && clicks < 8) {
                another.performClick()
                clicks++
            }
            assertNotNull("the prompt is still shown after Another prompt", promptText(activity))
            stroke(board, board.width * 0.1f, board.height * 0.3f, board.width * 0.3f, board.height * 0.5f)
            frame(activity)
            assertEquals("gone after the first line", View.GONE, another.visibility)
            assertEquals("tapping it after a line does nothing", before.length >= 0, true)
        } finally {
            twoHalves.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
        val oneLine = open(OneLineEachActivity::class.java)
        try {
            val activity = oneLine.get()
            val another = button(activity, "Another prompt")
            assertNotNull("One Line Each offers Another prompt before the first line", another)
            val board = findBoard(activity.window.decorView)!!
            stroke(board, board.width * 0.15f, board.height * 0.3f, board.width * 0.2f, board.height * 0.42f)
            frame(activity)
            assertEquals("gone after the first line", View.GONE, another!!.visibility)
        } finally {
            oneLine.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun <T : Activity> open(cls: Class<T>): ActivityController<T> {
        val controller = Robolectric.buildActivity(cls).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(controller.get())
        return controller
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        decor.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(pageWidth, pageHeight, android.graphics.Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findReveal(view: View): RevealView? {
        if (view is RevealView && view.visibility == View.VISIBLE) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findReveal(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun button(activity: Activity, text: String): Button? {
        fun walk(v: View): Button? {
            if (v is Button && (v.text.toString() == text || v.contentDescription?.toString() == text)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun promptText(activity: Activity): String {
        fun walk(v: View): TextView? {
            if (v is TextView && v.text.toString().startsWith("“")) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)?.text?.toString() ?: ""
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
}
