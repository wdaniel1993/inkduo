package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.data.WhatIsItRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WhatIsItFlowTest {

    private val app get() = RuntimeEnvironment.getApplication()
    private val w get() = app.resources.displayMetrics.widthPixels
    private val h get() = app.resources.displayMetrics.heightPixels

    @Before
    fun clean() {
        app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit().clear().commit()
        val store = Store(app)
        store.clearSession("whatIsIt")
        store.clearSession("pictureTelephone")
        store.clearGallery()
    }

    @Test
    fun eightTurnsFourPicturesPrivacyAndLabelsFromTheTurnList() {
        val c = open()
        val activity = c.get()
        assertEquals(0, activity.currentTurn)
        assertFalse("the game starts directly with Fox drawing (no handover)", handoverVisible(activity))
        val prompts = activity.currentPictures.map { it.prompt }
        assertEquals("four different prompts per game", 4, prompts.toSet().size)
        val board = findBoard(activity)
        for (turn in 0 until WhatIsItRules.TURNS) {
            assertEquals(turn, activity.currentTurn)
            if (WhatIsItRules.needsHandover(turn)) {
                assertTrue("handover before turn $turn", handoverVisible(activity))
                val handText = allText(activity)
                for (p in prompts) assertFalse("handover leaks no prompt: $p", handText.contains(p))
                clickText(activity, activity.getString(R.string.button_ready))
                frame(activity)
            } else {
                assertFalse("no handover at turn $turn", handoverVisible(activity))
            }
            assertFalse("handover hidden while playing turn $turn", handoverVisible(activity))
            val kind = WhatIsItRules.kind(turn)
            val pic = WhatIsItRules.picture(turn)
            val texts = allText(activity)
            if (kind == 0) {
                assertTrue("drawing turn $turn shows its own prompt", texts.contains(prompts[pic]))
                for (j in 0 until 4) if (j != pic) assertFalse("prompt $j must not be shown on turn $turn", texts.contains(prompts[j]))
            } else {
                for (j in 0 until 4) assertFalse("guessing turn $turn hides every prompt (leaked ${prompts[j]})", texts.contains(prompts[j]))
                assertTrue("guessing turn shows the guess line", texts.contains(activity.getString(R.string.telephone_guess_line)))
            }
            stroke(board, turn)
            frame(activity)
            if (kind == 1) assertTrue("the written guess is on picture $pic", activity.currentPictures[pic].guess.isNotEmpty())
            clickText(activity, activity.getString(R.string.button_done))
            frame(activity)
        }
        assertEquals(8, activity.currentTurn)
        val gallery = awaitGallery(4)
        assertEquals("four pictures saved", 4, gallery.size)
        assertEquals(prompts.toSet(), gallery.map { it.title }.toSet())
        assertTrue("gallery pictures carry the new game id", gallery.all { it.game == WhatIsItActivity.GAME_ID })
        for (i in 0 until 4) {
            val pic = gallery.first { it.title == prompts[i] }
            val drawer = WhatIsItRules.stagePlayer(i, 0)
            val guesser = WhatIsItRules.stagePlayer(i, 1)
            assertTrue("picture $i: nobody guesses their own drawing", drawer != guesser)
            assertEquals(
                "picture $i captions from the turn list",
                listOf(
                    activity.getString(R.string.telephone_step_draw, Ui.playerName(activity, drawer)),
                    activity.getString(R.string.telephone_step_guess, Ui.playerName(activity, guesser)),
                ),
                pic.labels,
            )
            assertEquals("picture $i has drawing and guess bands", 2, pic.labels.size)
        }
        // The reveal shows the real prompt as the title.
        assertTrue("the end shows the real prompt", allText(activity).contains(prompts[0]))
        // PNG and backup round trip for the four pictures.
        assertEquals(4, io.github.wdaniel1993.inkduo.core.data.Backup.decode(io.github.wdaniel1993.inkduo.core.data.Backup.encode(gallery))?.size)
        c.pause().stop().destroy()
    }

    @Test
    fun drawingStopsAtTenLinesAndTheGuessHasNoLimitAtActivityLevel() {
        val c = open()
        val a = c.get()
        val board = findBoard(a)
        // Fox draws 12 strokes: the drawing stops at ten lines.
        for (i in 0 until 12) {
            stroke(board, i)
            frame(a)
        }
        assertEquals("the drawing is capped at ten lines", 10, a.currentPictures[0].drawing.size)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        // Owl guesses with 12 strokes: no line limit for the handwritten guess.
        assertTrue(a.currentPictures[0].drawing.isNotEmpty())
        for (i in 0 until 12) {
            stroke(board, i)
            frame(a)
        }
        assertEquals("the guess takes all twelve strokes", 12, a.currentPictures[0].guess.size)
        c.pause().stop().destroy()
    }

    @Test
    fun theGameCanBeLeftAndContinuedAtEveryStep() {
        var c = open()
        var activity = c.get()
        for (turn in 0 until WhatIsItRules.TURNS) {
            activity = c.get()
            assertEquals(turn, activity.currentTurn)
            if (WhatIsItRules.needsHandover(turn)) {
                clickText(activity, activity.getString(R.string.button_ready))
                frame(activity)
            }
            stroke(findBoard(activity), turn)
            frame(activity)
            // Leave without Done: close the app in the middle of the turn and reopen it.
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
            c = open()
            activity = c.get()
            assertEquals("reopens at turn $turn", turn, activity.currentTurn)
            if (WhatIsItRules.needsHandover(turn)) {
                assertTrue("handover page comes back before turn $turn", handoverVisible(activity))
                clickText(activity, activity.getString(R.string.button_ready))
                frame(activity)
            } else {
                assertFalse("same player continues without handover at turn $turn", handoverVisible(activity))
            }
            val pic = WhatIsItRules.picture(turn)
            if (WhatIsItRules.kind(turn) == 0) {
                assertTrue("half-drawn picture $pic is back", activity.currentPictures[pic].drawing.isNotEmpty())
            } else {
                assertTrue("half-written guess $pic is back", activity.currentPictures[pic].guess.isNotEmpty())
            }
            clickText(activity, activity.getString(R.string.button_done))
            frame(activity)
        }
        assertEquals(8, activity.currentTurn)
        val gallery = awaitGallery(4)
        assertEquals(4, gallery.size)
        c.pause().stop().destroy()
    }

    // ---------- helpers ----------

    private fun open(): ActivityController<WhatIsItActivity> {
        val c = Robolectric.buildActivity(WhatIsItActivity::class.java).setup()
        val a = c.get()
        frame(a)
        clickNothing(a)
        return c
    }

    private fun clickNothing(activity: Activity) {
        frame(activity)
    }

    private fun find(v: View, pred: (View) -> Boolean): View? {
        if (pred(v)) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i), pred)?.let { return it }
        return null
    }

    private fun findBoard(activity: Activity): InkBoardView = find(activity.window.decorView) { it is InkBoardView } as InkBoardView

    private fun allText(activity: Activity): String {
        val out = StringBuilder()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is android.widget.TextView) out.append(v.text).append(' ')
            if (v.contentDescription != null) out.append(v.contentDescription).append(' ')
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(activity.window.decorView)
        return out.toString()
    }

    private fun handoverVisible(activity: Activity): Boolean {
        fun walk(v: View): Boolean {
            if (v is HandoverView && v.visibility == View.VISIBLE) return true
            if (v is ViewGroup) for (i in 0 until v.childCount) if (walk(v.getChildAt(i))) return true
            return false
        }
        return walk(activity.window.decorView)
    }

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun clickText(activity: Activity, label: String) {
        val found = find(activity.window.decorView) { v ->
            v.visibility == View.VISIBLE && ((v is Button && v.text.toString() == label) || v.contentDescription?.toString() == label)
        }
        assertNotNull("button $label", found)
        found!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun stroke(board: InkBoardView, index: Int) {
        val bw = board.width.toFloat().coerceAtLeast(100f)
        val bh = board.height.toFloat().coerceAtLeast(100f)
        val y = bh * (0.16f + 0.03f * index)
        val x0 = bw * 0.15f
        val x1 = bw * 0.55f
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, y, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun awaitGallery(expected: Int): List<GalleryPicture> {
        for (i in 0 until 150) {
            val g = Store(app).loadGallery()
            if (g.size >= expected) return g
            Thread.sleep(30)
        }
        return Store(app).loadGallery()
    }
}
