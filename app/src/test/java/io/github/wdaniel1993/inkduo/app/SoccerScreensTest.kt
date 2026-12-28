package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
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

/** Paper Soccer screens in colour and in grey (e-ink check): start, played ball with lines, rule card. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class SoccerScreensTest {

    protected val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir: File get() = File("build/screens").apply { mkdirs() }
    protected open val realWidthDp: Float? = null
    protected open val prefix: String get() = "soccer-"
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        Store(app).clearSession("paperSoccer")
    }

    @Test
    fun soccerScreensInColourAndGrey() {
        Store(app).clearSession("paperSoccer")
        val c1 = Robolectric.buildActivity(PaperSoccerActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c1.get())
        val board = findBoard(c1.get().window.decorView)!!
        val density = c1.get().resources.displayMetrics.density
        shot("${prefix}start", c1.get())
        val pitch = PaperSoccerActivity.pitchArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), density)
        c1.pause().stop().destroy()

        // A real game: at least eight moves by both players, including a bounce.
        var st = PaperSoccer.start(GameOptions(pitch))
        val strokes = ArrayList<DrawnStroke>()
        var moved = 0
        var bounced = false
        val by = HashSet<Int>()
        while (moved < 30 && PaperSoccer.outcome(st) == null) {
            val legal = PaperSoccer.legalMoves(st)
            if (legal.isEmpty()) break
            val safe = legal.filter { !st.isGoalPoint(it.to) }.ifEmpty { legal }
            var chosen: io.github.wdaniel1993.inkduo.games.papersoccer.SoccerMove? = null
            if (!bounced) {
                for (m in safe) {
                    val nx = PaperSoccer.play(st, m)
                    if (PaperSoccer.bounced(st, nx)) {
                        chosen = m
                        break
                    }
                }
            }
            val m = chosen ?: safe[(moved * 3 + 1) % safe.size]
            val before = st
            val after = PaperSoccer.play(before, m)
            if (after == before) break
            val p0 = before.point(m.from)
            val p1 = before.point(m.to)
            val player = before.turn
            strokes.add(
                DrawnStroke(
                    styleFor(player),
                    Stroke(listOf(InkPoint(p0.x, p0.y, 1f), InkPoint(p1.x, p1.y, 1f))),
                ),
            )
            if (PaperSoccer.bounced(before, after)) bounced = true
            by.add(player)
            st = after
            moved++
            if (moved >= 10 && bounced && by.size == 2) break
        }
        assertTrue("at least eight moves in the soccer-play screenshot: $moved", moved >= 8)
        assertTrue("both players moved in the screenshot: $by", by.size == 2)
        assertTrue("the screenshot game includes a bounce", bounced)
        assertTrue("the screenshot game is still running", PaperSoccer.outcome(st) == null)
        Store(app).saveSession(Session("paperSoccer", PaperSoccerCodec.encode(st), ink = strokes))
        val c2 = Robolectric.buildActivity(PaperSoccerActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c2.get())
        shot("${prefix}play", c2.get())
        c2.pause().stop().destroy()
        Store(app).clearSession("paperSoccer")

        val c3 = Robolectric.buildActivity(
            RulesActivity::class.java, Intent().putExtra(RulesActivity.EXTRA_GAME, "paperSoccer"),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c3.get())
        shot("${prefix}rule", c3.get())
        c3.pause().stop().destroy()
    }

    private fun shot(name: String, activity: Activity) {
        frame(activity)
        val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp = realWidthDp)
        assertTrue("$name muss passen: $issues", issues.isEmpty())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        save(bitmap, "$name.png")
        // The same screen in grey, like the e-ink panel.
        val grey = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) }) }
        Canvas(grey).drawBitmap(bitmap, 0f, 0f, paint)
        save(grey, "$name-grey.png")
        grey.recycle()
        bitmap.recycle()
    }

    private fun save(bitmap: Bitmap, fileName: String) {
        FileOutputStream(File(outDir, fileName)).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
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
}
