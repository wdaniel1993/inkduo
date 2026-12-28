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
import io.github.wdaniel1993.inkduo.games.bridge.BridgeGeometry
import io.github.wdaniel1993.inkduo.games.bridge.BridgeLevels
import io.github.wdaniel1993.inkduo.games.bridge.Pt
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

/** German Bridge Builders screens at 750 dp by default; the size subclasses re-run them. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-rDE-w750dp-h1000dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class GermanBridgeTest {

    protected val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir: File get() = File("build/screens-de-750").apply { mkdirs() }
    protected open val realWidthDp: Float? = null
    protected open val namePrefix: String get() = "de-750-"
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", 0).edit().clear().commit()
        Store(app).clearSession(BridgeActivity.GAME_ID)
    }

    @Test
    fun germanBridgeScreensFit() {
        val c = open(BridgeActivity::class.java)
        val a = c.get()
        val board = findBoard(a.window.decorView)!!
        frame(a)
        shot("${namePrefix}bridge-start", a)
        // Bridge 1 holds with one road beam; German "Testen" and "Nächste Brücke" on the way.
        drawWorld(a, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(a)
        shot("${namePrefix}bridge-closed", a)
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        shot("${namePrefix}bridge-holds", a)
        clickText(a, a.getString(R.string.button_next_bridge))
        frame(a)
        // Bridge 2: the closed road wobbles, the brace makes it hold.
        drawWorld(a, board, Pt(0f, 0f), Pt(100f, 0f))
        frame(a)
        drawWorld(a, board, Pt(100f, 0f), Pt(200f, 0f))
        frame(a)
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        shot("${namePrefix}bridge-wobbles", a)
        drawWorld(a, board, Pt(0f, 50f), Pt(100f, 0f))
        frame(a)
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        shot("${namePrefix}bridge-across", a)
        c.pause().stop().destroy()
    }

    private fun drawWorld(activity: Activity, board: InkBoardView, from: Pt, to: Pt) {
        val bridge = activity as BridgeActivity
        val geo = BridgeGeometry(BridgeLevels.level(bridge.levelForTest), board.width.toFloat(), board.height.toFloat())
        val p0 = geo.toView(from)
        val p1 = geo.toView(to)
        stroke(board, p0.x, p0.y, p1.x, p1.y)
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
            if (v is Button && v.visibility == View.VISIBLE && (v.text.toString() == label || v.contentDescription?.toString() == label)) {
                v.performClick()
                shadowOf(Looper.getMainLooper()).idle()
                return true
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) if (walk(v.getChildAt(i))) return true
            return false
        }
        assertTrue("Knopf $label", walk(activity.window.decorView))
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
}
