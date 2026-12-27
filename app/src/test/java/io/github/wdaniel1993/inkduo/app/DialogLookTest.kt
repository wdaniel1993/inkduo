package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog

/**
 * The dialog look (Design.styleDialog / GameDialogs): every dialog opens as a rounded paper
 * card with the ink border, Outfit texts (34 sp bold title, 27 sp message, 28 sp buttons, 88 dp
 * buttons) and 32 sp Outfit menu rows, 104 dp high — from the real game dialogs, not a copy.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialogLookTest {

    private val pageWidth: Int get() = app.resources.displayMetrics.widthPixels
    private val pageHeight: Int get() = app.resources.displayMetrics.heightPixels
    private val app get() = RuntimeEnvironment.getApplication()

    @Before
    fun clean() {
        Store(app).clearGallery()
        for (game in listOf("twoHalves", "squiggle", "foldedMonster", "oneLineEach")) Store(app).clearSession(game)
    }

    @Test
    fun theHeaderMenuRowsAreOutfit32At104DpAndPickable() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            button(activity, "≡")!!.performClick()
            idle()
            val menu = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the header menu opens", menu)
            val list = menu!!.listView
            val adapter = list.adapter
            val labels = (0 until adapter.count).map { i ->
                val row = adapter.getView(i, null, list) as TextView
                row.text.toString()
            }
            assertEquals("the menu has Restart, Rules and Back to games", listOf("Restart", "Rules", "Back to games"), labels)
            for (i in 0 until adapter.count) {
                val row = adapter.getView(i, null, list) as TextView
                assertEquals("row $i is 32 sp", 32f, spOf(activity, row), 0.01f)
                assertEquals("row $i has Outfit 600 weight", expectedWeight(activity, 600), row.typeface.weight)
                assertEquals("row $i is ink", Design.INK, row.currentTextColor)
                assertEquals("row $i is 104 dp high", Design.dp(activity, 104), row.minHeight)
                assertTrue("row $i is vertically centred", row.gravity and android.view.Gravity.CENTER_VERTICAL == android.view.Gravity.CENTER_VERTICAL)
                assertEquals("row $i has the 24 dp side padding", Design.dp(activity, 24), row.paddingLeft)
            }
            menu.cancel()
            idle()
            frame(activity)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            idle()
        }
    }

    @Test
    fun theRestartConfirmIsACardWithOutfitMessageAndDp88Buttons() {
        val controller = Robolectric.buildActivity(TwoHalvesActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            ready(activity)
            val board = board(activity)
            line(board, board.width * 0.1f, board.height * 0.3f, board.width * 0.3f, board.height * 0.5f)
            frame(activity)
            button(activity, "≡")!!.performClick()
            idle()
            shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0) // Restart
            idle()
            val confirm = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("Restart asks when something is drawn", confirm)
            // The window itself: the rounded paper card with the ink border.
            val background = confirm!!.window!!.decorView.background
            assertTrue("the dialog is a rounded card", background is GradientDrawable)
            assertEquals("with the 32 dp corner radius", Design.dp(activity, Design.RADIUS_DP).toFloat(), (background as GradientDrawable).cornerRadius, 1f)
            val message = confirm.findViewById<TextView>(android.R.id.message)
            assertNotNull("the message is there", message)
            assertEquals("the message says what Restart clears", app.getString(R.string.restart_confirm), message!!.text.toString())
            assertEquals("the message is 27 sp", 27f, spOf(activity, message), 0.01f)
            assertEquals("has Outfit 500 weight", expectedWeight(activity, 500), message.typeface.weight)
            assertEquals("in ink", Design.INK, message.currentTextColor)
            val positive = confirm.getButton(DialogInterface.BUTTON_POSITIVE)
            val negative = confirm.getButton(DialogInterface.BUTTON_NEGATIVE)
            assertNotNull(positive)
            assertNotNull(negative)
            for (b in listOf(positive, negative)) {
                assertEquals("the button is 28 sp", 28f, spOf(activity, b), 0.01f)
                assertEquals("the button has Outfit 600 weight", expectedWeight(activity, 600), b.typeface.weight)
                assertFalse("the label keeps its case", b.isAllCaps)
                assertEquals("the button is 88 dp high", Design.dp(activity, 88), b.minHeight)
                assertTrue("the button is a pill", b.background is GradientDrawable)
            }
            // The main action is the filled black pill (white text), the other the outlined one.
            assertEquals("the positive button reads white on black", Design.PAPER, positive.currentTextColor)
            assertEquals("the negative button reads ink on paper", Design.INK, negative.currentTextColor)
            assertEquals("positive reads Restart", app.getString(R.string.menu_restart), positive.text.toString())
            assertEquals("negative reads Cancel", app.getString(R.string.button_cancel), negative.text.toString())
            negative.performClick()
            idle()
            frame(activity)
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            idle()
        }
    }

    @Test
    fun theNamingDialogHasTheOutfit34TitleAndTheEditField() {
        val controller = Robolectric.buildActivity(SquiggleActivity::class.java).setup()
        try {
            val activity = controller.get()
            frame(activity)
            val board = board(activity)
            line(board, board.width * 0.2f, board.height * 0.4f, board.width * 0.6f, board.height * 0.55f)
            advance(450)
            frame(activity)
            button(activity, "Done")!!.performClick()
            frame(activity)
            ready(activity)
            button(activity, "Done")!!.performClick() // opens the title dialog
            idle()
            val naming = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the naming dialog opens", naming)
            val titleId = app.resources.getIdentifier("alertTitle", "id", "android")
            val title = naming!!.findViewById<TextView>(titleId)
            assertNotNull("the title is there", title)
            assertEquals("the title asks for a picture title", app.getString(R.string.squiggle_title_prompt), title!!.text.toString())
            assertEquals("the title is 34 sp", 34f, spOf(activity, title), 0.01f)
            assertEquals("the title has Outfit 700 weight", expectedWeight(activity, 700), title.typeface.weight)
            assertEquals("the title is ink", Design.INK, title.currentTextColor)
            val field = naming.findViewById<android.widget.EditText>(android.R.id.edit) ?: (0 until 0).firstOrNull()?.let { null }
            val input = field ?: naming.window!!.decorView.let { root ->
                fun walk(v: android.view.View): android.widget.EditText? {
                    if (v is android.widget.EditText) return v
                    if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
                    return null
                }
                walk(root)
            }
            assertNotNull("the naming dialog has a text field", input)
            assertEquals("the field text is 28 sp", 28f, spOf(activity, input!!), 0.01f)
            assertEquals("the field uses Outfit 600", expectedWeight(activity, 600), input.typeface.weight)
            assertTrue("the field is rounded with ink border", input.background is GradientDrawable)
            // Lined up with the title: the field's left edge sits on the title's left edge.
            fun leftInWindow(v: View): Int {
                val loc = IntArray(2)
                v.getLocationInWindow(loc)
                return loc[0]
            }
            assertEquals("the field lines up with the title (title=${leftInWindow(title!!)} field=${leftInWindow(input)} skip=${leftInWindow(naming.getButton(DialogInterface.BUTTON_NEUTRAL))})",
                leftInWindow(title!!).toDouble(), leftInWindow(input).toDouble(), 2.0)
            assertEquals("the positive button is Name it", app.getString(R.string.button_ok), naming.getButton(DialogInterface.BUTTON_POSITIVE).text.toString())
            assertEquals("there is a Skip", app.getString(R.string.button_skip), naming.getButton(DialogInterface.BUTTON_NEUTRAL).text.toString())
            naming.cancel()
            idle()
            controller.pause().stop()
        } finally {
            runCatching { controller.destroy() }
            idle()
        }
    }

    // ---------- helpers ----------

    /** A text view's text size in sp (textSize is in pixels: sp x scaledDensity). */
    private fun spOf(activity: Activity, v: TextView): Float =
        v.textSize / activity.resources.displayMetrics.scaledDensity

    /** The weight of the design font at [weight] (compared as a weight, not as a Typeface object). */
    private fun expectedWeight(activity: Activity, weight: Int): Int =
        Design.typeface(activity, weight)?.weight ?: weight

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))

    private fun ready(activity: Activity) {
        button(activity, "I'm ready")?.performClick()
        frame(activity)
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        decor.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(pageWidth, pageHeight, android.graphics.Bitmap.Config.ARGB_8888)))
        idle()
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
        fun walk(v: View): Button? {
            if (v is Button && (v.text.toString() == text || v.contentDescription?.toString() == text)) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(activity.window.decorView)
    }

    private fun line(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        idle()
    }
}
