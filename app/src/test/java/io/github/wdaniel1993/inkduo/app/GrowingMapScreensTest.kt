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
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Store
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
import org.robolectric.shadows.ShadowAlertDialog
import java.io.File
import java.io.FileOutputStream

/**
 * Growing Map screens: the coast, a place from a prompt, the rumour strip, the answering place
 * with the rumour at the top and the number beside the finished place, the naming dialog, the
 * reveal picture and the picture page with "Keep growing", plus the rule card.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class GrowingMapScreensTest {

    protected val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir: File get() = File("build/screens").apply { mkdirs() }
    protected open val realWidthDp: Float? = null
    protected open val prefix: String get() = "growingmap-"
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
        prefs.putBoolean("rules_seen_" + GrowingMapActivity.GAME_ID, true)
        prefs.commit()
        Store(app).clearSession(GrowingMapActivity.GAME_ID)
        Store(app).clearGallery()
    }

    @Test
    fun growingMapScreensFit() {
        val c = Robolectric.buildActivity(GrowingMapActivity::class.java).setup()
        val a = c.get()
        frame(a)
        val board = findBoard(a.window.decorView)!!
        // The coast: one closed line around the island.
        coast(a, board)
        frame(a)
        shot("${prefix}coast", a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        // The first place, from a prompt.
        drawPlaceAt(a, board, 0)
        frame(a)
        shot("${prefix}place", a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        // The rumour, written on the ruled strip below the map.
        rumourText(a, board, 0.86f, 0)
        frame(a)
        shot("${prefix}rumour", a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        // Owl's answering place: Fox's rumour at the top, place 1 numbered.
        drawPlaceAt(a, board, 1)
        frame(a)
        shot("${prefix}answering", a)
        // Places 2 to 8, each a place and a rumour.
        for (place in 1 until 8) {
            clickText(a, a.getString(R.string.button_done))
            frame(a)
            rumourText(a, board, 0.86f - 0.003f * place, place)
            frame(a)
            clickText(a, a.getString(R.string.button_done))
            frame(a)
            if (place == 2) {
                // The header menu's "Read rumours": every rumour so far with the number of its place.
                clickText(a, "≡")
                shadowOf(Looper.getMainLooper()).idle()
                val menu = ShadowAlertDialog.getLatestAlertDialog()
                assertTrue("the game menu opens", menu != null)
                assertEquals("Read rumours sits in the menu", a.getString(R.string.map_read_rumours), menu!!.listView.adapter.getItem(2).toString())
                shadowOf(menu).clickOnItem(2)
                shadowOf(Looper.getMainLooper()).idle()
                val rumours = ShadowAlertDialog.getLatestAlertDialog()
                assertTrue("Read rumours opens", rumours != null && rumours != menu)
                frame(a)
                shotDialog("${prefix}rumours", a, rumours!!)
                assertEquals("three places have a rumour so far", 3, dialogRumourCount(rumours))
                rumours.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
                shadowOf(Looper.getMainLooper()).idle()
                frame(a)
                // The pen comes back after the dialog: the next place's first stroke is taken.
                drawPlaceAt(a, board, place + 1)
                frame(a)
            } else if (place < 7) {
                drawPlaceAt(a, board, place + 1)
            }
        }
        // The eighth place is drawn and rumoured: the naming dialog.
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        assertTrue("the naming dialog opens", dialog != null)
        shotDialog("${prefix}naming", a, dialog!!)
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        frame(a)
        shot("${prefix}reveal", a)
        c.pause().stop().destroy()

        val gallery = awaitGallery()
        val picture = gallery.firstOrNull()
        assertTrue("the map was saved to the gallery", picture != null)
        val pc = Robolectric.buildActivity(
            PictureActivity::class.java,
            Intent(app, PictureActivity::class.java).putExtra(PictureActivity.EXTRA_ID, picture!!.id),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(pc.get())
        shot("${prefix}picture", pc.get())
        pc.pause().stop().destroy()

        val rc = Robolectric.buildActivity(
            RulesActivity::class.java,
            Intent().putExtra(RulesActivity.EXTRA_GAME, GrowingMapActivity.GAME_ID),
        ).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(rc.get())
        shot("${prefix}rule", rc.get())
        rc.pause().stop().destroy()
    }

    // ---------- drawing helpers ----------

    private fun coast(activity: Activity, board: InkBoardView) {
        val bw = board.width.toFloat()
        val bh = board.height.toFloat()
        val pts = listOf(
            0.08f to 0.14f, 0.3f to 0.09f, 0.6f to 0.1f, 0.9f to 0.16f, 0.93f to 0.45f,
            0.88f to 0.7f, 0.62f to 0.76f, 0.32f to 0.73f, 0.09f to 0.55f, 0.08f to 0.14f,
        ).map { (fx, fy) -> bw * fx to bh * fy }
        polyline(activity, board, pts)
    }

    /** One pen stroke through every point: down, moves, up. */
    private fun polyline(activity: Activity, board: InkBoardView, pts: List<Pair<Float, Float>>) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, pts.first().first, pts.first().second, 0)
        board.dispatchTouchEvent(down); down.recycle()
        for (i in 1 until pts.size) {
            val move = MotionEvent.obtain(1000L, 1000L + 10L * i, MotionEvent.ACTION_MOVE, pts[i].first, pts[i].second, 0)
            board.dispatchTouchEvent(move); move.recycle()
        }
        val up = MotionEvent.obtain(1000L, 1000L + 10L * pts.size, MotionEvent.ACTION_UP, pts.last().first, pts.last().second, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
        frame(activity)
    }

    /** Eight places on a 4 x 2 grid inside the coast, each a different little drawing. */
    private fun drawPlaceAt(activity: Activity, board: InkBoardView, place: Int) {
        val xs = floatArrayOf(0.14f, 0.36f, 0.58f, 0.78f)
        val ys = floatArrayOf(0.18f, 0.44f)
        val bw = board.width.toFloat()
        val bh = board.height.toFloat()
        val x = bw * xs[place % 4]
        val y = bh * ys[place / 4]
        val s = minOf(bw, bh) * 0.12f
        when (place % 8) {
            0 -> { // a house
                stroke(activity, board, x, y + s * 0.35f, x + s * 0.35f, y)
                stroke(activity, board, x + s * 0.35f, y, x + s * 0.7f, y + s * 0.35f)
                stroke(activity, board, x, y + s * 0.35f, x, y + s * 0.8f)
                stroke(activity, board, x + s * 0.7f, y + s * 0.35f, x + s * 0.7f, y + s * 0.8f)
                stroke(activity, board, x, y + s * 0.8f, x + s * 0.7f, y + s * 0.8f)
            }
            1 -> { // a strange tree
                stroke(activity, board, x + s * 0.35f, y + s * 0.3f, x + s * 0.35f, y + s * 0.9f)
                polyline(activity, board, circlePoints(x + s * 0.35f, y + s * 0.25f, s * 0.32f, 16))
            }
            2 -> { // a tower
                stroke(activity, board, x + s * 0.2f, y + s * 0.15f, x + s * 0.5f, y)
                stroke(activity, board, x + s * 0.5f, y, x + s * 0.8f, y + s * 0.15f)
                stroke(activity, board, x + s * 0.22f, y + s * 0.15f, x + s * 0.22f, y + s * 0.85f)
                stroke(activity, board, x + s * 0.78f, y + s * 0.15f, x + s * 0.78f, y + s * 0.85f)
                stroke(activity, board, x + s * 0.22f, y + s * 0.85f, x + s * 0.78f, y + s * 0.85f)
            }
            3 -> { // a boat with a mast
                stroke(activity, board, x + s * 0.05f, y + s * 0.65f, x + s * 0.85f, y + s * 0.65f)
                stroke(activity, board, x + s * 0.12f, y + s * 0.65f, x + s * 0.24f, y + s * 0.9f)
                stroke(activity, board, x + s * 0.78f, y + s * 0.65f, x + s * 0.66f, y + s * 0.9f)
                stroke(activity, board, x + s * 0.24f, y + s * 0.9f, x + s * 0.66f, y + s * 0.9f)
                stroke(activity, board, x + s * 0.45f, y + s * 0.65f, x + s * 0.45f, y + s * 0.12f)
            }
            4 -> { // a well with a roof
                polyline(activity, board, circlePoints(x + s * 0.38f, y + s * 0.62f, s * 0.26f, 14))
                stroke(activity, board, x + s * 0.1f, y + s * 0.36f, x + s * 0.38f, y + s * 0.12f)
                stroke(activity, board, x + s * 0.38f, y + s * 0.12f, x + s * 0.66f, y + s * 0.36f)
            }
            5 -> { // a mountain with a path
                stroke(activity, board, x, y + s * 0.8f, x + s * 0.4f, y + s * 0.1f)
                stroke(activity, board, x + s * 0.4f, y + s * 0.1f, x + s * 0.8f, y + s * 0.8f)
                stroke(activity, board, x + s * 0.4f, y + s * 0.1f, x + s * 0.46f, y + s * 0.34f)
            }
            6 -> { // a lighthouse with rays
                stroke(activity, board, x + s * 0.3f, y + s * 0.2f, x + s * 0.3f, y + s * 0.85f)
                stroke(activity, board, x + s * 0.55f, y + s * 0.2f, x + s * 0.55f, y + s * 0.85f)
                stroke(activity, board, x + s * 0.25f, y + s * 0.2f, x + s * 0.6f, y + s * 0.2f)
                stroke(activity, board, x + s * 0.62f, y + s * 0.05f, x + s * 0.85f, y - s * 0.08f)
                stroke(activity, board, x + s * 0.62f, y + s * 0.25f, x + s * 0.88f, y + s * 0.2f)
            }
            else -> { // a bridge over a river
                stroke(activity, board, x, y + s * 0.45f, x + s * 0.85f, y + s * 0.45f)
                stroke(activity, board, x + s * 0.15f, y + s * 0.45f, x + s * 0.15f, y + s * 0.85f)
                stroke(activity, board, x + s * 0.7f, y + s * 0.45f, x + s * 0.7f, y + s * 0.85f)
                stroke(activity, board, x - s * 0.05f, y + s * 0.9f, x + s * 0.9f, y + s * 0.9f)
            }
        }
    }

    private fun circlePoints(cx: Float, cy: Float, r: Float, n: Int): List<Pair<Float, Float>> =
        (0..n).map { i ->
            val a = 2.0 * Math.PI * i / n
            (cx + r * kotlin.math.cos(a).toFloat()) to (cy + r * kotlin.math.sin(a).toFloat())
        }

    /** Handwritten words on the strip: one cursive line with looped letters and gaps between words. */
    private fun rumourText(activity: Activity, board: InkBoardView, fy: Float, place: Int) {
        val bw = board.width.toFloat()
        val bh = board.height.toFloat()
        val y = bh * fy
        val words = IntArray(2 + place % 3) { i -> 3 + ((place * 7 + i * 5) % 6) }
        val pts = ArrayList<Pair<Float, Float>>()
        var x = bw * 0.11f
        val unit = bw * 0.0165f
        for ((w, len) in words.withIndex()) {
            for (i in 0 until len) {
                val tall = (i == 0 && w != 2) || i == len - 1
                val up = bh * if (tall) 0.047f else 0.023f
                // A looped cursive letter: up the left side, over the bowl and down to the line.
                pts.add(x to y)
                pts.add(x + unit * 0.10f to y - up * 0.45f)
                pts.add(x + unit * 0.28f to y - up)
                pts.add(x + unit * 0.50f to y - up * 0.88f)
                pts.add(x + unit * 0.68f to y - up * 0.38f)
                pts.add(x + unit * 0.78f to y)
                pts.add(x + unit * 0.90f to y - up * 0.18f)
                pts.add(x + unit to y)
                x += unit * 1.04f
            }
            x += bw * 0.024f
        }
        polyline(activity, board, pts)
    }

    private fun stroke(activity: Activity, board: InkBoardView, x0: Float, y0: Float, x1: Float, y1: Float) {
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, (y0 + y1) / 2f, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
        frame(activity)
    }

    // ---------- helpers ----------

    private fun shot(name: String, activity: Activity) {
        frame(activity)
        val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp = realWidthDp)
        assertTrue("$name muss passen: $issues", issues.isEmpty())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "$name.png")).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
    }

    /** A dialog is its own window: draw it centred over the screen it opened on. */
    private fun shotDialog(name: String, activity: Activity, dialog: android.app.AlertDialog) {
        val dialogIssues = LayoutAudit.check("dialog:$name", dialog.window!!.decorView, realWidthDp = realWidthDp)
        assertTrue("dialog $name muss passen: $dialogIssues", dialogIssues.isEmpty())
        // The screen behind the dialog is UI too: the naming step's own buttons must fit as well.
        // (The "Benennen" button was cut to "Benenne" at 360 dp because this audit only looked at
        // the dialog window and never at the screen it opened on.)
        frame(activity)
        val behindIssues = LayoutAudit.check("$name (behind)", activity.window.decorView, realWidthDp = realWidthDp)
        assertTrue("screen behind dialog $name muss passen: $behindIssues", behindIssues.isEmpty())
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        activity.window.decorView.draw(canvas)
        val decor = dialog.window!!.decorView
        val dw = w - 160
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST),
        )
        val dh = maxOf(1, decor.measuredHeight)
        decor.layout(0, 0, dw, dh)
        canvas.save()
        canvas.translate((w - dw) / 2f, (h - dh) / 2f)
        decor.draw(canvas)
        canvas.restore()
        FileOutputStream(File(outDir, "$name.png")).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
    }

    private fun findBoard(root: View): InkBoardView? {
        if (root is InkBoardView) return root
        if (root is ViewGroup) for (i in 0 until root.childCount) findBoard(root.getChildAt(i))?.let { return it }
        return null
    }

    /** How many rumours the "Read rumours" dialog lists (one handwriting view per rumour). */
    private fun dialogRumourCount(dialog: android.app.AlertDialog): Int {
        var n = 0
        fun walk(v: View) {
            if (v is RumourBannerView) n++
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(dialog.window!!.decorView)
        return n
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

    private fun awaitGallery(): List<GalleryPicture> {
        for (i in 0 until 150) {
            val g = Store(app).loadGallery()
            if (g.isNotEmpty()) return g
            Thread.sleep(30)
        }
        return Store(app).loadGallery()
    }
}
