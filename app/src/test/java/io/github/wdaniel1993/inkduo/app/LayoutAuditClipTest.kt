package io.github.wdaniel1993.inkduo.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * LayoutAudit must fail on a label that is clipped at the edge of its box (the "Eraser on" bug
 * at 750 dp), even though no ellipsis and no short line count is involved.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w750dp-h1000dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LayoutAuditClipTest {

    @Test
    fun aTooNarrowSingleLineLabelFailsTheAudit() {
        val app = RuntimeEnvironment.getApplication()
        // A one-line label wider than its window: no ellipsis, nothing wrapped, clipped at the edge.
        val tv = android.widget.TextView(app).apply {
            text = "Eraser on"
            textSize = 28f
            isSingleLine = true
            typeface = Design.typeface(app, 600)
        }
        val narrow = app.resources.displayMetrics.density * 70
        val root = FrameLayout(app).apply { addView(tv, FrameLayout.LayoutParams(narrow.toInt(), FrameLayout.LayoutParams.WRAP_CONTENT)) }
        val w = app.resources.displayMetrics.widthPixels
        val h = app.resources.displayMetrics.heightPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        root.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        val issues = LayoutAudit.check("clip", root)
        assertFalse("the audit has to catch it: $issues", issues.isEmpty())
        assertTrue("reported as clipped: $issues", issues.any { it.contains("CLIPPED") })
    }

    @Test
    fun theWideButtonPasses() {
        val app = RuntimeEnvironment.getApplication()
        val button = Ui.button(app, "Eraser on") {}
        val root = FrameLayout(app).apply { addView(button, FrameLayout.LayoutParams(app.resources.displayMetrics.widthPixels, FrameLayout.LayoutParams.WRAP_CONTENT)) }
        val w = app.resources.displayMetrics.widthPixels
        val h = app.resources.displayMetrics.heightPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        root.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        assertTrue("a fitting button passes: ${LayoutAudit.check("ok", root)}", LayoutAudit.check("ok", root).isEmpty())
    }

    @Test
    fun aButtonLabelBrokenInsideAWordFailsTheAudit() {
        val app = RuntimeEnvironment.getApplication()
        // "Radierer" in a 60 dp wide button at the 21 sp floor only fits by breaking mid-word.
        val button = android.widget.Button(app).apply {
            text = "Radierer"
            textSize = 21f
            isAllCaps = false
            maxLines = 2
            typeface = Design.typeface(app, 600)
        }
        val narrow = app.resources.displayMetrics.density * 60
        val root = FrameLayout(app).apply { addView(button, FrameLayout.LayoutParams(narrow.toInt(), FrameLayout.LayoutParams.WRAP_CONTENT)) }
        val w = app.resources.displayMetrics.widthPixels
        val h = app.resources.displayMetrics.heightPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        root.layout(0, 0, w, h)
        root.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        val issues = LayoutAudit.check("wordbreak", root)
        assertTrue("the audit has to catch a mid-word break: $issues", issues.any { it.contains("WORD BREAK") })
    }
}
