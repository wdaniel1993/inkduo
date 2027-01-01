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
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetGeometry
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkFleetState
import io.github.wdaniel1993.inkduo.games.sinkfleet.SinkPhase
import org.junit.Assert.assertEquals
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

/**
 * Sink the Fleet screens in every size and language: "Who is playing?" (two players / Owl with a
 * level), the handover page, placing your fleet, the two seas while shooting (a pending cross and
 * the results of a turn with a sunk ship and hit dots), and the rule card. The cells are at least
 * 40 dp wide at 360 dp and both seas fit the board at all five widths without scrolling; the size
 * and language subclasses carry the qualifiers and the output folder.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
open class SinkFleetScreensTest {

    protected val app get() = RuntimeEnvironment.getApplication()
    protected open val outDir: File get() = File("build/screens").apply { mkdirs() }
    protected open val prefix: String get() = "sinkfleet-"
    protected open val shortPrefix: String get() = ""
    protected open val realWidthDp: Float? = null
    private val pageWidth get() = app.resources.displayMetrics.widthPixels
    private val pageHeight get() = app.resources.displayMetrics.heightPixels
    private val density get() = app.resources.displayMetrics.density

    // Deterministic fleets that never touch: Fox on rows 0, 2, 4, 6; Owl on rows 1, 3, 5, 7.
    private val foxFleet = listOf(listOf(0, 1, 2, 3), listOf(16, 17, 18), listOf(32, 33, 34), listOf(48, 49))
    private val owlFleet = listOf(listOf(9, 10, 11, 12), listOf(25, 26, 27), listOf(41, 42, 43), listOf(57, 58))

    @Before
    fun clean() {
        val prefs = app.getSharedPreferences("inkduo", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        prefs.edit().putBoolean("rules_seen_sinkFleet", true).putBoolean("example_done_sinkFleet", true).commit()
        Store(app).clearSession("sinkFleet")
        Store(app).clearSession("sinkFleet-owl")
        Store(app).clearGallery()
    }

    @Test
    fun sinkFleetScreensFit() {
        gameScreens()
        ruleCard()
    }

    /** The cells are at least 40 dp at 360 dp and both seas sit inside the board at every width. */
    @Test
    fun theSeasFitTheBoardAtThisWidth() {
        val c = open(true)
        try {
            val a = c.get()
            clickTag(a, "modeTwo")
            clickTag(a, "modeStart")
            settle(a)
            ready(a)
            val board = findBoard(a.window.decorView)
            assertNotNull("the screen has an ink board", board)
            val state = a.stateForTest()
            assertNotNull("the game has started", state)
            val area = state!!.area
            assertEquals("the board area is the board view", board!!.width.toFloat(), area.width, 1f)
            val seas = SinkFleetGeometry.seas(area)
            assertTrue("the big sea is on the board: ${seas.big} in $area", seas.big.left >= -0.5f && seas.big.top >= -0.5f && seas.big.right <= area.width + 0.5f && seas.big.bottom <= area.height + 0.5f)
            assertTrue("the small sea is on the board too: ${seas.small} in $area", seas.small.left >= -0.5f && seas.small.bottom <= area.height + 0.5f)
            assertTrue("the two seas do not overlap", seas.small.top >= seas.big.bottom - 0.5f)
            assertTrue("the board fills the page width (no side scrolling): board ${area.width} of page $pageWidth", area.width >= pageWidth - 2 * 48 * density - 1f)
            val pad = area.height * SinkFleetGeometry.EDGE_PAD
            assertTrue("the seas keep room below them for the buttons: ${seas.small.bottom} in ${area.height}", seas.small.bottom <= area.height - pad + 1f)
            assertTrue("and above them", seas.big.top >= pad - 1f)
            // LayoutAudit's convention: the page is the 600 dp layout scaled to the real width.
            val pageDensity = board.resources.displayMetrics.density
            val cellDp = SinkFleetGeometry.cellSize(seas.big) / pageDensity
            val realCellDp = if (realWidthDp == null) cellDp else cellDp * realWidthDp!! / 600f
            if (realWidthDp != null && realWidthDp!! <= 360.5f) {
                assertTrue("a cell is at least 40 dp wide at 360 dp: $realCellDp (page dp $cellDp)", realCellDp >= 40f)
            }
            assertTrue("a cell is at least 40 dp wide in real dp on this page: $realCellDp", realCellDp >= 40f)
        } finally {
            close(c)
        }
    }

    private fun gameScreens() {
        val c = open(true)
        try {
            val a = c.get()
            settle(a)
            shot("${prefix}choice-two", a)

            clickTag(a, "modeOwl")
            clickTag(a, "modeMedium")
            settle(a)
            shot("${prefix}choice-owl", a)

            clickTag(a, "modeTwo")
            settle(a)
            clickTag(a, "modeStart")
            settle(a)
            // Both fleets are hidden behind the handover page before Fox places.
            shot("${prefix}handover", a)

            ready(a)
            placeLine(a, foxFleet[0])
            placeLine(a, foxFleet[1])
            placeLine(a, foxFleet[2])
            shot("${prefix}place", a)

            placeLine(a, foxFleet[3])
            clickAction(a)
            settle(a)
            ready(a)
            placeFleet(a, owlFleet)
            clickAction(a)
            settle(a)
            ready(a)
            assertEquals("Fox shoots first", SinkPhase.SHOOT, a.stateForTest()!!.phase)

            // Two pending crosses at the other sea, then the third shot resolves all three: the
            // two-cell ship at 57/58 sinks (outlined, hit dots) and 38 is a miss.
            shootAt(a, 57)
            shootAt(a, 58)
            assertEquals("still two pending", 2, a.stateForTest()!!.pending.size)
            shot("${prefix}shoot", a)

            shootAt(a, 38)
            assertEquals("the results show", SinkPhase.RESULTS, a.stateForTest()!!.phase)
            shot("${prefix}results", a)
        } finally {
            close(c)
        }
    }

    private fun ruleCard() {
        val intent = Intent().setClass(app, RulesActivity::class.java)
            .putExtra(RulesActivity.EXTRA_GAME, "sinkFleet")
        val c = Robolectric.buildActivity(RulesActivity::class.java, intent).setup()
        try {
            shadowOf(Looper.getMainLooper()).idle()
            settle(c.get())
            val picture = findRulesView(c.get().window.decorView)
            assertNotNull("the rules screen draws a picture", picture)
            val pageDensity = c.get().resources.displayMetrics.density
            assertTrue("the rules picture has room at this width: ${picture!!.height} px", picture.height >= 60 * pageDensity)
            val bmp = Bitmap.createBitmap(picture.width, picture.height, Bitmap.Config.ARGB_8888)
            picture.draw(Canvas(bmp))
            var dark = 0
            for (y in 0 until bmp.height step 3) for (x in 0 until bmp.width step 3) {
                val c0 = bmp.getPixel(x, y)
                if (((c0 shr 16 and 0xFF) + (c0 shr 8 and 0xFF) + (c0 and 0xFF)) / 3 < 128) dark++
            }
            val samples = (bmp.width / 3 + 1) * (bmp.height / 3 + 1)
            assertTrue("the rules picture is inked: $dark of $samples samples", dark * 100 >= samples)
            bmp.recycle()
            shot("${prefix}rule", c.get())
        } finally {
            close(c)
        }
    }

    private fun findRulesView(view: View): RulesView? {
        if (view is RulesView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findRulesView(view.getChildAt(i))?.let { return it }
        return null
    }

    // ---------- helpers ----------

    private fun shot(name: String, activity: Activity) {
        frame(activity)
        val issues = LayoutAudit.check(name, activity.window.decorView, realWidthDp = realWidthDp)
        assertTrue("$name must fit: $issues", issues.isEmpty())
        val bitmap = Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)
        activity.window.decorView.draw(Canvas(bitmap))
        FileOutputStream(File(outDir, "$name.png")).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        bitmap.recycle()
    }

    private fun open(withMode: Boolean): org.robolectric.android.controller.ActivityController<SinkFleetActivity> {
        val intent = Intent(app, SinkFleetActivity::class.java)
        if (withMode) intent.putExtra(BoardGameActivity.EXTRA_MODE_PAGE, true)
        val c = Robolectric.buildActivity(SinkFleetActivity::class.java, intent).setup()
        shadowOf(Looper.getMainLooper()).idle()
        frame(c.get())
        return c
    }

    private fun close(c: org.robolectric.android.controller.ActivityController<*>) {
        c.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun clickTag(a: Activity, tag: String) {
        fun walk(v: View): View? {
            if (v.visibility != View.VISIBLE) return null
            if (v.tag == tag) return v
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))?.let { return it }
            return null
        }
        val target = walk(a.window.decorView)
        assertTrue("view tagged $tag", target != null)
        target!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun ready(a: SinkFleetActivity) {
        val page = a.handoverViewForTest()
        assertNotNull("the screen has a handover page", page)
        page!!.readyButtonForTest().performClick()
        settle(a)
    }

    private fun clickAction(a: SinkFleetActivity) {
        val label = a.actionLabelForTest()
        assertTrue("there is an action to tap", label.isNotEmpty())
        val b = findButton(a.window.decorView) { it.contentDescription?.toString() == label && it.visibility == View.VISIBLE }
        assertNotNull("the action button '$label' is on the screen", b)
        b!!.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        settle(a)
    }

    private fun placeLine(a: SinkFleetActivity, cells: List<Int>) {
        val s = a.stateForTest() ?: return
        val sea = SinkFleetGeometry.seas(s.area).big
        val from = SinkFleetGeometry.cellCenter(sea, cells.first())
        val to = SinkFleetGeometry.cellCenter(sea, cells.last())
        val board = findBoard(a.window.decorView) ?: return
        stroke(board, from.x, from.y, to.x, to.y)
        settle(a)
    }

    private fun placeFleet(a: SinkFleetActivity, fleet: List<List<Int>>) {
        for (ship in fleet) placeLine(a, ship)
    }

    private fun shootAt(a: SinkFleetActivity, cell: Int) {
        val board = findBoard(a.window.decorView) ?: return
        val s = a.stateForTest() ?: return
        val sea = SinkFleetGeometry.seas(s.area).big
        val c = SinkFleetGeometry.cellCenter(sea, cell)
        val r = SinkFleetGeometry.cellSize(sea) * 0.28f
        stroke(board, c.x - r, c.y - r, c.x + r, c.y + r)
        settle(a)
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

    private fun frame(activity: Activity) {
        val decor = activity.window.decorView
        decor.requestLayout()
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, pageWidth, pageHeight)
        decor.draw(Canvas(Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** A few layout passes and a drawn frame so a click's new page is laid out and the pen is back on. */
    private fun settle(activity: Activity) {
        val decor = activity.window.decorView
        repeat(4) {
            decor.requestLayout()
            decor.measure(
                View.MeasureSpec.makeMeasureSpec(pageWidth, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(pageHeight, View.MeasureSpec.EXACTLY),
            )
            decor.layout(0, 0, pageWidth, pageHeight)
            shadowOf(Looper.getMainLooper()).idle()
        }
        decor.draw(Canvas(Bitmap.createBitmap(pageWidth, pageHeight, Bitmap.Config.ARGB_8888)))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun findBoard(view: View): InkBoardView? {
        if (view is InkBoardView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findBoard(view.getChildAt(i))?.let { return it }
        return null
    }

    private fun findButton(view: View, match: (android.widget.Button) -> Boolean): android.widget.Button? {
        if (view is android.widget.Button && match(view)) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) findButton(view.getChildAt(i), match)?.let { return it }
        return null
    }
}
