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
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeState
import org.junit.Assert.assertEquals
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
import java.time.Duration

/** German opponent page and Owl game screens; the size subclasses re-run them with their own qualifiers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-rDE-w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class GermanDuelTest {

    private val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir: File get() = File("build/screens").apply { mkdirs() }
    protected open val prefix: String get() = "de-992-duel-"
    protected open val realWidthDp: Float? = null
    private val pageWidth get() = app.resources.displayMetrics.widthPixels
    private val pageHeight get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearSession("ticTacToe")
        Store(app).clearSession("ticTacToe-owl")
    }

    private val frameBitmap by lazy { Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888) }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        decor.draw(Canvas(frameBitmap))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    private fun shot(name: String, activity: Activity) {
        frame(activity)
        val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp)
        assertTrue("$name must fit its screen: $issues", issues.isEmpty())
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "$prefix$name.png")).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun statusOf(activity: Activity): String {
        fun walk(v: View): View? {
            if (v.tag == BoardGameActivity.STATUS_TAG) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return (walk(activity.window.decorView) as? TextView)?.text?.toString() ?: ""
    }

    private fun clickTag(activity: Activity, tag: String) {
        fun walk(v: View): View? {
            if (v.visibility != View.VISIBLE) return null
            if (v is Button && v.contentDescription?.toString() == tag) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        walk(activity.window.decorView)?.performClick()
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

    @Test
    fun germanDuelScreensFit() {
        val intent = Intent(app, TicTacToeActivity::class.java).putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val c = Robolectric.buildActivity(TicTacToeActivity::class.java, intent).setup()
        val a = c.get()
        frame(a)
        shot("mode-two", a)
        clickTag(a, "modeOwl")
        clickTag(a, "modeMedium")
        frame(a)
        shot("mode-owl", a)
        a.botComputeDelayForTestMs = 800L
        clickTag(a, "modeStart")
        frame(a)
        val board = findBoard(a.window.decorView)!!
        val area = (a.stateForTest() as TicTacToeState).area
        val cw = area.width / 3f
        val ch = area.height / 3f
        stroke(board, area.left + cw * 0.3f, area.top + ch * 0.3f, area.left + cw * 0.7f, area.top + ch * 0.7f)
        frame(a)
        advance(250)
        frame(a)
        assertTrue("no thinking label during the pause", statusOf(a) != a.getString(R.string.bot_thinking))
        advance(350)
        frame(a)
        shot("owl-thinking", a)
        val end = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < end) {
            advance(100)
            frame(a)
            if ((a.stateForTest() as? TicTacToeState)?.cells?.count { it != null } == 2) break
            Thread.sleep(40)
        }
        assertEquals("Owl answered", 2, (a.stateForTest() as TicTacToeState).cells.count { it != null })
        shot("owl-answered", a)
        c.pause().stop().destroy()
    }
}
