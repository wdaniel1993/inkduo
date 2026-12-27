package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.DialogInterface
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog

/** Squiggle: Redo in the first turn, Undo/Redo/Eraser while adding, the name dialog's Skip. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SquiggleToolsTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()
    private val pen get() = PenSession.last!!

    @Before
    fun setUp() {
        Store(app).clearGallery()
        Store(app).clearSession("squiggle")
    }

    @Test
    fun squiggleFirstTurnWalksUndoAndRedo() {
        val c = open()
        try {
            val activity = c.get()
            val board = board(activity)
            assertFalse("Undo starts disabled", button(activity, "Undo")!!.isEnabled)
            assertFalse("Redo starts disabled", button(activity, "Redo")!!.isEnabled)
            assertFalse("no eraser in the squiggle turn", hasButton(activity, "Eraser"))
            line(board, board.width * 0.15f, board.height * 0.4f, board.width * 0.65f, board.height * 0.45f)
            frame(activity)
            assertEquals("the squiggle is drawn", 1, board.strokeCount)
            assertTrue("Undo enabled", button(activity, "Undo")!!.isEnabled)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo takes the line back", 0, board.strokeCount)
            assertTrue("Redo enabled", button(activity, "Redo")!!.isEnabled)
            button(activity, "Redo")!!.performClick()
            frame(activity)
            assertEquals("Redo brings the line back", 1, board.strokeCount)
            assertFalse("Redo is spent", button(activity, "Redo")!!.isEnabled)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun squiggleAddPhaseUndoesRedoesAndErasesTheAdditions() {
        val c = open()
        try {
            val activity = c.get()
            val board = board(activity)
            line(board, board.width * 0.15f, board.height * 0.4f, board.width * 0.65f, board.height * 0.45f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            assertNotNull("eraser in the add phase", button(activity, "Eraser"))
            // Two additions.
            line(board, board.width * 0.2f, board.height * 0.2f, board.width * 0.35f, board.height * 0.25f)
            frame(activity)
            line(board, board.width * 0.2f, board.height * 0.6f, board.width * 0.35f, board.height * 0.65f)
            frame(activity)
            assertEquals("squiggle plus two additions", 3, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("Undo takes the last addition", 2, board.strokeCount)
            button(activity, "Redo")!!.performClick()
            frame(activity)
            assertEquals("Redo brings it back", 3, board.strokeCount)
            // Eraser: hides the live ink; one swipe over both additions takes both.
            val eraser = button(activity, "Eraser")!!
            eraser.performClick()
            frame(activity)
            assertTrue("the eraser is on (black pill)", Ui.isOn(eraser))
            assertEquals("the label stays Eraser", "Eraser", eraser.text.toString())
            assertFalse("live ink hidden while erasing", pen.inkVisible)
            line(board, board.width * 0.3f, board.height * 0.15f, board.width * 0.25f, board.height * 0.7f)
            frame(activity)
            assertEquals("both additions gone, the squiggle stays", 1, board.strokeCount)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("one Undo brings both additions back", 3, board.strokeCount)
            eraser.performClick()
            frame(activity)
            assertEquals("Eraser", eraser.text.toString())
            assertTrue("live ink visible again", pen.inkVisible)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun squiggleNameDialogIsPreFilledAndOffersSkip() {
        val c = open()
        try {
            val activity = c.get()
            val board = board(activity)
            line(board, board.width * 0.15f, board.height * 0.4f, board.width * 0.65f, board.height * 0.45f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            line(board, board.width * 0.2f, board.height * 0.2f, board.width * 0.35f, board.height * 0.25f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            val dialog = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the title dialog opens", dialog)
            val input = findEditText(dialog!!.window!!.decorView)
            assertNotNull("it has a text field", input)
            assertTrue("the suggested title is pre-filled", input!!.text.toString().isNotBlank())
            val skip = dialog.getButton(DialogInterface.BUTTON_NEUTRAL)
            assertNotNull("Skip is offered", skip)
            assertTrue("pen off while naming", pen.paused)
            skip.performClick()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            val gallery = Store(app).loadGallery()
            assertEquals("Skip finishes the picture without typing", 1, gallery.size)
            assertEquals("with the suggested title", input.text.toString(), gallery[0].title)
            c.pause().stop()
        } finally {
            runCatching { c.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun squiggleAdditionsStayEditableAfterReopening() {
        val first = open()
        try {
            val activity = first.get()
            val board = board(activity)
            line(board, board.width * 0.15f, board.height * 0.4f, board.width * 0.65f, board.height * 0.45f)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            button(activity, "I'm ready")!!.performClick()
            frame(activity)
            line(board, board.width * 0.2f, board.height * 0.2f, board.width * 0.35f, board.height * 0.25f)
            frame(activity)
            first.pause().stop().destroy()
        } finally {
            shadowOf(Looper.getMainLooper()).idle()
        }
        val second = open()
        try {
            val activity = second.get()
            val board = board(activity)
            assertEquals("squiggle and one addition are back", 2, board.strokeCount)
            assertTrue("Undo works on the restored additions", button(activity, "Undo")!!.isEnabled)
            button(activity, "Undo")!!.performClick()
            frame(activity)
            assertEquals("the restored addition can be undone", 1, board.strokeCount)
            second.pause().stop()
        } finally {
            runCatching { second.destroy() }
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    // ---------- helpers ----------

    private fun open(): ActivityController<SquiggleActivity> {
        val c = Robolectric.buildActivity(SquiggleActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c.get())
        return c
    }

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

    private fun board(activity: Activity): InkBoardView {
        fun walk(v: View): InkBoardView? {
            if (v is InkBoardView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)!!
    }

    private fun button(activity: Activity, text: String): Button? {
        if (text.startsWith("Eraser")) {
            fun walk(v: View): Button? {
                if (v is Button && v.text.toString().startsWith("Eraser")) return v
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
                return null
            }
            return walk(activity.window.decorView)
        }
        fun walk(v: View): Button? {
            if (v is Button && (v.text.toString() == text || v.contentDescription?.toString() == text)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun hasButton(activity: Activity, text: String): Boolean = button(activity, text)?.visibility == View.VISIBLE

    private fun findEditText(view: View): EditText? {
        if (view is EditText) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findEditText(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun line(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
