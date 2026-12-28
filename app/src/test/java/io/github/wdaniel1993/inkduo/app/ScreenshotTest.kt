package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.DialogInterface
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
import io.github.wdaniel1993.inkduo.core.data.Prompts
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxes
import io.github.wdaniel1993.inkduo.games.dotsandboxes.DotsAndBoxesCodec
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccer
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerCodec
import io.github.wdaniel1993.inkduo.games.papersoccer.PaperSoccerState
import io.github.wdaniel1993.inkduo.games.sim.Sim
import io.github.wdaniel1993.inkduo.games.sim.SimCodec
import io.github.wdaniel1993.inkduo.games.sim.SimEdge
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlertDialog
import java.io.File
import java.io.FileOutputStream
import java.time.Duration

/**
 * Renders every screen to a PNG under `app/build/screens` (the tablet's 1860 x 2480 px at its
 * ~1.875 density) so the look can be compared with docs/design/targets and reviewed in the PR.
 * The shots are copied to docs/design/screens.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class ScreenshotTest {

    private val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir = File("build/screens").apply { mkdirs() }
    /** Set by the phone runs: the screen's real width in dp (the app is scaled to 600 dp). */
    protected open val realWidthDp: Float? = null
    private val pageWidth get() = app.resources.displayMetrics.widthPixels
    private val pageHeight get() = app.resources.displayMetrics.heightPixels

    private fun shot(name: String, activity: Activity) {
        frame(activity)
        val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp)
        assertTrue("$name must fit its screen: $issues", issues.isEmpty())
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "$name.png")).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
    }

    /** A dialog is its own window: draw it centred over the game screen it opened on. */
    private fun shotDialog(name: String, activity: Activity, dialog: android.app.AlertDialog) {
        val dialogIssues = LayoutAudit.check("dialog:$name", dialog.window!!.decorView, realWidthDp)
        assertTrue("dialog $name must fit: $dialogIssues", dialogIssues.isEmpty())
        frame(activity)
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        activity.window.decorView.draw(canvas)
        val decor = dialog.window!!.decorView
        val w = pageWidth - 160
        // The alert's list has a weight in its layout: let it wrap so every row is drawn.
        dialog.listView?.let { list ->
            val lp = list.layoutParams
            if (lp != null) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                list.layoutParams = lp
            }
        }
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.AT_MOST),
        )
        val h = maxOf(1, decor.measuredHeight)
        decor.layout(0, 0, w, h)
        canvas.save()
        canvas.translate((pageWidth - w) / 2f, (pageHeight - h) / 2f)
        decor.draw(canvas)
        canvas.restore()
        FileOutputStream(File(outDir, "$name.png")).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
    }

    @Test
    fun settingsAndRulesList() {
        val prefs = app.getSharedPreferences("inkduo", android.content.Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        open(SettingsActivity::class.java).let { c ->
            shot("settings", c.get())
            c.pause().stop().destroy()
        }
        open(RulesListActivity::class.java).let { c ->
            shot("rules-list", c.get())
            c.pause().stop().destroy()
        }
        open(LicencesActivity::class.java).let { c ->
            shot("licences", c.get())
            c.pause().stop().destroy()
        }
        // Two long names in the settings fields and in a game screen: nothing may wrap or clip.
        prefs.edit().putString("playerName0", "Alexandria-Mar").putString("playerName1", "Bo").commit()
        open(SettingsActivity::class.java).let { c ->
            val a = c.get()
            frame(a)
            clickText(a, app.getString(R.string.settings_save_names))
            shot("settings-saved", a)
            c.pause().stop().destroy()
        }
        open(TicTacToeActivity::class.java).let { c ->
            shot("names-long", c.get())
            c.pause().stop().destroy()
        }
        prefs.edit().clear().commit()
    }

    private fun <T : Activity> open(cls: Class<T>, intent: Intent = Intent()): ActivityController<T> {
        intent.setClass(app, cls)
        val controller = Robolectric.buildActivity(cls, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(controller.get())
        return controller
    }

    private val frameBitmap by lazy { Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888) }

    /** Lays the page out, draws a frame (so the pen comes back on) and runs pending work. */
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

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun clickText(activity: Activity, label: String) {
        fun walk(v: View): View? {
            if (v.visibility != View.VISIBLE) return null
            if (v is Button && (v.text.toString() == label || v.contentDescription?.toString() == label)) return v
            if (v is Button && v.contentDescription?.toString() == label) return v
            if (v is TextView && v.text.toString() == label) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        walk(activity.window.decorView)?.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun statusOf(activity: Activity): String {
        fun walk(v: View): View? {
            if (v.tag == BoardGameActivity.STATUS_TAG) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        return (walk(activity.window.decorView) as? TextView)?.text?.toString() ?: ""
    }

    /** One pen-down..pen-up polyline through [pts]. */
    private fun polyline(board: InkBoardView, vararg pts: Pair<Float, Float>) {
        var t = 1000L
        val down = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second, 0)
        board.dispatchTouchEvent(down)
        down.recycle()
        for (i in 1 until pts.size) {
            t += 10
            val a = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_MOVE, pts[i].first, pts[i].second, 0)
            board.dispatchTouchEvent(a)
            a.recycle()
        }
        t += 10
        val up = MotionEvent.obtain(1000L, t, MotionEvent.ACTION_UP, pts.last().first, pts.last().second, 0)
        board.dispatchTouchEvent(up)
        up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** A simple drawn face: an oval and a smiling mouth, as a polyline. */
    private fun face(board: InkBoardView, cx: Float, cy: Float): Array<Pair<Float, Float>> {
        val rx = board.width * 0.16f
        val ry = board.height * 0.14f
        return (0..14).map {
            val a = Math.PI * 2 * it / 14.0
            Pair((board.width * cx + rx * kotlin.math.cos(a)).toFloat(), (board.height * cy + ry * kotlin.math.sin(a)).toFloat())
        }.toTypedArray()
    }

    private fun xIn(board: InkBoardView, col: Int, row: Int) {
        val cw = board.width / 3f
        val ch = board.height / 3f
        val l = col * cw
        val t = row * ch
        val p = 0.22f
        polyline(board, Pair(l + cw * p, t + ch * p), Pair(l + cw * (1 - p), t + ch * (1 - p)))
        polyline(board, Pair(l + cw * (1 - p), t + ch * p), Pair(l + cw * p, t + ch * (1 - p)))
    }

    private fun oIn(board: InkBoardView, col: Int, row: Int) {
        val cw = board.width / 3f
        val ch = board.height / 3f
        val cx = col * cw + cw / 2f
        val cy = row * ch + ch / 2f
        val rx = cw * 0.3f
        val ry = ch * 0.3f
        val pts = (0..12).map {
            val a = Math.PI * 2 * it / 12.0
            Pair((cx + rx * kotlin.math.cos(a)).toFloat(), (cy + ry * kotlin.math.sin(a)).toFloat())
        }
        polyline(board, *pts.toTypedArray())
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
    fun menuScreens() {
        val store = Store(app)
        store.clearSession("ticTacToe")
        open(MenuActivity::class.java).let { c ->
            shot("menu-duel", c.get())
            clickText(c.get(), "Together")
            shot("menu-together", c.get())
            c.pause().stop().destroy()
        }
        // A real in-progress game for the banner: a squiggle drawn, no Done yet (Fox to move).
        val area = Area(0f, 0f, 600f, 600f)
        val drawn = io.github.wdaniel1993.inkduo.games.squiggle.Squiggle.addSquiggle(
            io.github.wdaniel1993.inkduo.games.squiggle.Squiggle.start(area),
            Stroke(listOf(InkPoint(60f, 240f, 1f), InkPoint(540f, 320f, 1f))),
        ) as MoveResult.Accepted
        store.saveSession(Session("squiggle", io.github.wdaniel1993.inkduo.games.squiggle.SquiggleCodec.encode(drawn.move)))
        store.recordPlayed("squiggle")
        open(MenuActivity::class.java).let { c ->
            shot("menu-keep-playing", c.get())
            c.pause().stop().destroy()
        }
        store.clearSession("squiggle")
    }

    @Test
    fun ruleCards() {
        for (id in MenuActivity.all.map { it.id }) {
            open(RulesActivity::class.java, Intent().putExtra(RulesActivity.EXTRA_GAME, id)).let { c ->
                shot("rule-$id", c.get())
                c.pause().stop().destroy()
            }
        }
    }

    @Test
    fun ticTacToeScreens() {
        Store(app).clearSession("ticTacToe")
        val c = open(TicTacToeActivity::class.java)
        val activity = c.get()
        val board = findBoard(activity.window.decorView)!!
        val w = board.width.toFloat()
        val h = board.height.toFloat()
        shot("game-tictactoe-start", activity)
        // Fox fills the left column: X (0,0), Owl O (1,1), X (0,1), Owl O (2,2), X (0,2) wins.
        xIn(board, 0, 0)
        advance(450)
        frame(activity)
        oIn(board, 1, 1)
        advance(450)
        frame(activity)
        xIn(board, 0, 1)
        advance(450)
        frame(activity)
        shot("game-tictactoe-drawing", activity)
        oIn(board, 2, 2)
        advance(450)
        frame(activity)
        xIn(board, 0, 2)
        advance(450)
        frame(activity)
        advance(700)
        frame(activity)
        shot("game-tictactoe-win", activity)
        c.pause().stop().destroy()
        Store(app).clearSession("ticTacToe")
    }

    @Test
    fun dotsAndSoccerScreens() {
        Store(app).clearSession("dotsAndBoxes-6")
        val c = open(DotsAndBoxesActivity::class.java)
        val activity = c.get()
        val board = findBoard(activity.window.decorView)!!
        shot("game-dots-start", activity)
        val pitch = Ui.boardArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), 1f, 48f * activity.resources.displayMetrics.density)
        val step = pitch.width / 5f
        fun dot(row: Int, col: Int) = Pair(pitch.left + col * step, pitch.top + row * step)
        stroke(board, dot(0, 0).first, dot(0, 0).second, dot(0, 1).first, dot(0, 1).second)
        frame(activity)
        stroke(board, dot(0, 0).first, dot(0, 0).second, dot(1, 0).first, dot(1, 0).second)
        frame(activity)
        stroke(board, dot(0, 1).first, dot(0, 1).second, dot(1, 1).first, dot(1, 1).second)
        frame(activity)
        stroke(board, dot(1, 0).first, dot(1, 0).second, dot(1, 1).first, dot(1, 1).second)
        frame(activity)
        shot("game-dots-box", activity)
        c.pause().stop().destroy()
        Store(app).clearSession("dotsAndBoxes-6")

        Store(app).clearSession("paperSoccer")
        val c2 = open(PaperSoccerActivity::class.java)
        val a2 = c2.get()
        val b2 = findBoard(a2.window.decorView)!!
        shot("game-soccer-start", a2)
        // Seed a bounce: ball at (1, 1), line to the border point (0, 1).
        c2.pause().stop().destroy()
        val pitch2 = PaperSoccerActivity.pitchArea(Area(0f, 0f, b2.width.toFloat(), b2.height.toFloat()), a2.resources.displayMetrics.density)
        Store(app).saveSession(Session("paperSoccer", PaperSoccerCodec.encode(
            PaperSoccerState(pitch2, PaperSoccer.COLS, PaperSoccer.ROWS, ball = 1 * 9 + 1, used = emptyList(), turn = 0, starter = 0),
        )))
        val c3 = open(PaperSoccerActivity::class.java)
        val a3 = c3.get()
        val b3 = findBoard(a3.window.decorView)!!
        val real = PaperSoccerActivity.pitchArea(Area(0f, 0f, b3.width.toFloat(), b3.height.toFloat()), a3.resources.displayMetrics.density)
        stroke(b3, real.left + real.width / 8f, real.top + real.height / 10f, real.left, real.top + real.height / 10f)
        frame(a3)
        shot("game-soccer-bounce", a3)
        c3.pause().stop().destroy()
        Store(app).clearSession("paperSoccer")
    }

    @Test
    fun ultimateAndSimScreens() {
        Store(app).clearSession("ultimate")
        open(UltimateActivity::class.java).let { c ->
            val activity = c.get()
            val board = findBoard(activity.window.decorView)!!
            shot("game-ultimate-start", activity)
            val w = board.width.toFloat()
            val h = board.height.toFloat()
            // A full X (two strokes) in the framed centre board; the strokes snap to one cell.
            stroke(board, w * 0.38f, h * 0.38f, w * 0.46f, h * 0.46f)
            frame(activity)
            stroke(board, w * 0.46f, h * 0.38f, w * 0.38f, h * 0.46f)
            advance(450)
            frame(activity)
            shot("game-ultimate-framed", activity)
            c.pause().stop().destroy()
        }
        Store(app).clearSession("ultimate")

        Store(app).clearSession("sim")
        open(SimActivity::class.java).let { c ->
            val activity = c.get()
            val board = findBoard(activity.window.decorView)!!
            shot("game-sim-start", activity)
            val area = Ui.boardArea(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()), 1f, 48f * activity.resources.displayMetrics.density)
            val state = Sim.start(GameOptions(area))
            fun dot(i: Int): Pair<Float, Float> {
                val pt = state.dot(i)
                return Pair(pt.x, pt.y)
            }
            stroke(board, dot(0).first, dot(0).second, dot(1).first, dot(1).second)
            frame(activity)
            stroke(board, dot(0).first, dot(0).second, dot(3).first, dot(3).second)
            frame(activity)
            stroke(board, dot(1).first, dot(1).second, dot(2).first, dot(2).second)
            frame(activity)
            stroke(board, dot(3).first, dot(3).second, dot(4).first, dot(4).second)
            frame(activity)
            stroke(board, dot(0).first, dot(0).second, dot(2).first, dot(2).second)
            frame(activity)
            advance(450)
            frame(activity)
            shot("game-sim-triangle", activity)
            c.pause().stop().destroy()
        }
        Store(app).clearSession("sim")
    }

    @Test
    fun squiggleMonsterAndGalleryScreens() {
        Store(app).clearSession("squiggle")
        open(SquiggleActivity::class.java).let { c ->
            val activity = c.get()
            val board = findBoard(activity.window.decorView)!!
            shot("squiggle-start", activity)
            stroke(board, board.width * 0.2f, board.height * 0.4f, board.width * 0.6f, board.height * 0.55f)
            advance(450)
            frame(activity)
            shot("squiggle-drawing", activity)
            clickText(activity, "Done")
            frame(activity)
            shot("squiggle-handover", activity)
            clickText(activity, "I'm ready")
            frame(activity)
            stroke(board, board.width * 0.2f, board.height * 0.2f, board.width * 0.35f, board.height * 0.3f)
            advance(450)
            frame(activity)
            shot("squiggle-add", activity)
            clickText(activity, "Eraser")
            frame(activity)
            shot("squiggle-eraser", activity)
            clickText(activity, "Eraser")
            frame(activity)
            c.pause().stop().destroy()
        }
        Store(app).clearSession("squiggle")

        Store(app).clearSession("foldedMonster")
        open(MonsterActivity::class.java).let { c ->
            val activity = c.get()
            val board = findBoard(activity.window.decorView)!!
            shot("monster-start", activity)
            // Draw the head, lift Done: the shot is the handover to Owl for the body.
            stroke(board, board.width * 0.36f, board.height * 0.1f, board.width * 0.64f, board.height * 0.16f)
            advance(450)
            frame(activity)
            shot("monster-drawing", activity)
            clickText(activity, "Eraser")
            frame(activity)
            shot("monster-eraser", activity)
            clickText(activity, "Eraser")
            frame(activity)
            clickText(activity, "Done")
            frame(activity)
            shot("monster-handover", activity)
            c.pause().stop().destroy()
        }
        Store(app).clearSession("foldedMonster")

        // Several saved pictures for the gallery grid, and one of them full screen.
        fun drawn(id: Long, game: String, title: String, at: Long, dash: Boolean): io.github.wdaniel1993.inkduo.core.data.GalleryPicture {
            val layers = listOf(
                io.github.wdaniel1993.inkduo.core.game.DrawnStroke(
                    io.github.wdaniel1993.inkduo.core.game.InkStyle.SOLID,
                    io.github.wdaniel1993.inkduo.core.ink.Stroke(
                        if (id == 502L) listOf(
                            io.github.wdaniel1993.inkduo.core.ink.InkPoint(200f, 200f, 1f),
                            io.github.wdaniel1993.inkduo.core.ink.InkPoint(600f, 600f, 1f),
                            io.github.wdaniel1993.inkduo.core.ink.InkPoint(600f, 200f, 1f),
                            io.github.wdaniel1993.inkduo.core.ink.InkPoint(200f, 600f, 1f),
                        ) else if (id == 503L) (0..14).map {
                            val a = Math.PI * 2 * it / 14.0
                            io.github.wdaniel1993.inkduo.core.ink.InkPoint((400 + 200 * kotlin.math.cos(a)).toFloat(), (380 + 220 * kotlin.math.sin(a)).toFloat(), 1f)
                        } else listOf(
                            io.github.wdaniel1993.inkduo.core.ink.InkPoint(120f, 520f, 1f),
                            io.github.wdaniel1993.inkduo.core.ink.InkPoint(240f, 320f, 1f),
                            io.github.wdaniel1993.inkduo.core.ink.InkPoint(360f, 440f, 1f),
                            io.github.wdaniel1993.inkduo.core.ink.InkPoint(500f, 300f, 1f),
                        ),
                    ),
                ),
                io.github.wdaniel1993.inkduo.core.game.DrawnStroke(
                    if (dash) io.github.wdaniel1993.inkduo.core.game.InkStyle.DASHED else io.github.wdaniel1993.inkduo.core.game.InkStyle.SOLID,
                    io.github.wdaniel1993.inkduo.core.ink.Stroke(listOf(
                        io.github.wdaniel1993.inkduo.core.ink.InkPoint(180f, 560f, 1f),
                        io.github.wdaniel1993.inkduo.core.ink.InkPoint(420f, 620f, 1f),
                    )),
                ),
            )
            return io.github.wdaniel1993.inkduo.core.data.GalleryPicture(id, game, title, at, 800f, 800f, layers)
        }
        Store(app).addPicture(drawn(501L, "twoHalves", "A cat asleep in a teacup", 1_766_700_000_000L, dash = true))
        Store(app).addPicture(drawn(502L, "squiggle", "Folded Monster", 1_766_600_000_000L, dash = false))
        Store(app).addPicture(drawn(503L, "blindPortrait", "Blind Portrait", 1_766_500_000_000L, dash = true))
        open(GalleryActivity::class.java).let { c ->
            shot("gallery", c.get())
            c.pause().stop().destroy()
        }
        open(PictureActivity::class.java, Intent().putExtra(PictureActivity.EXTRA_ID, 501L)).let { c ->
            shot("picture", c.get())
            c.pause().stop().destroy()
        }
        Store(app).clearGallery()
    }

    @Test
    fun dialogScreens() {
        // The restart confirm over a Two Halves drawing.
        Store(app).clearSession("twoHalves")
        open(TwoHalvesActivity::class.java).let { c ->
            val activity = c.get()
            clickText(activity, "I'm ready")
            frame(activity)
            val board = findBoard(activity.window.decorView)!!
            stroke(board, board.width * 0.1f, board.height * 0.3f, board.width * 0.3f, board.height * 0.5f)
            frame(activity)
            clickText(activity, "≡")
            val menu = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the header menu opens", menu)
            shadowOf(menu).clickOnItem(0) // Restart
            shadowOf(Looper.getMainLooper()).idle()
            val confirm = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("Restart asks because something was drawn", confirm)
            shotDialog("restart-confirm", activity, confirm!!)
            confirm.dismiss()
            shadowOf(Looper.getMainLooper()).idle()
            frame(activity)
            c.pause().stop().destroy()
        }
        // The naming dialog of Squiggle: title for the picture.
        Store(app).clearSession("squiggle")
        open(SquiggleActivity::class.java).let { c ->
            val activity = c.get()
            val board = findBoard(activity.window.decorView)!!
            stroke(board, board.width * 0.2f, board.height * 0.4f, board.width * 0.6f, board.height * 0.55f)
            advance(450)
            frame(activity)
            clickText(activity, "Done")
            frame(activity)
            clickText(activity, "I'm ready")
            frame(activity)
            clickText(activity, "Done") // opens the title dialog
            shadowOf(Looper.getMainLooper()).idle()
            val naming = ShadowAlertDialog.getLatestAlertDialog()
            assertNotNull("the naming dialog opens", naming)
            shotDialog("squiggle-name", activity, naming!!)
            naming.dismiss()
            shadowOf(Looper.getMainLooper()).idle()
            c.pause().stop().destroy()
        }
        Store(app).clearSession("squiggle")
        Store(app).clearSession("twoHalves")
    }

    @Test
    fun telephoneScreens() {
        Store(app).clearSession(PictureTelephoneActivity.GAME_ID)
        val c = open(PictureTelephoneActivity::class.java)
        val a = c.get()
        val board = findBoard(a.window.decorView)!!
        val w = board.width.toFloat()
        val h = board.height.toFloat()
        frame(a)
        shot("telephone-handover", a)
        clickText(a, "I'm ready")
        frame(a)
        shot("telephone-draw", a)
        polyline(board, Pair(w * 0.2f, h * 0.4f), Pair(w * 0.35f, h * 0.3f), Pair(w * 0.5f, h * 0.45f))
        frame(a)
        polyline(board, Pair(w * 0.3f, h * 0.55f), Pair(w * 0.6f, h * 0.6f))
        frame(a)
        shot("telephone-draw-lines", a)
        clickText(a, "Done")
        clickText(a, "I'm ready")
        frame(a)
        polyline(board, Pair(w * 0.25f, h * 0.5f), Pair(w * 0.55f, h * 0.35f))
        frame(a)
        clickText(a, "Done")
        clickText(a, "I'm ready")
        frame(a)
        shot("telephone-sentence", a)
        polyline(board, Pair(w * 0.12f, h * 0.62f), Pair(w * 0.3f, h * 0.58f), Pair(w * 0.5f, h * 0.63f), Pair(w * 0.8f, h * 0.6f))
        frame(a)
        polyline(board, Pair(w * 0.12f, h * 0.82f), Pair(w * 0.4f, h * 0.86f), Pair(w * 0.72f, h * 0.81f))
        frame(a)
        shot("telephone-sentence-written", a)
        clickText(a, "Done")
        clickText(a, "I'm ready")
        frame(a)
        polyline(board, Pair(w * 0.2f, h * 0.6f), Pair(w * 0.6f, h * 0.65f))
        frame(a)
        clickText(a, "Done")
        clickText(a, "I'm ready")
        frame(a)
        shot("telephone-last-draw", a)
        polyline(board, Pair(w * 0.25f, h * 0.6f), Pair(w * 0.6f, h * 0.68f), Pair(w * 0.75f, h * 0.55f))
        frame(a)
        clickText(a, "Done")
        clickText(a, "I'm ready")
        frame(a)
        polyline(board, Pair(w * 0.3f, h * 0.65f), Pair(w * 0.55f, h * 0.58f))
        frame(a)
        clickText(a, "Done")
        shadowOf(Looper.getMainLooper()).idle()
        for (i in 0 until 100) {
            if (Store(app).loadGallery().size >= 2) break
            Thread.sleep(30)
        }
        advance(200)
        frame(a)
        shot("telephone-reveal1", a)
        clickText(a, "Next chain")
        frame(a)
        shot("telephone-reveal2", a)
        c.pause().stop().destroy()
        Store(app).clearGallery()
    }

    @Test
    fun bridgeScreens() {
        Store(app).clearSession(BridgeActivity.GAME_ID)
        val c = open(BridgeActivity::class.java)
        val a = c.get()
        val board = findBoard(a.window.decorView)!!
        frame(a)
        shot("bridge-start", a)
        fun geo(level: Int) = io.github.wdaniel1993.inkduo.games.bridge.BridgeGeometry(
            io.github.wdaniel1993.inkduo.games.bridge.BridgeLevels.level(level), board.width.toFloat(), board.height.toFloat(),
        )
        fun drawWorld(g: io.github.wdaniel1993.inkduo.games.bridge.BridgeGeometry, from: io.github.wdaniel1993.inkduo.games.bridge.Pt, to: io.github.wdaniel1993.inkduo.games.bridge.Pt) {
            val p0 = g.toView(from); val p1 = g.toView(to)
            stroke(board, p0.x, p0.y, p1.x, p1.y)
            frame(a)
        }
        fun cleanWinner(level: Int): io.github.wdaniel1993.inkduo.games.bridge.BridgeState {
            val gap = io.github.wdaniel1993.inkduo.games.bridge.BridgeLevels.level(level).gap
            return io.github.wdaniel1993.inkduo.games.bridge.BridgeSearch.winners(level, 200).firstOrNull { st ->
                st.beams.all { b ->
                    (b.a.y == 0f && b.b.y == 0f) || b.a.x == 0f || b.a.x == gap || b.b.x == 0f || b.b.x == gap
                }
            } ?: io.github.wdaniel1993.inkduo.games.bridge.BridgeSearch.winner(level)!!
        }
        val winner = cleanWinner(0)
        assertNotNull("a winning bridge exists", winner)
        val g0 = geo(0)
        for (beam in winner!!.beams) drawWorld(g0, beam.a, beam.b)
        shot("bridge-road", a)
        clickText(a, "Test")
        frame(a)
        shot("bridge-test-start", a)
        clickText(a, "Next")
        frame(a)
        shot("bridge-quarter", a)
        clickText(a, "Next")
        frame(a)
        shot("bridge-half", a)
        clickText(a, "Next")
        frame(a)
        shot("bridge-threequarters", a)
        clickText(a, "Next")
        frame(a)
        shot("bridge-across", a)
        clickText(a, "Next")
        frame(a)
        shot("bridge-passed", a)
        clickText(a, "Next bridge")
        frame(a)
        // A plain road on level 2 breaks: the walk stops at that picture with the splash.
        val g1 = geo(1)
        drawWorld(g1, io.github.wdaniel1993.inkduo.games.bridge.Pt(0f, 0f), io.github.wdaniel1993.inkduo.games.bridge.Pt(50f, 0f))
        drawWorld(g1, io.github.wdaniel1993.inkduo.games.bridge.Pt(50f, 0f), io.github.wdaniel1993.inkduo.games.bridge.Pt(100f, 0f))
        drawWorld(g1, io.github.wdaniel1993.inkduo.games.bridge.Pt(100f, 0f), io.github.wdaniel1993.inkduo.games.bridge.Pt(150f, 0f))
        drawWorld(g1, io.github.wdaniel1993.inkduo.games.bridge.Pt(150f, 0f), io.github.wdaniel1993.inkduo.games.bridge.Pt(200f, 0f))
        clickText(a, "Test")
        frame(a)
        var guard = 0
        while (guard++ < 6 && statusOf(a).startsWith("Picture ")) {
            clickText(a, "Next")
            frame(a)
        }
        shot("bridge-break", a)
        c.pause().stop().destroy()
        Store(app).clearSession(BridgeActivity.GAME_ID)
    }

    @Test
    fun togetherScreens() {
        Store(app).clearGallery()
        // Two Halves: handover, Owl's seam view, reveal.
        val two = open(TwoHalvesActivity::class.java)
        val a = two.get()
        val board = findBoard(a.window.decorView)!!
        val w = board.width.toFloat()
        val h = board.height.toFloat()
        shot("twohalves-handover", a)
        clickText(a, "I'm ready")
        frame(a)
        shot("twohalves-fox-drawing", a)
        // The header menu: ≡ -> Restart, Rules, Back to games.
        clickText(a, "≡")
        val menu = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("the header menu opens", menu)
        shotDialog("header-menu", a, menu!!)
        menu.cancel()
        shadowOf(Looper.getMainLooper()).idle()
        frame(a)
        // Fox's half: the left ear and the back of a cat.
        polyline(board, Pair(w * 0.14f, h * 0.42f), Pair(w * 0.18f, h * 0.3f), Pair(w * 0.3f, h * 0.26f), Pair(w * 0.44f, h * 0.34f))
        frame(a)
        polyline(board, Pair(w * 0.18f, h * 0.5f), Pair(w * 0.28f, h * 0.56f), Pair(w * 0.42f, h * 0.52f))
        frame(a)
        clickText(a, "Eraser")
        frame(a)
        shot("twohalves-eraser", a)
        clickText(a, "Eraser")
        frame(a)
        clickText(a, "Done")
        clickText(a, "I'm ready")
        frame(a)
        // Owl's half at the seam: the other ear and the back, continued.
        polyline(board, Pair(w * 0.56f, h * 0.34f), Pair(w * 0.7f, h * 0.26f), Pair(w * 0.82f, h * 0.3f), Pair(w * 0.86f, h * 0.42f))
        frame(a)
        polyline(board, Pair(w * 0.58f, h * 0.52f), Pair(w * 0.74f, h * 0.56f), Pair(w * 0.86f, h * 0.5f))
        frame(a)
        shot("twohalves-seam", a)
        clickText(a, "Done")
        frame(a)
        shot("twohalves-reveal", a)
        two.pause().stop().destroy()

        // Blind Portrait: handover, hidden drawing, reveal.
        val blind = open(BlindPortraitActivity::class.java)
        val b = blind.get()
        val bb = findBoard(b.window.decorView)!!
        shot("blindportrait-handover", b)
        clickText(b, "I'm ready")
        frame(b)
        polyline(bb, *face(bb, 0.5f, 0.42f))
        frame(b)
        polyline(bb, Pair(bb.width * 0.42f, bb.height * 0.4f), Pair(bb.width * 0.44f, bb.height * 0.42f))
        frame(b)
        polyline(bb, Pair(bb.width * 0.56f, bb.height * 0.4f), Pair(bb.width * 0.58f, bb.height * 0.42f))
        frame(b)
        shot("blindportrait-drawing", b)
        clickText(b, "Done")
        clickText(b, "I'm ready")
        frame(b)
        polyline(bb, *face(bb, 0.46f, 0.5f))
        frame(b)
        polyline(bb, Pair(bb.width * 0.4f, bb.height * 0.48f), Pair(bb.width * 0.42f, bb.height * 0.5f))
        frame(b)
        polyline(bb, Pair(bb.width * 0.52f, bb.height * 0.48f), Pair(bb.width * 0.54f, bb.height * 0.5f))
        frame(b)
        clickText(b, "Done")
        frame(b)
        shot("blindportrait-reveal", b)
        blind.pause().stop().destroy()

        // One Line Each: no handover pages; the cards switch, then naming and reveal.
        val one = open(OneLineEachActivity::class.java)
        val o = one.get()
        val ob = findBoard(o.window.decorView)!!
        shot("onelineeach-start", o)
        for (i in 0 until OneLineEachActivity.TOTAL_LINES) {
            val x = ob.width * (0.14f + (i % 6) * 0.06f)
            stroke(ob, x, ob.height * (0.3f + (i / 6) * 0.2f), x + ob.width * 0.05f, ob.height * (0.42f + (i / 6) * 0.2f))
            frame(o)
            if (i == 2) shot("onelineeach-drawing", o)
        }
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("the name dialog opens after twelve lines", dialog)
        dialog!!.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        frame(o)
        shot("onelineeach-reveal", o)
        one.pause().stop().destroy()
        // The prompt of the seeded round is a stored prompt; keep the list honest in the log.
        assertNotNull(Prompts.all.firstOrNull())
    }
}
