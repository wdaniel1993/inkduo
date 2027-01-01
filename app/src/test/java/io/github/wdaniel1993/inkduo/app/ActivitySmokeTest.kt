package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonster
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonsterCodec
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterGeometry
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPhase
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterState
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec
import android.widget.Button
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Opens every Activity on the JVM (Robolectric), lays the page out at tablet size and draws a
 * frame, plus a Folded Monster session saved on the real board in each phase. A crash in a field
 * initialiser or a broken restore path then fails CI before an APK reaches a tablet.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi") // the display matches the page the test lays out
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real pixels on the bitmap, so the frame can be checked
class ActivitySmokeTest {

    private val pageWidth = 1080
    private val pageHeight = 1440

    private val app: Application get() = RuntimeEnvironment.getApplication()

    @Test
    fun everyActivityOpensAndDrawsAFrame() {
        Store(app).clearSession(FoldedMonsterCodec.gameId)
        Store(app).addPicture(samplePicture())
        val pictureId = Store(app).loadGallery().first().id
        val launches = listOf(
            MenuActivity::class.java to Intent(),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "squiggle"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "ticTacToe"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "foldedMonster"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "dotsAndBoxes"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "paperSoccer"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "ultimate"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "sim"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "twoHalves"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "blindPortrait"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "oneLineEach"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "whatIsIt"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "growingMap"),
            RulesActivity::class.java to Intent().putExtra(RulesActivity.EXTRA_GAME, "bridgeBuilders2"),
            UltimateActivity::class.java to Intent(),
            SimActivity::class.java to Intent(),
            TwoHalvesActivity::class.java to Intent(),
            BlindPortraitActivity::class.java to Intent(),
            OneLineEachActivity::class.java to Intent(),
            WhatIsItActivity::class.java to Intent(),
            GrowingMapActivity::class.java to Intent(),
            BridgeActivity::class.java to Intent(),
            SquiggleActivity::class.java to Intent(),
            MonsterActivity::class.java to Intent(),
            TicTacToeActivity::class.java to Intent(),
            DotsAndBoxesActivity::class.java to Intent(),
            DotsAndBoxesActivity::class.java to Intent().putExtra(DotsAndBoxesActivity.EXTRA_QUICK, true),
            PaperSoccerActivity::class.java to Intent(),
            GalleryActivity::class.java to Intent(),
            PictureActivity::class.java to Intent().putExtra(PictureActivity.EXTRA_ID, pictureId),
        )
        for ((activityClass, intent) in launches) {
            openAndDraw(activityClass, intent, "${activityClass.simpleName}")
        }
    }

    @Test
    fun everySavedFoldedMonsterPhaseOpensAndDraws() {
        Store(app).clearSession(FoldedMonsterCodec.gameId)
        val area = monsterBoardArea()
        val states = monsterPhases(area)
        assertEquals(8, states.size)
        for ((name, state) in states) {
            Store(app).saveSession(Session(FoldedMonsterCodec.gameId, FoldedMonsterCodec.encode(state)))
            openAndDraw(MonsterActivity::class.java, Intent(), "Folded Monster at '$name'")
            assertTrue("the '$name' session was restored, not replaced by a fresh monster", MonsterActivity.lastRestored)
            // The saved session is on the same area as the real board, so it is restored, not ignored.
            val restored = FoldedMonsterCodec.decode(Store(app).loadSession(FoldedMonsterCodec.gameId)!!.state)
            assertEquals("the '$name' session is still the one on disk", state, restored)
        }
    }

    @Test
    fun gridScreensPlayWithLiftAndUndoOnly() {
        val store = Store(app)
        store.clearSession("ticTacToe")
        store.clearSession("dotsAndBoxes-6")
        store.clearSession("paperSoccer")
        store.clearSession("ultimate")
        store.clearSession("sim")
        for (activityClass in listOf(TicTacToeActivity::class.java, DotsAndBoxesActivity::class.java, PaperSoccerActivity::class.java, UltimateActivity::class.java, SimActivity::class.java)) {
            withLaidOutActivity(activityClass, Intent()) { activity ->
                val labels = visibleButtonLabels(activity.window.decorView)
                assertTrue("${activityClass.simpleName} offers Undo: $labels", "Undo" in labels)
                assertFalse("${activityClass.simpleName} has no Done button: $labels", "Done" in labels)
                assertFalse("${activityClass.simpleName} hides New game while playing: $labels", "New game" in labels)
            }
        }
    }

    @Test
    fun aFinishedGameOffersNewGame() {
        val store = Store(app)
        // The saved game has to sit on the board the screen really lays out, or it is refused.
        var boardArea: Area? = null
        withLaidOutActivity(TicTacToeActivity::class.java, Intent()) { activity ->
            val board = findBoard(activity.window.decorView) ?: error("no InkBoardView on the Tic Tac Toe screen")
            boardArea = Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        }
        val start = TicTacToe.start(GameOptions(boardArea!!))
        var s = start
        // A wins the top row: A (0,0), B (1,0), A (0,1), B (1,1), A (0,2).
        for ((row, col) in listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1, 0 to 2)) {
            s = TicTacToe.play(s, io.github.wdaniel1993.inkduo.games.tictactoe.Cell(row, col))
        }
        store.saveSession(Session("ticTacToe", TicTacToeCodec.encode(s)))
        try {
            withLaidOutActivity(TicTacToeActivity::class.java, Intent()) { activity ->
                val labels = visibleButtonLabels(activity.window.decorView)
                assertTrue("a finished game offers New game: $labels", "New game" in labels)
            }
        } finally {
            store.clearSession("ticTacToe")
        }
    }

    private fun <T : Activity> withLaidOutActivity(activityClass: Class<T>, intent: Intent, action: (Activity) -> Unit) {
        intent.setClass(app, activityClass)
        val controller = Robolectric.buildActivity(activityClass, intent).setup()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            val decor = controller.get().window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, pageWidth, pageHeight)
            shadowOf(Looper.getMainLooper()).idle()
            action(controller.get())
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun layoutZeroSizedOverlays(view: View) {
        if (view !is ViewGroup) return
        for (i in 0 until view.childCount) {
            val child = view.getChildAt(i)
            if (child is ViewGroup && child.childCount > 0 && child.width == 0 && child.height == 0 && child.visibility == View.VISIBLE) {
                child.measure(
                    View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
                )
                child.layout(0, 0, pageWidth, pageHeight)
            } else {
                layoutZeroSizedOverlays(child)
            }
        }
    }

    private fun visibleButtonLabels(view: View): List<String> {
        val out = ArrayList<String>()
        fun walk(v: View) {
            if (v.visibility != View.VISIBLE) return
            if (v is Button) out.add(v.text.toString())
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(view)
        return out
    }

    private fun <T : Activity> openAndDraw(activityClass: Class<T>, intent: Intent, what: String) {
        intent.setClass(app, activityClass)
        val controller = Robolectric.buildActivity(activityClass, intent).setup()
        try {
            val activity = controller.get()
            shadowOf(Looper.getMainLooper()).idle()
            val decor = activity.window.decorView
            // A few passes: a phase change in one layout can show a sheet that needs its own layout.
            repeat(4) {
                decor.requestLayout()
                decor.measure(
                    View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
                )
                decor.layout(0, 0, pageWidth, pageHeight)
                shadowOf(Looper.getMainLooper()).idle()
            }
            // Robolectric does not lay out a full-page overlay that became visible during a layout
            // pass; do what the next frame would do so the sheet is really on screen.
            layoutZeroSizedOverlays(decor)
            val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
            decor.draw(Canvas(bitmap))
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse("$what closed itself", activity.isFinishing)
            val dark = darkPixelCount(bitmap)
            assertTrue("$what drew a blank page ($dark dark pixels)", dark >= 10)
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    /** Text, buttons and ink are dark on the white page; a blank frame has none of them. */
    private fun darkPixelCount(bitmap: Bitmap): Int {
        var dark = 0
        for (y in 0 until bitmap.height step 4) {
            for (x in 0 until bitmap.width step 4) {
                val pixel = bitmap.getPixel(x, y)
                if ((Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3 < 128) dark++
            }
        }
        return dark
    }

    /** The board rectangle the Folded Monster screen really lays out, so the fixtures match it. */
    private fun monsterBoardArea(): Area {
        val controller = Robolectric.buildActivity(MonsterActivity::class.java, Intent().setClass(app, MonsterActivity::class.java)).setup()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            val decor = controller.get().window.decorView
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, pageWidth, pageHeight)
            shadowOf(Looper.getMainLooper()).idle()
            val board = findBoard(decor) ?: error("no InkBoardView on the Folded Monster screen")
            assertTrue("the board has a real size", board.width > 0 && board.height > 0)
            return Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        } finally {
            controller.pause().stop().destroy()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    private fun samplePicture(): GalleryPicture = GalleryPicture(
        id = 1L,
        game = "squiggle",
        title = "smoke",
        createdAt = 1L,
        width = 1080f,
        height = 1200f,
        layers = listOf(
            DrawnStroke(InkStyle.HEAVY, line(100f, 100f, 400f, 300f)),
            DrawnStroke(InkStyle.SOLID, line(400f, 300f, 700f, 200f)),
        ),
    )

    private fun line(x0: Float, y0: Float, x1: Float, y1: Float): Stroke =
        Stroke(listOf(InkPoint(x0, y0, 1f), InkPoint(x1, y1, 1f)))

    /** A stroke inside the zone of the part that is being drawn in [state]. */
    private fun strokeIn(state: MonsterState): List<Stroke> {
        val y = MonsterGeometry.band(state.partIndex, state.area.height).top + 20f
        return listOf(line(state.area.width * 0.2f, y, state.area.width * 0.6f, y + 40f))
    }

    /** Every phase a Folded Monster session can be saved in, including a finished second monster. */
    private fun monsterPhases(area: Area): List<Pair<String, MonsterState>> {
        val start = FoldedMonster.start(area)
        val afterHead = FoldedMonster.commitPart(start, strokeIn(start))
        val drawingBody = FoldedMonster.handOver(afterHead)
        val afterBody = FoldedMonster.commitPart(drawingBody, strokeIn(drawingBody))
        val drawingLegs = FoldedMonster.handOver(afterBody)
        val reveal = FoldedMonster.commitPart(drawingLegs, strokeIn(drawingLegs))
        val roundTwo = FoldedMonster.name(reveal, "first")
        return listOf(
            "drawing head" to start,
            "handover to body" to afterHead,
            "drawing body" to drawingBody,
            "handover to legs" to afterBody,
            "drawing legs" to drawingLegs,
            "reveal" to reveal,
            "round two handover" to roundTwo,
            "done" to finishMonster(roundTwo, "second"),
        )
    }

    private fun finishMonster(state: MonsterState, name: String): MonsterState {
        var s = state
        var guard = 0
        while (s.phase != MonsterPhase.REVEAL && guard++ < 10) {
            s = if (s.phase == MonsterPhase.HANDOVER) FoldedMonster.handOver(s) else FoldedMonster.commitPart(s, strokeIn(s))
        }
        return FoldedMonster.name(s, name)
    }
}
