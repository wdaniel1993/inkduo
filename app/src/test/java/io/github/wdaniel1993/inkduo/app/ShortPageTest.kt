package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/**
 * Short pages (600 x 800 dp — and every window wider than tall, whose page is that 600 x 800
 * column): the Racetrack pad rows and the Undo row go lower, down to 56 dp, so the board (and the
 * track in it) keeps at least 45 % of the page height. Taller phones do not change at all.
 */
abstract class ShortPageBase {

    protected val app get() = RuntimeEnvironment.getApplication()

    protected abstract val short: Boolean

    @Before
    fun clean() {
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
        prefs.putBoolean("rules_seen_racetrack", true).putBoolean(RacetrackActivity.KEY_RULES_MOMENTUM_DONE, true).commit()
        Store(app).clearSession("racetrack")
        Store(app).clearSession("racetrack-owl")
    }

    @Test
    fun theRaceLaysOutItsBoardPadAndUndo() {
        val c = Robolectric.buildActivity(RacetrackActivity::class.java).setup()
        try {
            val a = c.get()
            settle(a)
            clickTag(a, RacetrackActivity.CARD_TAG + ".oval")
            settle(a)
            val dm = a.resources.displayMetrics
            val pageH = dm.heightPixels
            val board = findBoard(a.window.decorView) ?: error("no board")
            val pad = padButtons(a)
            assertEquals("nine pad buttons", 9, pad.size)
            val undo = buttons(a).first { it.text.toString() == a.getString(R.string.button_undo) }
            val padRowDp = pad.maxOf { it.height } / dm.density
            val undoDp = undo.height / dm.density
            if (short) {
                assertTrue("a short page lowers the pad rows: $padRowDp dp", padRowDp <= ShortPage.MIN_ROW_DP + 0.5f)
                assertTrue("a short page lowers Undo: $undoDp dp", undoDp <= ShortPage.MIN_ROW_DP + 0.5f)
                assertTrue("no pad row below the 56 dp floor: $padRowDp dp", padRowDp >= ShortPage.MIN_ROW_DP - 0.5f)
                assertTrue("Undo stays above the floor: $undoDp dp", undoDp >= ShortPage.MIN_ROW_DP - 0.5f)
                val share = board.height.toFloat() / pageH
                assertTrue("the board keeps 45 % of the page height: ${"%.3f".format(share)}", share >= ShortPage.TRACK_SHARE - 0.002f)
            } else {
                // A taller phone keeps the 88 dp pad and the 92 dp Undo row untouched.
                assertEquals("a taller page keeps its 88 dp pad", ShortPage.ROW_DP.toFloat(), padRowDp, 0.6f)
                assertEquals("a taller page keeps its 92 dp Undo row", Ui.CONTROL_DP.toFloat(), undoDp, 0.6f)
                assertFalse("a taller page is not short", ShortPage.isShort(pageH / dm.density))
            }
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun padButtons(activity: Activity): List<PadMoveButton> {
        val out = ArrayList<PadMoveButton>()
        fun walk(v: View) {
            if (v is PadMoveButton) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private fun buttons(activity: Activity): List<Button> {
        val out = ArrayList<Button>()
        fun walk(v: View) {
            if (v is Button && v.visibility == View.VISIBLE) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private fun clickTag(activity: Activity, tag: String) {
        fun walk(v: View): View? {
            if (v.visibility != View.VISIBLE) return null
            if (v.tag == tag) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        val target = walk(activity.window.decorView) ?: error("no view tagged $tag")
        target.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun settle(activity: Activity) {
        val dm = activity.resources.displayMetrics
        val decor = activity.window.decorView
        repeat(4) {
            decor.requestLayout()
            decor.measure(View.MeasureSpec.makeMeasureSpec(dm.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(dm.heightPixels, View.MeasureSpec.EXACTLY))
            decor.layout(0, 0, dm.widthPixels, dm.heightPixels)
            shadowOf(Looper.getMainLooper()).idle()
        }
        decor.draw(Canvas(Bitmap.createBitmap(dm.widthPixels, dm.heightPixels, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }
}

/** The 600 x 800 dp page: short, so the pad and Undo go down to 56 dp. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w600dp-h800dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShortPage600Test : ShortPageBase() {
    override val short: Boolean = true
}

/** A 600 x 1000 dp page: taller than the short limit, so nothing changes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w600dp-h1000dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShortPageTallTest : ShortPageBase() {
    override val short: Boolean = false
}

/** A real phone, 376 x 844 dp: scaled to the 600 dp page, so 600 x 1346 logical dp — not short. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w376dp-h844dp-480dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShortPagePhoneTest : ShortPageBase() {
    override val short: Boolean = false
}

/** The short-page arithmetic on its own: which pages are short and how low the rows go. */
class ShortPageMathTest {

    @Test
    fun onlyA600x800PageAndShorterIsShort() {
        assertTrue("800 dp is short", ShortPage.isShort(800f))
        assertTrue("anything below the limit is short", ShortPage.isShort(879f))
        assertFalse("880 dp is not", ShortPage.isShort(880f))
        assertFalse("a 376 x 844 phone is 600 x 1346 dp: not short", ShortPage.isShort(1346f))
        assertFalse("a 600 x 1000 page is not short", ShortPage.isShort(1000f))
    }

    @Test
    fun thePadAndUndoGoJustLowEnoughForFortyFivePercentAndNeverBelow56() {
        // The 600 x 800 page: margins 16 + 8, header 88, status 56, no gap above Undo, 40 for the
        // timing label = 208 dp of chrome, 3 pad rows and the Undo row, 4 dp between the rows.
        assertEquals(56, ShortPage.rowDp(800f, 208f, rows = 3, padGapDp = 4f))
        // Leaning out the numbers: with 56 dp rows the board keeps at least 45 % of the page.
        val rows = 56
        val board = 800f - 208f - 4f * 2 - rows * 4
        assertTrue("the board keeps ${board / 8f} % of the page", board >= 800f * ShortPage.TRACK_SHARE)
        // A taller page is untouched, however tight its chrome.
        assertEquals(ShortPage.ROW_DP, ShortPage.rowDp(1000f, 208f, rows = 3, padGapDp = 4f))
        assertEquals(ShortPage.ROW_DP, ShortPage.rowDp(1346f, 400f, rows = 3, padGapDp = 4f))
        // Never below the floor, even when the chrome leaves nothing; never above the normal 88.
        assertEquals(ShortPage.MIN_ROW_DP, ShortPage.rowDp(800f, 600f, rows = 3, padGapDp = 4f))
        assertEquals(ShortPage.ROW_DP, ShortPage.rowDp(800f, 10f, rows = 3, padGapDp = 4f))
    }
}
