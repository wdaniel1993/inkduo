package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Store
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

/** German Picture Telephone screens at tablet size by default; the size subclasses re-run them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-rDE-w750dp-h1000dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class GermanTelephoneTest {

    protected val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir: File get() = File("build/screens-de-750").apply { mkdirs() }
    protected open val realWidthDp: Float? = null
    protected open val namePrefix: String get() = "de-750-"
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", 0).edit().clear().commit()
        Store(app).clearSession(PictureTelephoneActivity.GAME_ID)
        Store(app).clearGallery()
    }

    @Test
    fun germanTelephoneScreensFit() {
        val c = open(PictureTelephoneActivity::class.java)
        val a = c.get()
        val board = findBoard(a.window.decorView)!!
        val bw = board.width.toFloat()
        val bh = board.height.toFloat()
        frame(a)
        shot("${namePrefix}telephone-handover", a)
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        stroke(board, bw * 0.2f, bh * 0.4f, bw * 0.5f, bh * 0.45f)
        frame(a)
        shot("${namePrefix}telephone-draw", a)
        clickText(a, a.getString(R.string.button_done))
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        stroke(board, bw * 0.25f, bh * 0.5f, bw * 0.55f, bh * 0.4f)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        stroke(board, bw * 0.12f, bh * 0.62f, bw * 0.35f, bh * 0.58f)
        stroke(board, bw * 0.12f, bh * 0.82f, bw * 0.4f, bh * 0.85f)
        frame(a)
        shot("${namePrefix}telephone-sentence", a)
        clickText(a, a.getString(R.string.button_done))
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        stroke(board, bw * 0.2f, bh * 0.6f, bw * 0.5f, bh * 0.65f)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        shot("${namePrefix}telephone-lastdraw", a)
        stroke(board, bw * 0.25f, bh * 0.6f, bw * 0.6f, bh * 0.68f)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        stroke(board, bw * 0.3f, bh * 0.65f, bw * 0.55f, bh * 0.58f)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        shadowOf(Looper.getMainLooper()).idle()
        for (i in 0 until 100) {
            if (Store(app).loadGallery().size >= 2) break
            Thread.sleep(30)
        }
        advance(200)
        frame(a)
        shot("${namePrefix}telephone-reveal", a)
        c.pause().stop().destroy()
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

    private fun open(cls: Class<out Activity>) = Robolectric.buildActivity(cls).setup()

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(root: View): InkBoardView? {
        fun walk(v: View): InkBoardView? {
            if (v is InkBoardView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return walk(root)
    }

    private fun clickText(activity: Activity, label: String) {
        fun walk(v: View): Boolean {
            if (v.visibility == View.VISIBLE && ((v is Button && v.text.toString() == label) || v.contentDescription?.toString() == label)) {
                v.performClick()
                shadowOf(Looper.getMainLooper()).idle()
                return true
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) if (walk(v.getChildAt(i))) return true
            return false
        }
        assertTrue("button $label", walk(activity.window.decorView))
    }

    private fun stroke(board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, (y0 + y1) / 2f, 0)
        board.dispatchTouchEvent(move)
        move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
}
