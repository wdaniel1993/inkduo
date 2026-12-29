package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.android.controller.ActivityController

/**
 * Buttons side by side: never aligned by baseline (their text sizes differ), always the same
 * height, and every button lies fully inside its row — nothing is cut off at the bottom.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
class ButtonRowTest {

    private val pageWidth = 1080
    private val pageHeight = 1440
    private val app get() = RuntimeEnvironment.getApplication()

    @Test
    fun aRowOfMixedTextSizesLiesFullyInsideItsRow() {
        val context = app
        val small = Ui.button(context, "Menu") {}
        val primary = Ui.primaryButton(context, "Play again") {}
        val row = Ui.buttonRow(context, 120, primary, small)
        assertFalse("buttons are not baseline-aligned", row.isBaselineAligned)
        row.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.AT_MOST),
        )
        row.layout(0, 0, row.measuredWidth, row.measuredHeight)
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            assertEquals("button $i has the row height", row.height, child.height)
            assertEquals("button $i starts at the row top", 0, child.top)
            assertTrue("button $i ends inside the row", child.bottom <= row.height)
        }
    }

    @Test
    fun everyTwoButtonRowOnTheRulesAndGameScreensKeepsItsButtonsInside() {
        Store(app).clearSession("paperSoccer")
        // The Settings backup row (Export pictures / Import pictures) is the app's two-button row;
        // the dots rule card now stacks Start and Quick one above the other.
        val rules = Robolectric.buildActivity(SettingsActivity::class.java).setup()
        try {
            assertRowsAreWhole(rules.get(), "settings backup row")
        } finally {
            rules.pause().stop().destroy()
            shadowOf(android.os.Looper.getMainLooper()).idle()
        }
        val soccer = Robolectric.buildActivity(PaperSoccerActivity::class.java).setup()
        try {
            assertRowsAreWhole(soccer.get(), "paper soccer")
        } finally {
            soccer.pause().stop().destroy()
            shadowOf(android.os.Looper.getMainLooper()).idle()
        }
        // The opponent page (shown on the real menu path) carries the Easy / Medium / Hard row.
        val intent = android.content.Intent(app, PaperSoccerActivity::class.java)
            .putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val mode = Robolectric.buildActivity(PaperSoccerActivity::class.java, intent).setup()
        try {
            assertRowsAreWhole(mode.get(), "opponent page")
        } finally {
            mode.pause().stop().destroy()
            shadowOf(android.os.Looper.getMainLooper()).idle()
        }
    }

    private fun assertRowsAreWhole(activity: Activity, where: String) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        var rows = 0
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is LinearLayout && v.orientation == LinearLayout.HORIZONTAL) {
                val buttons = (0 until v.childCount).map { v.getChildAt(it) }.filterIsInstance<Button>().filter { it.visibility == View.VISIBLE }
                if (buttons.size >= 2) {
                    rows++
                    assertFalse("$where: the row of ${buttons.map { it.text }} is not baseline-aligned", v.isBaselineAligned)
                    for (b in buttons) {
                        assertEquals("$where: same height for '${b.text}'", v.height, b.height)
                        assertTrue("$where: '${b.text}' top inside the row", b.top >= 0)
                        assertTrue("$where: '${b.text}' bottom inside the row (${b.bottom} <= ${v.height})", b.bottom <= v.height)
                    }
                    val loc = IntArray(2)
                    v.getLocationOnScreen(loc)
                    assertTrue("$where: the row lies inside the page (bottom ${loc[1] + v.height})", loc[1] >= 0 && loc[1] + v.height <= pageHeight)
                    // The label is not cut: its measured text height fits the button's inner height.
                    for (b in buttons.filter { it.text.isNotEmpty() }) {
                        val text = b as? TextView ?: continue
                        assertTrue("$where: '${text.text}' has room for its text", text.paint.fontMetrics.bottom - text.paint.fontMetrics.top <= b.height - b.paddingTop - b.paddingBottom + 2f)
                    }
                }
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(decor)
        assertTrue("$where: at least one two-button row was checked", rows >= 1)
    }
}
