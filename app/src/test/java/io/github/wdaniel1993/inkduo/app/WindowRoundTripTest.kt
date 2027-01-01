package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import io.github.wdaniel1993.inkduo.core.data.BlindPortraitCodec
import io.github.wdaniel1993.inkduo.core.data.GrowingMapCodec
import io.github.wdaniel1993.inkduo.core.data.GrowingMapSnapshot
import io.github.wdaniel1993.inkduo.core.data.MapPlace
import io.github.wdaniel1993.inkduo.core.data.MapStep
import io.github.wdaniel1993.inkduo.core.data.OneLineEachCodec
import io.github.wdaniel1993.inkduo.core.data.OneLineSnapshot
import io.github.wdaniel1993.inkduo.core.data.PortraitSnapshot
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesCodec
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesSnapshot
import io.github.wdaniel1993.inkduo.core.data.WhatIsItCodec
import io.github.wdaniel1993.inkduo.core.data.WhatIsItPicture
import io.github.wdaniel1993.inkduo.core.data.WhatIsItSnapshot
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.BoardFit
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.GameOptions
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.Pt
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonster
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonsterCodec
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPhase
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleet
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetCodec
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkMove
import io.github.wdaniel1993.inkduo.games.sprouts.SproutLine
import io.github.wdaniel1993.inkduo.games.sprouts.Sprouts
import io.github.wdaniel1993.inkduo.games.sprouts.SproutsCodec
import io.github.wdaniel1993.inkduo.games.squiggle.Squiggle
import io.github.wdaniel1993.inkduo.games.squiggle.SquiggleCodec
import io.github.wdaniel1993.inkduo.games.tictactoe.Cell
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToe
import io.github.wdaniel1993.inkduo.games.tictactoe.TicTacToeCodec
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
import kotlin.math.hypot

/**
 * The activity round trip of v0.7.0's window rule (final review, minor 7): per game a save is
 * opened on the big page, closed (the save flushed), opened on a smaller window of another shape,
 * closed, and opened on the big page again. Nothing of the drawing may be further than 1 px from
 * where it was shown on the first big page — and the save made on the small window must keep the
 * rectangle the drawing was fitted into, never the small window's own shape (that is what wore
 * the Together drawings down: every window change shrank them a little more).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1080dp-h1440dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WindowRoundTripTest {

    private val app get() = RuntimeEnvironment.getApplication()

    /** The tablet page of the qualifier and a smaller window of another shape (same orientation). */
    private val big = 1080 to 1440
    private val small = 800 to 1000

    /** The rectangle the seeded saves were drawn on: another shape than either page's board. */
    private val seedArea = Area(0f, 0f, 900f, 1100f)

    /** A line across the seeded board, well inside it. */
    private val seedLine = Stroke(listOf(InkPoint(120f, 200f, 1f), InkPoint(500f, 640f, 1f), InkPoint(780f, 900f, 1f)))

    private val games = listOf(
        "twoHalves", "oneLineEach", "blindPortrait", "whatIsIt", "squiggle",
        "foldedMonster", "growingMap", "ticTacToe", "ticTacToe-owl", "sinkFleet", "sinkFleet-owl", "sprouts", "sprouts-owl",
    )

    @Before
    fun clean() {
        val p = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE).edit()
        for (game in games) {
            p.putBoolean("rules_seen_$game", true)
            p.putBoolean("example_done_$game", true)
        }
        p.commit()
        for (game in games) Store(app).clearSession(game)
    }

    // ---------- Together games ----------

    @Test
    fun aTwoHalvesDrawingIsWhereItWasAfterASmallerWindowAndBack() {
        Store(app).saveSession(
            Session(
                TwoHalvesActivity.GAME_ID,
                TwoHalvesCodec.encode(TwoHalvesSnapshot("Two cats", 0, listOf(listOf(seedLine)), 1, 0, seedArea)),
            ),
        )
        var c = openAt(TwoHalvesActivity::class.java, big)
        val shownBig = boardOf(c.get()).strokes().single().stroke.points
        val fittedBig = BoardFit.between(seedArea, boardArea(c.get())).map(seedArea)
        close(c)
        assertTrue("the save keeps the fitted rectangle, not the big board", twoHalvesArea().isCloseTo(fittedBig, 0.5f))

        c = openAt(TwoHalvesActivity::class.java, small)
        val smallBoard = boardArea(c.get())
        val fittedSmall = BoardFit.between(fittedBig, smallBoard).map(fittedBig)
        close(c)
        val afterSmall = twoHalvesArea()
        assertTrue("the save keeps the fitted rectangle, not the small board: $afterSmall vs $fittedSmall", afterSmall.isCloseTo(fittedSmall, 0.5f))
        assertFalse("it is not the whole small board ($smallBoard)", afterSmall.isCloseTo(smallBoard, 1f))

        c = openAt(TwoHalvesActivity::class.java, big)
        assertMoved(1f, shownBig, boardOf(c.get()).strokes().single().stroke.points, "Two Halves back on the big page")
        close(c)
    }

    @Test
    fun aOneLineEachDrawingIsWhereItWasAfterASmallerWindowAndBack() {
        Store(app).saveSession(
            Session(OneLineEachActivity.GAME_ID, OneLineEachCodec.encode(OneLineSnapshot("A ship", listOf(seedLine), seedArea))),
        )
        var c = openAt(OneLineEachActivity::class.java, big)
        val shownBig = boardOf(c.get()).strokes().single().stroke.points
        val fittedBig = BoardFit.between(seedArea, boardArea(c.get())).map(seedArea)
        close(c)
        assertTrue("the save keeps the fitted rectangle, not the big board", oneLineArea().isCloseTo(fittedBig, 0.5f))

        c = openAt(OneLineEachActivity::class.java, small)
        val smallBoard = boardArea(c.get())
        val fittedSmall = BoardFit.between(fittedBig, smallBoard).map(fittedBig)
        close(c)
        val afterSmall = oneLineArea()
        assertTrue("the save keeps the fitted rectangle, not the small board", afterSmall.isCloseTo(fittedSmall, 0.5f))
        assertFalse("it is not the whole small board", afterSmall.isCloseTo(smallBoard, 1f))

        c = openAt(OneLineEachActivity::class.java, big)
        assertMoved(1f, shownBig, boardOf(c.get()).strokes().single().stroke.points, "One Line Each back on the big page")
        close(c)
    }

    @Test
    fun aBlindPortraitIsWhereItWasAfterASmallerWindowAndBack() {
        Store(app).saveSession(
            Session(BlindPortraitActivity.GAME_ID, BlindPortraitCodec.encode(PortraitSnapshot(0, listOf(seedLine), emptyList(), seedArea))),
        )
        var c = openAt(BlindPortraitActivity::class.java, big)
        val fittedBig = BoardFit.between(seedArea, boardArea(c.get())).map(seedArea)
        close(c)
        val afterBig = BlindPortraitCodec.decode(saved(BlindPortraitActivity.GAME_ID).state)
        assertTrue("the save keeps the fitted rectangle, not the big board", afterBig.area!!.isCloseTo(fittedBig, 0.5f))
        val shownBig = afterBig.fox.single().points

        c = openAt(BlindPortraitActivity::class.java, small)
        val smallBoard = boardArea(c.get())
        val fittedSmall = BoardFit.between(fittedBig, smallBoard).map(fittedBig)
        close(c)
        val afterSmall = BlindPortraitCodec.decode(saved(BlindPortraitActivity.GAME_ID).state)
        assertTrue("the save keeps the fitted rectangle, not the small board", afterSmall.area!!.isCloseTo(fittedSmall, 0.5f))
        assertFalse("it is not the whole small board", afterSmall.area.isCloseTo(smallBoard, 1f))

        c = openAt(BlindPortraitActivity::class.java, big)
        close(c)
        val back = BlindPortraitCodec.decode(saved(BlindPortraitActivity.GAME_ID).state)
        assertMoved(1f, shownBig, back.fox.single().points, "Blind Portrait back on the big page")
    }

    @Test
    fun aWhatIsItGameIsWhereItWasAfterASmallerWindowAndBack() {
        val pictures = (0 until 4).map { i ->
            WhatIsItPicture(prompt = "Picture $i", drawing = if (i == 0) listOf(seedLine) else emptyList(), guess = emptyList())
        }
        Store(app).saveSession(Session(WhatIsItActivity.GAME_ID, WhatIsItCodec.encode(WhatIsItSnapshot(pictures, 1, seedArea))))
        // The What Is It? board changes height with its prompt line, so the fitted rectangle is
        // read back from the save itself rather than worked out from the page.
        val seedShape = seedArea.width / seedArea.height
        var c = openAt(WhatIsItActivity::class.java, big)
        val bigBoard = boardArea(c.get())
        close(c)
        val first = WhatIsItCodec.decode(saved(WhatIsItActivity.GAME_ID).state)
        val areaBig = first.area!!
        val shownBig = first.pictures[0].drawing.single().points
        assertTrue("the restored rectangle lies inside the big board ($areaBig in $bigBoard)", areaBig.right <= bigBoard.width + 0.5f && areaBig.bottom <= bigBoard.height + 0.5f)
        assertTrue("a fitted rectangle keeps the saved shape", kotlin.math.abs(areaBig.width / areaBig.height - seedShape) < 0.01f)
        assertFalse("it is not the whole big board", areaBig.isCloseTo(bigBoard, 1f))

        c = openAt(WhatIsItActivity::class.java, small)
        val smallBoard = boardArea(c.get())
        close(c)
        val second = WhatIsItCodec.decode(saved(WhatIsItActivity.GAME_ID).state)
        val areaSmall = second.area!!
        assertTrue("the restored rectangle lies inside the small board", areaSmall.right <= smallBoard.width + 0.5f && areaSmall.bottom <= smallBoard.height + 0.5f)
        assertTrue("still the saved shape", kotlin.math.abs(areaSmall.width / areaSmall.height - seedShape) < 0.01f)
        assertFalse("it is not the whole small board", areaSmall.isCloseTo(smallBoard, 1f))

        c = openAt(WhatIsItActivity::class.java, big)
        close(c)
        val back = WhatIsItCodec.decode(saved(WhatIsItActivity.GAME_ID).state)
        assertTrue("the rectangle is back where it started: ${back.area} vs $areaBig", back.area!!.isCloseTo(areaBig, 1f))
        assertMoved(1f, shownBig, back.pictures[0].drawing.single().points, "What Is It? back on the big page")
    }

    // ---------- Sign-and-draw games ----------

    @Test
    fun aSquiggleLineIsWhereItWasAfterASmallerWindowAndBack() {
        Store(app).saveSession(
            Session(SquiggleCodec.gameId, SquiggleCodec.encode(Squiggle.start(seedArea).copy(squiggle = seedLine))),
        )
        var c = openAt(SquiggleActivity::class.java, big)
        val shownBig = boardOf(c.get()).strokes().single().stroke.points
        close(c)

        c = openAt(SquiggleActivity::class.java, small)
        val shownSmall = boardOf(c.get()).strokes().single().stroke.points
        val fittedSmall = BoardFit.between(seedArea, boardArea(c.get())).map(seedLine).points
        assertMoved(0.01f, fittedSmall, shownSmall, "the line on the small page")
        close(c)

        c = openAt(SquiggleActivity::class.java, big)
        assertMoved(1f, shownBig, boardOf(c.get()).strokes().single().stroke.points, "Squiggle back on the big page")
        close(c)
    }

    @Test
    fun aFoldedMonsterIsWhereItWasAfterASmallerWindowAndBack() {
        val seed = FoldedMonster.start(seedArea).copy(parts = listOf(listOf(seedLine)), phase = MonsterPhase.HANDOVER)
        Store(app).saveSession(
            Session(FoldedMonsterCodec.gameId, FoldedMonsterCodec.encode(seed), listOf(DrawnStroke(InkStyle.SOLID, seedLine))),
        )
        var c = openAt(MonsterActivity::class.java, big)
        val shownBig = boardOf(c.get()).strokes().single().stroke.points
        close(c)

        c = openAt(MonsterActivity::class.java, small)
        val shownSmall = boardOf(c.get()).strokes().single().stroke.points
        val fittedSmall = BoardFit.between(seedArea, boardArea(c.get())).map(seedLine).points
        assertMoved(0.01f, fittedSmall, shownSmall, "the part on the small page")
        close(c)

        c = openAt(MonsterActivity::class.java, big)
        assertMoved(1f, shownBig, boardOf(c.get()).strokes().single().stroke.points, "Folded Monster back on the big page")
        close(c)
    }

    // ---------- Growing Map ----------

    @Test
    fun aGrowingMapIsWhereItWasAfterASmallerWindowAndBack() {
        val coast = Stroke(
            listOf(
                InkPoint(80f, 90f, 1f), InkPoint(820f, 100f, 1f), InkPoint(830f, 950f, 1f),
                InkPoint(70f, 940f, 1f), InkPoint(80f, 90f, 1f),
            ),
        )
        val rumour = Stroke(listOf(InkPoint(150f, 980f, 1f), InkPoint(600f, 990f, 1f)))
        val map = GrowingMapSnapshot(
            coast = listOf(coast),
            places = listOf(MapPlace(strokes = listOf(seedLine), rumour = listOf(rumour))),
            step = MapStep.PLACE,
            width = seedArea.width,
            height = seedArea.height,
        )
        Store(app).saveSession(Session(GrowingMapActivity.GAME_ID, GrowingMapCodec.encode(map)))
        var c = openAt(GrowingMapActivity::class.java, big)
        val shownBig = boardOf(c.get()).strokes().first().stroke.points
        val frameBig = (c.get() as GrowingMapActivity).currentState.frame
        assertNotNull("a map of another board keeps its own frame on the big page", frameBig)
        close(c)
        val savedBig = GrowingMapCodec.decode(saved(GrowingMapActivity.GAME_ID).state)
        assertTrue("the save keeps the fitted frame", savedBig.frame!!.isCloseTo(frameBig!!, 0.5f))

        c = openAt(GrowingMapActivity::class.java, small)
        val boardSmall = boardArea(c.get())
        val mapSmall = (c.get() as GrowingMapActivity).currentState
        val frameSmall = mapSmall.frame
        assertNotNull("the small window has its own fitted frame", frameSmall)
        val points = mapSmall.coast.single().points
        assertTrue(
            "every point stays inside the small board",
            points.all { it.x >= 0f && it.x <= boardSmall.width && it.y >= 0f && it.y <= boardSmall.height },
        )
        close(c)
        val savedSmall = GrowingMapCodec.decode(saved(GrowingMapActivity.GAME_ID).state)
        assertTrue("the save keeps the small window's frame", savedSmall.frame!!.isCloseTo(frameSmall!!, 0.5f))
        assertFalse("not the whole small board", savedSmall.frame.isCloseTo(boardSmall, 1f))

        c = openAt(GrowingMapActivity::class.java, big)
        assertMoved(1f, shownBig, boardOf(c.get()).strokes().first().stroke.points, "Growing Map back on the big page")
        close(c)
    }

    // ---------- Duels ----------

    @Test
    fun aTicTacToeSaveIsFittedAndBackWhereItWasAfterASmallerWindow() {
        val start = TicTacToe.start(GameOptions(seedArea))
        val played = TicTacToe.play(start, Cell(0, 0))
        Store(app).saveSession(
            Session(
                "ticTacToe",
                TicTacToeCodec.encode(played),
                listOf(DrawnStroke(InkStyle.SOLID, seedLine)),
            ),
        )
        var c = openAt(TicTacToeActivity::class.java, big)
        var a = c.get() as TicTacToeActivity
        val stateBig = a.stateForTest()!!
        val shownBig = boardOf(a).strokes().first().stroke.points
        val fittedBig = BoardFit.between(seedArea, boardArea(a)).map(seedArea)
        assertTrue("the big state is the fitted board", stateBig.area.isCloseTo(fittedBig, 0.5f))
        // A mark played on the big page is saved with the fitted board, never the window's own shape.
        strokeInCell(a, stateBig.area, 2, 2)
        close(c)
        val afterBig = TicTacToeCodec.decode(saved("ticTacToe").state)
        assertTrue("the save keeps the fitted board, not the big board", afterBig.area.isCloseTo(fittedBig, 0.5f))
        assertEquals("Owl's mark landed", 1, afterBig.cells[8])

        c = openAt(TicTacToeActivity::class.java, small)
        a = c.get() as TicTacToeActivity
        val smallBoard = boardArea(a)
        val stateSmall = a.stateForTest()!!
        val fittedSmall = BoardFit.between(fittedBig, smallBoard).map(fittedBig)
        assertTrue("the small window fits the saved board", stateSmall.area.isCloseTo(fittedSmall, 0.5f))
        assertFalse("not the whole small board", stateSmall.area.isCloseTo(smallBoard, 1f))
        strokeInCell(a, stateSmall.area, 1, 2)
        close(c)
        val afterSmall = TicTacToeCodec.decode(saved("ticTacToe").state)
        assertTrue("the save made on the small window keeps the fitted board, not the small board", afterSmall.area.isCloseTo(fittedSmall, 0.5f))
        assertEquals("Fox's mark landed", 0, afterSmall.cells[5])

        c = openAt(TicTacToeActivity::class.java, big)
        a = c.get() as TicTacToeActivity
        val back = a.stateForTest()!!
        assertEquals("the first mark is still there", 0, back.cells[0])
        assertEquals("and Owl's", 1, back.cells[8])
        assertTrue("back on the fitted board", back.area.isCloseTo(fittedBig, 1f))
        assertMoved(1f, shownBig, boardOf(a).strokes().first().stroke.points, "Tic Tac Toe back on the big page")
        close(c)
    }

    @Test
    fun aSinkFleetSaveIsFittedAndBackWhereItWasAfterASmallerWindow() {
        val placed = SinkFleet.play(SinkFleet.start(GameOptions(seedArea)), SinkMove.Place(listOf(0, 1, 2, 3)))
        Store(app).saveSession(
            Session("sinkFleet", SinkFleetCodec.encode(placed), listOf(DrawnStroke(InkStyle.SOLID, seedLine))),
        )
        var c = openAt(SinkFleetActivity::class.java, big)
        val a = c.get() as SinkFleetActivity
        val stateBig = a.stateForTest()!!
        val fittedBig = BoardFit.between(seedArea, boardArea(a)).map(seedArea)
        close(c)
        assertTrue("the big state is the fitted board", stateBig.area.isCloseTo(fittedBig, 0.5f))

        c = openAt(SinkFleetActivity::class.java, small)
        val stateSmall = (c.get() as SinkFleetActivity).stateForTest()!!
        val smallBoard = boardArea(c.get())
        val fittedSmall = BoardFit.between(seedArea, smallBoard).map(seedArea)
        close(c)
        assertTrue("the small window fits the saved board", stateSmall.area.isCloseTo(fittedSmall, 0.5f))
        assertEquals("the ship is still there", listOf(0, 1, 2, 3), stateSmall.fleets[0].single().cells)

        c = openAt(SinkFleetActivity::class.java, big)
        val state = (c.get() as SinkFleetActivity).stateForTest()!!
        assertEquals("the ship is still there", listOf(0, 1, 2, 3), state.fleets[0].single().cells)
        assertTrue("and back on its own fitted board", state.area.isCloseTo(fittedBig, 1f))
        close(c)
    }

    @Test
    fun aSproutsGameIsWhereItWasAfterASmallerWindowAndBack() {
        val start = Sprouts.start(seedArea, 3)
        val line = SproutLine(0, 1, listOf(start.dots[0].position, Pt(450f, 520f), start.dots[1].position))
        Store(app).saveSession(
            Session(
                SproutsCodec.gameId,
                SproutsCodec.encode(start.copy(lines = listOf(line))),
                listOf(DrawnStroke(InkStyle.SOLID, seedLine)),
            ),
        )
        var c = openAt(SproutsActivity::class.java, big)
        val a = c.get() as SproutsActivity
        val stateBig = a.stateForTest()!!
        val fittedBig = BoardFit.between(seedArea, boardArea(a)).map(seedArea)
        val shownBig = stateBig.dots.map { it.x to it.y }
        close(c)
        assertTrue("the big state is the fitted board", stateBig.area.isCloseTo(fittedBig, 0.5f))

        c = openAt(SproutsActivity::class.java, small)
        val stateSmall = (c.get() as SproutsActivity).stateForTest()!!
        val smallBoard = boardArea(c.get())
        val fittedSmall = BoardFit.between(seedArea, smallBoard).map(seedArea)
        close(c)
        assertTrue("the small window fits the saved board", stateSmall.area.isCloseTo(fittedSmall, 0.5f))

        c = openAt(SproutsActivity::class.java, big)
        val back = (c.get() as SproutsActivity).stateForTest()!!
        assertEquals("the same dots", shownBig.size, back.dots.size)
        for (i in shownBig.indices) {
            val (x, y) = shownBig[i]
            val d = hypot((x - back.dots[i].x).toDouble(), (y - back.dots[i].y).toDouble())
            assertTrue("dot $i moved $d px", d <= 1.0)
        }
        assertEquals("the route is kept", 3, back.lines.single().points.size)
        close(c)
    }

    // ---------- helpers ----------

    private fun <T : Activity> openAt(cls: Class<T>, page: Pair<Int, Int>): ActivityController<T> {
        // The window the screen opens in: the display is resized to the page first, so the
        // activity's own resources, boards and every narrow-width rule see this window.
        RuntimeEnvironment.setQualifiers("w${page.first}dp-h${page.second}dp-mdpi")
        shadowOf(Looper.getMainLooper()).idle()
        val c = Robolectric.buildActivity(cls).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c.get(), page.first, page.second)
        return c
    }

    private fun close(c: ActivityController<*>) {
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun frame(activity: Activity, w: Int, h: Int) {
        val decor = activity.window.decorView
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        decor.layout(0, 0, w, h)
        decor.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun boardOf(activity: Activity): InkBoardView {
        fun find(v: View): InkBoardView? {
            if (v is InkBoardView) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
            return null
        }
        return find(activity.window.decorView) ?: error("no board on ${activity.javaClass.simpleName}")
    }

    private fun boardArea(activity: Activity): Area {
        val b = boardOf(activity)
        return Area(0f, 0f, b.width.toFloat(), b.height.toFloat())
    }

    private fun saved(key: String): Session =
        Store(app).loadSession(key) ?: error("no session saved under $key")

    /** A pen stroke across cell ([row], [col]) of the 3 x 3 grid drawn in [area]: a mark, saved like any move. */
    private fun strokeInCell(activity: Activity, area: Area, row: Int, col: Int) {
        val cw = area.width / 3f
        val ch = area.height / 3f
        val cx = area.left + cw * (col + 0.5f)
        val cy = area.top + ch * (row + 0.5f)
        val x0 = cx - 0.3f * cw
        val y0 = cy - 0.3f * ch
        val x1 = cx + 0.3f * cw
        val y1 = cy + 0.3f * ch
        val board = boardOf(activity)
        val down = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, x0, y0, 0)
        board.dispatchTouchEvent(down); down.recycle()
        val move = MotionEvent.obtain(1000L, 1010L, MotionEvent.ACTION_MOVE, (x0 + x1) / 2f, (y0 + y1) / 2f, 0)
        board.dispatchTouchEvent(move); move.recycle()
        val up = MotionEvent.obtain(1000L, 1020L, MotionEvent.ACTION_UP, x1, y1, 0)
        board.dispatchTouchEvent(up); up.recycle()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun twoHalvesArea(): Area =
        TwoHalvesCodec.decode(saved(TwoHalvesActivity.GAME_ID).state).area ?: error("no area saved")

    private fun oneLineArea(): Area =
        OneLineEachCodec.decode(saved(OneLineEachActivity.GAME_ID).state).area ?: error("no area saved")

    private fun assertMoved(atMost: Float, expected: List<InkPoint>, actual: List<InkPoint>, what: String) {
        assertEquals("$what: same number of points", expected.size, actual.size)
        for ((a, b) in expected.zip(actual)) {
            val d = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
            assertTrue("$what: point (${a.x}, ${a.y}) moved $d px", d <= atMost)
        }
    }
}
