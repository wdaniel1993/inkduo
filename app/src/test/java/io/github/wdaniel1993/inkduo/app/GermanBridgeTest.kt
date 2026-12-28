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
import io.github.wdaniel1993.inkduo.games.bridge.BridgeSearch
import io.github.wdaniel1993.inkduo.games.bridge.Pt
import org.junit.Assert.assertNotNull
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

/** German Bridge Builders screens; the size subclasses re-run them with their own qualifiers. */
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
        val c = Robolectric.buildActivity(BridgeActivity::class.java).setup()
        val a = c.get()
        shadowOf(Looper.getMainLooper()).idle()
        frame(a)
        val board = findBoard(a.window.decorView)!!
        shot("${namePrefix}bridge-start", a)
        val gap0 = BridgeLevels.level(0).gap
        val winner = BridgeSearch.winners(0, 200).firstOrNull { st ->
            st.beams.all { b -> (b.a.y == 0f && b.b.y == 0f) || b.a.x == 0f || b.a.x == gap0 || b.b.x == 0f || b.b.x == gap0 }
        } ?: BridgeSearch.winner(0)
        assertNotNull("a winning German bridge exists", winner)
        for (beam in winner!!.beams) {
            drawWorld(a, board, beam.a, beam.b)
            frame(a)
        }
        shot("${namePrefix}bridge-road", a)
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        shot("${namePrefix}bridge-test-start", a)
        clickText(a, a.getString(R.string.bridge_next_picture))
        frame(a)
        shot("${namePrefix}bridge-quarter", a)
        clickText(a, a.getString(R.string.bridge_next_picture))
        frame(a)
        shot("${namePrefix}bridge-half", a)
        clickText(a, a.getString(R.string.bridge_next_picture))
        frame(a)
        shot("${namePrefix}bridge-threequarters", a)
        clickText(a, a.getString(R.string.bridge_next_picture))
        frame(a)
        shot("${namePrefix}bridge-across", a)
        clickText(a, a.getString(R.string.bridge_next_picture))
        frame(a)
        assertEqualsText(a, a.getString(R.string.bridge_holds))
        shot("${namePrefix}bridge-passed", a)
        clickText(a, a.getString(R.string.button_next_bridge))
        frame(a)
        // A plain road on the second bridge breaks: the walk stops there with the splash.
        drawWorld(a, board, Pt(0f, 0f), Pt(50f, 0f))
        frame(a)
        drawWorld(a, board, Pt(50f, 0f), Pt(100f, 0f))
        frame(a)
        drawWorld(a, board, Pt(100f, 0f), Pt(150f, 0f))
        frame(a)
        drawWorld(a, board, Pt(150f, 0f), Pt(200f, 0f))
        frame(a)
        clickText(a, a.getString(R.string.button_test))
        frame(a)
        var guard = 0
        while (guard++ < 6 && statusOf(a).startsWith("Bild ")) {
            clickText(a, a.getString(R.string.bridge_next_picture))
            frame(a)
        }
        assertEqualsText(a, a.getString(R.string.bridge_broke))
        shot("${namePrefix}bridge-break", a)
        c.pause().stop().destroy()
    }

    private fun statusOf(activity: Activity): String {
        val view = find(activity.window.decorView) { it.tag == BoardGameActivity.STATUS_TAG } as? android.widget.TextView
        return view?.text?.toString() ?: ""
    }

    private fun assertEqualsText(activity: Activity, expected: String) {
        val status = find(activity.window.decorView) { it.tag == BoardGameActivity.STATUS_TAG } as? android.widget.TextView
        assertTrue("status '$expected' but was '${status?.text}'", status?.text?.toString() == expected)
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

    private fun drawWorld(activity: BridgeActivity, board: InkBoardView, from: Pt, to: Pt) {
        val geo = BridgeGeometry(BridgeLevels.level(activity.levelForTest), board.width.toFloat(), board.height.toFloat())
        val p0 = geo.toView(from)
        val p1 = geo.toView(to)
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, p0.x, p0.y, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, p1.x, p1.y, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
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

    private fun find(v: View, pred: (View) -> Boolean): View? {
        if (pred(v)) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), pred)?.let { return it }
        return null
    }

    private fun clickText(activity: Activity, label: String) {
        val found = find(activity.window.decorView) { v ->
            v.visibility == View.VISIBLE && ((v is Button && v.text.toString() == label) || v.contentDescription?.toString() == label)
        }
        assertNotNull("button $label", found)
        found!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
