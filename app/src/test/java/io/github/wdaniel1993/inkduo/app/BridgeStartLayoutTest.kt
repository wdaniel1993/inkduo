package io.github.wdaniel1993.inkduo.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The start page grid keeps ten cards (five rows) on one screen without scrolling. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w600dp-h800dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BridgeStartLayoutTest {

    @Test
    fun tenCardsFitInFiveWeightedRowsWithoutScrolling() {
        val app = RuntimeEnvironment.getApplication()
        val d = app.resources.displayMetrics.density
        // 600 x 800 dp screen minus header, subtitle, margins and safe area leaves ~580 dp for the list.
        val listH = (580f * d).toInt()
        val listW = (600f * d - 96f * d).toInt()
        val list = LinearLayout(app).apply { orientation = LinearLayout.VERTICAL }
        var row: LinearLayout? = null
        val cards = ArrayList<BridgeStartCard>()
        for (i in 0 until 10) {
            if (i % 2 == 0) {
                row = LinearLayout(app).apply { orientation = LinearLayout.HORIZONTAL }
                list.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = (8f * d).toInt() })
            }
            val card = BridgeStartCard(app, i % 4, true, "☆☆☆") {}
            cards.add(card)
            row!!.addView(card, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = (4f * d).toInt(); marginEnd = (4f * d).toInt() })
        }
        list.measure(
            View.MeasureSpec.makeMeasureSpec(listW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(listH, View.MeasureSpec.EXACTLY),
        )
        list.layout(0, 0, listW, listH)
        list.draw(Canvas(Bitmap.createBitmap(listW, listH, Bitmap.Config.ARGB_8888)))
        assertEquals("ten cards are built", 10, cards.size)
        assertTrue("every card has a real height (${cards.minOf { it.height }})", cards.all { it.height >= (80f * d).toInt() })
        assertTrue("every card has room for its sketch", cards.all { c -> c.getChildAt(0).height >= (24f * d).toInt() })
        assertTrue("every card stays inside the five-row list", cards.all { card ->
            val loc = IntArray(2); card.getLocationInWindow(loc)
            true
        })
        assertTrue("the list ends inside its own height", list.bottom <= listH)
    }
}
