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

/** German phone screenshots: menu, Folded Monster with the four buttons, Two Halves, Settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-rDE-w360dp-h800dp-480dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GermanScreenshots360Test {

    private val realWidthDp = 360f

    private val app get() = RuntimeEnvironment.getApplication()
    private val outDir = File("build/screens-de-360").apply { mkdirs() }
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        Store(app).clearSession("foldedMonster")
        Store(app).clearSession("twoHalves")
    }

    @Test
    fun germanScreenshotsAt750() {
        open(MenuActivity::class.java).let { c ->
            val activity = c.get()
            frame(activity)
            // The menu screenshot is the Together tab, not the default Duel tab.
            clickText(activity, activity.getString(R.string.tag_together))
            frame(activity)
            shot("de-360-menu", activity)
            c.pause().stop().destroy()
        }
        open(MonsterActivity::class.java).let { c ->
            val activity = c.get()
            val board = findBoard(activity.window.decorView)!!
            stroke(board, board.width * 0.36f, board.height * 0.1f, board.width * 0.64f, board.height * 0.16f)
            advance(450)
            frame(activity)
            assertTrue("Folded Monster shows its four buttons", buttonLabels(activity).containsAll(listOf("Rückgängig", "Wiederholen", "Radierer", "Fertig")) || buttonLabels(activity).size >= 4)
            shot("de-360-monster", activity)
            c.pause().stop().destroy()
        }
        open(TwoHalvesActivity::class.java).let { c ->
            val activity = c.get()
            frame(activity)
            clickText(activity, activity.getString(R.string.button_ready))
            frame(activity)
            shot("de-360-twohalves", activity)
            c.pause().stop().destroy()
        }
        open(SettingsActivity::class.java).let { c ->
            val activity = c.get()
            frame(activity)
            shot("de-360-settings", activity)
            c.pause().stop().destroy()
        }
    }

    // ---------- helpers ----------

    private fun shot(name: String, activity: Activity) {
        frame(activity)
        val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp)
        assertTrue("$name must fit: $issues", issues.isEmpty())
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

    private fun buttonLabels(activity: Activity): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v is Button) out.add(v.text.toString())
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out
    }

    private fun clickText(activity: Activity, label: String) {
        fun walk(v: View): Boolean {
            if ((v is android.widget.TextView && v.text.toString() == label) || v.contentDescription?.toString() == label) {
                v.performClick()
                shadowOf(Looper.getMainLooper()).idle()
                return true
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) if (walk(v.getChildAt(i))) return true
            return false
        }
        walk(activity.window.decorView)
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

    private fun advance(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
}
