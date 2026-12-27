package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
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
import java.time.Duration

/** German dialogs at phone size, audited like the screens: the naming dialog and the restart confirm. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "de-rDE-w360dp-h800dp-480dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GermanDialogsPhoneTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val outDir = File("build/screens-de-360").apply { mkdirs() }
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", 0).edit().clear().commit()
        Store(app).clearSession("squiggle")
        Store(app).clearSession("twoHalves")
        Store(app).clearGallery()
    }

    @Test
    fun theGermanNamingDialogFitsAtPhoneSize() {
        val c = open(MenuActivity::class.java)
        try {
            val activity = c.get()
            val input = Design.dialogField(activity).apply { setText(activity.getString(R.string.squiggle_untitled)) }
            val naming = GameDialogs.alert(
                null,
                AlertDialog.Builder(activity).setTitle(R.string.squiggle_title_prompt)
                    .setView(Design.wrapDialogField(activity, input)).setCancelable(false),
                positive = R.string.button_ok, neutral = R.string.button_skip, negative = R.string.button_cancel,
            )
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("die drei Knöpfe: OK, Überspringen, Abbrechen", listOf("Abbrechen", "OK", "Überspringen"), buttonTexts(naming).sorted())
            shotDialog("de-360-squiggle-name", activity, naming)
            naming.dismiss()
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun theGermanRestartConfirmFitsAtPhoneSize() {
        val c = open(MenuActivity::class.java)
        try {
            val activity = c.get()
            val confirm = GameDialogs.alert(
                null,
                AlertDialog.Builder(activity).setMessage(R.string.restart_confirm).setCancelable(true),
                positive = R.string.menu_restart, negative = R.string.button_cancel,
            )
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(listOf("Abbrechen", "Neustart"), buttonTexts(confirm).sorted())
            shotDialog("de-360-restart-confirm", activity, confirm)
            confirm.dismiss()
            shadowOf(Looper.getMainLooper()).idle()
        } finally {
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun buttonTexts(dialog: AlertDialog): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is Button) out.add(v.text.toString())
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(dialog.window!!.decorView)
        return out
    }

    private fun shotDialog(name: String, activity: Activity, dialog: AlertDialog) {
        val decor = dialog.window!!.decorView
        dialog.listView?.let { list ->
            val lp = list.layoutParams
            if (lp != null) {
                lp.height = LayoutParams.WRAP_CONTENT
                list.layoutParams = lp
            }
        }
        val dw = w - 80
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(dw, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.AT_MOST),
        )
        val dh = maxOf(1, decor.measuredHeight)
        decor.layout(0, 0, dw, dh)
        val issues = LayoutAudit.check("de:$name", decor, realWidthDp = 360f)
        assertTrue("$name muss aufs Telefon passen: $issues", issues.isEmpty())
        frame(activity)
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        activity.window.decorView.draw(canvas)
        canvas.save()
        canvas.translate((w - dw) / 2f, (h - dh) / 2f)
        decor.draw(canvas)
        canvas.restore()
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
            if (v is Button && (v.text.toString() == label || v.contentDescription?.toString() == label)) {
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
