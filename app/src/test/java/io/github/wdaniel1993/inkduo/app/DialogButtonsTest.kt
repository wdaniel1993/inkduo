package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Dialog pill buttons on a phone: one row when the labels fit, else stacked with 12 dp gaps. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h800dp-480dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DialogButtonsTest {

    @Test
    fun englishDialogButtonsFitARowOrKeep12dpApart() {
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            val dialog = GameDialogs.alert(
                null,
                android.app.AlertDialog.Builder(activity).setTitle("Title for this picture"),
                positive = R.string.button_ok, neutral = R.string.button_skip, negative = R.string.button_cancel,
            )
            layoutDialog(activity, dialog)
            assertSpaced(activity, dialog)
        } finally {
            c.pause().stop().destroy()
        }
    }

    @Test
    fun germanDialogButtonsFitARowOrKeep12dpApart() {
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            val dialog = GameDialogs.alert(
                null,
                android.app.AlertDialog.Builder(activity).setTitle("Titel für dieses Bild"),
                positive = R.string.button_ok, neutral = R.string.button_skip, negative = R.string.button_cancel,
            )
            layoutDialog(activity, dialog)
            assertSpaced(activity, dialog)
        } finally {
            c.pause().stop().destroy()
        }
    }

    /** One row with room between the pills, or a column with at least 12 dp between them. */
    private fun assertSpaced(activity: Activity, dialog: android.app.AlertDialog) {
        val buttons = visibleButtons(dialog)
        assertEquals("three buttons", 3, buttons.size)
        val minGap = (12 * activity.resources.displayMetrics.density).toInt() - 1
        val tops = buttons.map { it.top }.distinct()
        if (tops.size == 1) {
            val sorted = buttons.sortedBy { it.left }
            for (i in 0 until sorted.size - 1) {
                val gap = sorted[i + 1].left - sorted[i].right
                assertTrue("row gap ${gap}px < 12 dp: $sorted", gap >= minGap)
            }
        } else {
            assertEquals("stacked: every button on its own line", 3, tops.size)
            val sorted = buttons.sortedBy { it.top }
            for (i in 0 until sorted.size - 1) {
                val gap = sorted[i + 1].top - sorted[i].bottom
                assertTrue("stacked gap ${gap}px < 12 dp", gap >= minGap)
            }
            for (b in buttons) assertTrue("stacked buttons do not overlap", b.bottom <= b.top + b.height + 1)
        }
    }

    private fun layoutDialog(activity: Activity, dialog: android.app.AlertDialog) {
        shadowOf(Looper.getMainLooper()).idle()
        val decor = dialog.window!!.decorView
        val w = activity.resources.displayMetrics.widthPixels - 160
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(activity.resources.displayMetrics.heightPixels, View.MeasureSpec.AT_MOST),
        )
        decor.layout(0, 0, w, maxOf(1, decor.measuredHeight))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun visibleButtons(dialog: android.app.AlertDialog): List<Button> {
        val out = ArrayList<Button>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is Button && v.parent !== dialog.window!!.decorView && v.text.isNotEmpty()) out.add(v)
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(dialog.window!!.decorView)
        return out
    }
}
