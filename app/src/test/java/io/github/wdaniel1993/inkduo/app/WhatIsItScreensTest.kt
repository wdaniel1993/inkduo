package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.data.WhatIsItCodec
import io.github.wdaniel1993.inkduo.core.data.WhatIsItPicture
import io.github.wdaniel1993.inkduo.core.data.WhatIsItPrompts
import io.github.wdaniel1993.inkduo.core.data.WhatIsItSnapshot
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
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
import java.io.File
import java.io.FileOutputStream

/** What Is It? screens: start, drawing, handover, guessing, reveal pages, rule card and menu. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class WhatIsItScreensTest {

    protected val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir: File get() = File("build/screens").apply { mkdirs() }
    protected open val realWidthDp: Float? = null
    protected open val prefix: String get() = "whatisit-"
    protected open val shortPrefix: String get() = ""
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels
    private val german get() = app.resources.configuration.locales[0].language == "de"

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearSession("whatIsIt")
        Store(app).clearGallery()
    }

    @Test
    fun whatIsItScreensFit() {
        val c = Robolectric.buildActivity(WhatIsItActivity::class.java).setup()
        val a = c.get()
        frame(a)
        shot("${prefix}cover", a)
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        shot("${prefix}start", a)
        val board = findBoard(a.window.decorView)!!
        stroke(board, 0.16f)
        frame(a)
        shot("${prefix}draw", a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        shot("${prefix}handover", a)
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        stroke(board, 0.72f)
        stroke(board, 0.82f)
        frame(a)
        shot("${prefix}guess", a)
        c.pause().stop().destroy()

        // A finished game seeded at the last turn, then the guess makes the reveal pages.
        Store(app).clearSession("whatIsIt")
        Store(app).clearGallery()
        val prompts = (if (german) WhatIsItPrompts.allDe else WhatIsItPrompts.allEn).take(4)
        fun doodle(x: Float, y: Float) = listOf(
            Stroke(listOf(InkPoint(x, y, 1f), InkPoint(x + 160f, y + 40f, 1f), InkPoint(x + 230f, y + 140f, 1f))),
            Stroke(listOf(InkPoint(x + 40f, y + 160f, 1f), InkPoint(x + 210f, y + 120f, 1f))),
        )
        fun writing(x: Float, y: Float) = listOf(
            Stroke(listOf(InkPoint(x, y, 1f), InkPoint(x + 120f, y - 20f, 1f), InkPoint(x + 250f, y + 10f, 1f), InkPoint(x + 330f, y - 12f, 1f))),
            Stroke(listOf(InkPoint(x + 20f, y + 70f, 1f), InkPoint(x + 160f, y + 55f, 1f), InkPoint(x + 280f, y + 78f, 1f))),
        )
        val pics = prompts.mapIndexed { i, p ->
            if (i < 3) WhatIsItPicture(p, doodle(120f + i * 60f, 140f), writing(160f, 600f))
            else WhatIsItPicture(p, doodle(140f, 160f))
        }
        Store(app).saveSession(Session("whatIsIt", WhatIsItCodec.encode(WhatIsItSnapshot(pics, 7))))
        val c2 = Robolectric.buildActivity(WhatIsItActivity::class.java).setup()
        val a2 = c2.get()
        frame(a2)
        clickText(a2, a2.getString(R.string.button_ready))
        frame(a2)
        stroke(findBoard(a2.window.decorView)!!, 0.72f)
        frame(a2)
        clickText(a2, a2.getString(R.string.button_done))
        frame(a2)
        shot("${prefix}reveal", a2)
        clickText(a2, a2.getString(R.string.telephone_next))
        frame(a2)
        shot("${prefix}reveal2", a2)
        c2.pause().stop().destroy()

        val c3 = Robolectric.buildActivity(
            RulesActivity::class.java, Intent().putExtra(RulesActivity.EXTRA_GAME, "whatIsIt"),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c3.get())
        shot("${prefix}rule", c3.get())
        c3.pause().stop().destroy()

        val c4 = Robolectric.buildActivity(MenuActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c4.get())
        // The Together tab, not the Duel tab.
        clickText(c4.get(), app.getString(R.string.tag_together))
        frame(c4.get())
        shot(if (shortPrefix.isEmpty()) "menu-together" else "${shortPrefix}menu", c4.get())
        c4.pause().stop().destroy()
    }

    private fun shot(name: String, activity: Activity) {
        frame(activity)
        val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp = realWidthDp)
        assertTrue("$name muss passen: $issues", issues.isEmpty())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "$name.png")).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
    }

    private fun findBoard(root: View): InkBoardView? {
        if (root is InkBoardView) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) findBoard(root.getChildAt(i))?.let { return it }
        return null
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun clickText(activity: Activity, label: String) {
        var found: View? = null
        fun walk(v: View) {
            if (found != null) return
            if (v.visibility == View.VISIBLE && ((v is android.widget.TextView && v.text.toString() == label) || v.contentDescription?.toString() == label)) {
                found = v; return
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        assertTrue("button $label", found != null)
        found!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun stroke(board: InkBoardView, yFrac: Float) {
        val bw = board.width.toFloat().coerceAtLeast(100f)
        val bh = board.height.toFloat().coerceAtLeast(100f)
        val y = bh * yFrac
        val x0 = bw * 0.18f
        val x1 = bw * 0.56f
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, y + bh * 0.02f, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
