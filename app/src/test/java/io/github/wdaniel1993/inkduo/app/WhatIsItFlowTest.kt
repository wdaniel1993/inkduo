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
import org.robolectric.shadows.ShadowAlertDialog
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
        assertTrue("a cover page opens the game before the first prompt", handoverVisible(activity))
        val prompts = activity.currentPictures.map { it.prompt }
        assertEquals("four different prompts per game", 4, prompts.toSet().size)
        val coverText = allText(activity)
        assertTrue("cover title", coverText.contains(activity.getString(R.string.whatisit_cover_title, Ui.playerName(activity, 0))))
        assertTrue("cover line", coverText.contains(activity.getString(R.string.whatisit_cover_line, Ui.playerName(activity, 1))))
        for (p in prompts) assertFalse("the cover page hides every prompt: $p", coverText.contains(p))
        val board = findBoard(activity)
        for (turn in 0 until WhatIsItRules.TURNS) {
            assertEquals(turn, activity.currentTurn)
            if (turn == 0 || WhatIsItRules.needsHandover(turn)) {
                assertTrue("cover/handover before turn $turn", handoverVisible(activity))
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
        // Play again (on the last reveal page): the cover page comes back before any prompt.
        repeat(3) {
            clickText(activity, activity.getString(R.string.telephone_next))
            frame(activity)
        }
        clickText(activity, activity.getString(R.string.reveal_play_again))
        frame(activity)
        assertTrue("Play again shows the cover first", handoverVisible(activity))
        val againText = allText(activity)
        assertTrue("Play again cover title", againText.contains(activity.getString(R.string.whatisit_cover_title, Ui.playerName(activity, 0))))
        assertTrue("Play again cover line", againText.contains(activity.getString(R.string.whatisit_cover_line, Ui.playerName(activity, 1))))
        for (p in prompts) assertFalse("Play again hides prompts until ready: $p", againText.contains(p))
        clickText(activity, activity.getString(R.string.button_ready))
        frame(activity)
        assertFalse(handoverVisible(activity))
        assertTrue("after ready the new prompt shows", allText(activity).contains(activity.currentPictures[0].prompt))
        // PNG and backup round trip for the four pictures.
        assertEquals(4, io.github.wdaniel1993.inkduo.core.data.Backup.decode(io.github.wdaniel1993.inkduo.core.data.Backup.encode(gallery))?.size)
        c.pause().stop().destroy()
    }

    @Test
    fun restartFromTheMenuShowsTheCoverAgain() {
        val c = open()
        val a = c.get()
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        stroke(findBoard(a), 0)
        frame(a)
        clickText(a, a.getString(R.string.button_done))
        frame(a)
        assertTrue("turn 2 handover", handoverVisible(a))
        // Handover menu (≡) -> Restart -> confirm.
        clickText(a, "≡")
        frame(a)
        val items = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("game menu opens", items)
        shadowOf(items).clickOnItem(0)
        shadowOf(Looper.getMainLooper()).idle()
        val confirm = ShadowAlertDialog.getLatestAlertDialog()
        assertNotNull("restart asks first", confirm)
        confirm.getButton(android.content.DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        frame(a)
        assertEquals("restart returns to the start", 0, a.currentTurn)
        assertTrue("after Restart the cover page shows again", handoverVisible(a))
        val texts = allText(a)
        assertTrue("Restart cover title", texts.contains(a.getString(R.string.whatisit_cover_title, Ui.playerName(a, 0))))
        assertTrue("Restart cover line", texts.contains(a.getString(R.string.whatisit_cover_line, Ui.playerName(a, 1))))
        for (p in a.currentPictures.map { it.prompt }) assertFalse("Restart hides prompts until ready: $p", texts.contains(p))
        assertTrue("restart clears the drawing", a.currentPictures.all { it.drawing.isEmpty() })
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
        assertTrue("prompt shows after ready", allText(a).contains(a.currentPictures[0].prompt))
        c.pause().stop().destroy()
    }

    @Test
    fun drawingStopsAtTenLinesAndTheGuessHasNoLimitAtActivityLevel() {
        val c = open()
        val a = c.get()
        clickText(a, a.getString(R.string.button_ready))
        frame(a)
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
            // A fresh start (turn 0) or a changed-hands turn opens behind a page first.
            if (turn == 0 || WhatIsItRules.needsHandover(turn)) {
                clickText(activity, activity.getString(R.string.button_ready))
                frame(activity)
            }
            if (WhatIsItRules.kind(turn) == 0) {
                assertTrue("after ready the drawing prompt shows on turn $turn", allText(activity).contains(activity.currentPictures[WhatIsItRules.picture(turn)].prompt))
            }
            stroke(findBoard(activity), turn)
            frame(activity)
            // Leave without Done: close the app in the middle of the turn and reopen it.
            c.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
            c = open()
            activity = c.get()
            assertEquals("reopens at turn $turn", turn, activity.currentTurn)
            // Reopening any turn shows a page first (cover before turn 0, handover for a drawing
            // or guess whose player needs the tablet): no prompt shows before the button.
            assertTrue("a cover/handover page comes back before turn $turn", handoverVisible(activity))
            if (WhatIsItRules.kind(turn) == 0) {
                val texts = allText(activity)
                for (p in activity.currentPictures.map { it.prompt }) {
                    assertFalse("no prompt before ready after reopening turn $turn: $p", texts.contains(p))
                }
            }
            clickText(activity, activity.getString(R.string.button_ready))
            frame(activity)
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
            v.visibility == View.VISIBLE && ((v is android.widget.TextView && v.text.toString() == label) || v.contentDescription?.toString() == label)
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
