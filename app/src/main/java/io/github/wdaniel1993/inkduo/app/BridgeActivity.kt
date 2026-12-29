package io.github.wdaniel1993.inkduo.app

import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.UndoSnapshot
import io.github.wdaniel1993.inkduo.core.game.StrokeHit
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.core.ink.onyx.OnyxRefresh
import io.github.wdaniel1993.inkduo.games.bridge.AddResult
import io.github.wdaniel1993.inkduo.games.bridge.Beam
import io.github.wdaniel1993.inkduo.games.bridge.BridgeCodec
import io.github.wdaniel1993.inkduo.games.bridge.BridgeDrive
import io.github.wdaniel1993.inkduo.games.bridge.BridgeGeometry
import io.github.wdaniel1993.inkduo.games.bridge.BridgeLevel
import io.github.wdaniel1993.inkduo.games.bridge.BridgeLevels
import io.github.wdaniel1993.inkduo.games.bridge.BridgeRules
import io.github.wdaniel1993.inkduo.games.bridge.Material
import io.github.wdaniel1993.inkduo.games.bridge.Vehicle
import io.github.wdaniel1993.inkduo.games.bridge.VehicleKind
import io.github.wdaniel1993.inkduo.games.bridge.Vehicles
import io.github.wdaniel1993.inkduo.games.bridge.BridgeState
import io.github.wdaniel1993.inkduo.games.bridge.Pt
import io.github.wdaniel1993.inkduo.games.bridge.BridgeRules.Picture
import io.github.wdaniel1993.inkduo.games.bridge.TestResult
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors


internal fun bonusOfferRes(kind: VehicleKind): Int = when (kind) {
    VehicleKind.ON_FOOT -> R.string.bridge_bonus_offer_foot
    VehicleKind.BICYCLE -> R.string.bridge_bonus_offer_bicycle
    VehicleKind.CART -> R.string.bridge_bonus_offer_cart
    VehicleKind.BUS -> R.string.bridge_bonus_offer_bus
    VehicleKind.ELEPHANT -> R.string.bridge_bonus_offer_elephant
}

internal fun bonusOkRes(kind: VehicleKind): Int = when (kind) {
    VehicleKind.ON_FOOT -> R.string.bridge_bonus_ok_foot
    VehicleKind.BICYCLE -> R.string.bridge_bonus_ok_bicycle
    VehicleKind.CART -> R.string.bridge_bonus_ok_cart
    VehicleKind.BUS -> R.string.bridge_bonus_ok_bus
    VehicleKind.ELEPHANT -> R.string.bridge_bonus_ok_elephant
}

internal fun bonusBrokeRes(kind: VehicleKind): Int = when (kind) {
    VehicleKind.ON_FOOT -> R.string.bridge_bonus_broke_foot
    VehicleKind.BICYCLE -> R.string.bridge_bonus_broke_bicycle
    VehicleKind.CART -> R.string.bridge_bonus_broke_cart
    VehicleKind.BUS -> R.string.bridge_bonus_broke_bus
    VehicleKind.ELEPHANT -> R.string.bridge_bonus_broke_elephant
}

internal fun bonusGoalRes(kind: VehicleKind): Int = when (kind) {
    VehicleKind.ON_FOOT -> R.string.bridge_bonus_goal_foot
    VehicleKind.BICYCLE -> R.string.bridge_bonus_goal_bicycle
    VehicleKind.CART -> R.string.bridge_bonus_goal_cart
    VehicleKind.BUS -> R.string.bridge_bonus_goal_bus
    VehicleKind.ELEPHANT -> R.string.bridge_bonus_goal_elephant
}

/**
 * Bridge Builders (Together): the two players build one bridge across a gap with a shared ink
 * budget. Every pen stroke becomes a straight beam between two snapped points (anchors on the
 * cliffs or grid dots); the beams use ink, the eraser and Undo give ink back. When a road joins
 * the two cliffs the bridge can be tested: the truss is solved under the road load and the dead
 * weight of its own beams, so an unbraced road wobbles and a beam over its limit breaks (bold,
 * with the weakest beam marked). Erase the weak beam and brace the bridge to try again.
 */
class BridgeActivity : TogetherActivity() {

    private enum class Phase { BUILD, PASSED }

    private lateinit var board: InkBoardView
    private lateinit var column: LinearLayout
    private lateinit var startPage: LinearLayout
    private lateinit var startList: LinearLayout
    private lateinit var hintButton: Button
    private lateinit var bonusButton: Button
    private lateinit var nextButton: Button
    private lateinit var progress: BridgeProgress
    private var showingStart = false
    private var hint: Pair<Pt, Pt>? = null
    private var failureRecorded = false
    private lateinit var levelLabel: TextView
    private lateinit var inkLabel: TextView
    private lateinit var inkBar: BridgeInkBar
    private lateinit var goalLabel: TextView
    private lateinit var status: TextView
    private lateinit var undoButton: Button
    private lateinit var eraserButton: BridgeToolButton
    private lateinit var woodButton: BridgeToolButton
    private lateinit var ropeButton: BridgeToolButton
    private lateinit var testButton: Button
    private enum class Tool { WOOD, ROPE, ERASER }
    private var tool = Tool.WOOD
    private lateinit var pen: PenSession
    private var timing: TextView? = null

    private var state = BridgeState(0)
    private val history = ArrayList<BridgeState>()
    private val erasing: Boolean get() = tool == Tool.ERASER
    private var currentPicture: Picture? = null
    private var splash: TextView? = null
    private var broken: List<Int> = emptyList()
    private var weakest = -1
    private var phase = Phase.BUILD
    private val density get() = resources.displayMetrics.density

    private enum class DriveMode { MAIN, BONUS }
    private var driveRunning = false
    private var driveMode = DriveMode.MAIN
    private var drivePlan: BridgeDrive.Plan? = null
    private var driveToken = 0
    private var driveStart = 0L
    private var driveFall = 0f
    private var driveSkipRequested = false
    private var lastFramePicture: Picture? = null
    /** The fall [lastFramePicture] was drawn with: the previous frame stays part of the next region. */
    private var lastFrameFall = 0f
    private var splashShowing = false
    private var starRevealCount: Int? = null
    private var starToken = 0
    private val mainHandler = Handler(Looper.getMainLooper())
    private val driveExecutor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "inkduo-bridge-drive").apply { isDaemon = true }
    }
    private lateinit var tapCatcher: View
    private val driveTick = object : Runnable {
        override fun run() = tickDrive()
    }
    internal var animationsDisabledForTest = false

    /** For tests: what is on the board and in the ink bar right now. */
    internal val beamsForTest: List<Beam> get() = state.beams
    internal val levelForTest: Int get() = state.level
    internal val inkLeftForTest: Float get() = BridgeRules.inkLeft(state)
    internal val phasePassedForTest: Boolean get() = phase == Phase.PASSED
    internal val weakestForTest: Int get() = weakest
    internal val brokenForTest: List<Int> get() = broken
    internal val turnForTest: Int get() = state.turn
    internal val toolForTest: String get() = tool.name
    internal val ropeVisibleForTest: Boolean get() = ::ropeButton.isInitialized && ropeButton.visibility == View.VISIBLE
    internal fun toolButtonForTest(kind: BridgeToolButton.Kind): BridgeToolButton =
        when (kind) {
            BridgeToolButton.Kind.WOOD -> woodButton
            BridgeToolButton.Kind.ROPE -> ropeButton
            BridgeToolButton.Kind.ERASER -> eraserButton
        }
    internal val pictureForTest: BridgeRules.Picture? get() = currentPicture
    internal val drivingForTest: Boolean get() = driveRunning
    /** The board region of the last presented drive frame (also used by the Onyx refresh). */
    internal var lastDriveRegionForTest: android.graphics.Rect? = null
        private set
    /** The ([fromFall], [fall]) the last drive region was computed with. */
    internal var lastDriveRegionFallsForTest: Pair<Float, Float>? = null
        private set
    internal fun skipDriveForTest() { if (driveRunning) finishDrive(skip = true) }
    internal val tapCatcherForTest: View get() = tapCatcher
    internal val starRailForTest: String get() = starsText(progress.stars(state.level))
    internal fun driveFallForTest(): Float = driveFall
    internal val starsShownForTest: String get() = levelLabel.text.toString()
    internal val showingStartForTest: Boolean get() = showingStart
    internal val hintForTest: Pair<Pt, Pt>? get() = hint
    internal val hintVisibleForTest: Boolean get() = ::hintButton.isInitialized && hintButton.visibility == View.VISIBLE
    internal val bonusVisibleForTest: Boolean get() = ::bonusButton.isInitialized && bonusButton.visibility == View.VISIBLE
    internal fun startCard(level: Int): BridgeStartCard = findViewByTag(startList, "bridgeCard$level") as BridgeStartCard
    internal fun bonusOfferForTest(level: Int): String = getString(R.string.button_test_bonus, bonusTestName(BridgeLevels.level(level).bonus!!))
    internal fun goalForTest(): String = goalLabel.text.toString()
    internal fun inkBarTargetForTest(level: Int): Float = BridgeLevels.level(level).inkTarget
    internal val inkBarTargetFractionForTest: Float get() = inkBar.targetFractionForTest
    internal fun unlockForTest(level: Int) { progress.award(level, 1 or 2) }
    internal fun starsForTest(level: Int) = progress.stars(level)
    internal fun failsForTest(level: Int) = progress.fails(level)
    internal fun showStartPageForTest() = showStartPage()
    internal fun levelTextForTest(): String = levelLabel.text.toString()
    internal val splashVisibleForTest: Boolean get() = splash?.visibility == View.VISIBLE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        progress = BridgeProgress(this)
        val root = FrameLayout(this)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                Design.dp(this@BridgeActivity, Design.MARGIN_DP), Design.dp(this@BridgeActivity, 24),
                Design.dp(this@BridgeActivity, Design.MARGIN_DP), Design.dp(this@BridgeActivity, Design.GAP_DP),
            )
        }
        column.addView(
            Design.header(
                this,
                getString(R.string.title_bridge),
                onBack = { if (showingStart) finish() else showStartPage() },
                onHelp = null,
                onRestart = { restartFromMenu() },
                onRules = { RuleCard.show(this, GAME_ID) },
                onMenu = { Design.gameMenu(this, pen, onRestart = { restartFromMenu() }, onRules = { RuleCard.show(this, GAME_ID) }, onBack = { finish() }) },
            ),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        woodButton = BridgeToolButton(this, BridgeToolButton.Kind.WOOD) { selectTool(Tool.WOOD) }
        ropeButton = BridgeToolButton(this, BridgeToolButton.Kind.ROPE) { selectTool(Tool.ROPE) }
        eraserButton = BridgeToolButton(this, BridgeToolButton.Kind.ERASER) { selectTool(Tool.ERASER) }
        val toolRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isBaselineAligned = false
        }
        toolRow.addView(woodButton, LinearLayout.LayoutParams(0, Design.dp(this, 88), 1f).apply { marginEnd = Design.dp(this@BridgeActivity, 8) })
        toolRow.addView(ropeButton, LinearLayout.LayoutParams(0, Design.dp(this, 88), 1f).apply { marginStart = Design.dp(this@BridgeActivity, 4); marginEnd = Design.dp(this@BridgeActivity, 4) })
        toolRow.addView(eraserButton, LinearLayout.LayoutParams(0, Design.dp(this, 88), 1f).apply { marginStart = Design.dp(this@BridgeActivity, 8) })
        column.addView(
            toolRow,
            LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 88)).apply { topMargin = Design.dp(this@BridgeActivity, Design.GAP_DP / 2) },
        )
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        levelLabel = Design.text(this, 27f, 600).apply { tag = LEVEL_TAG }
        head.addView(levelLabel, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        inkLabel = Design.text(this, 23f, 500).apply { gravity = Gravity.END; tag = INK_TAG }
        head.addView(inkLabel, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        column.addView(
            head,
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@BridgeActivity, Design.GAP_DP) },
        )
        inkBar = BridgeInkBar(this)
        column.addView(
            inkBar,
            LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 28)).apply { topMargin = Design.dp(this@BridgeActivity, 8) },
        )
        goalLabel = Design.text(this, 22f, 600).apply {
            gravity = Gravity.CENTER
            tag = "bridgeGoal"
        }
        column.addView(goalLabel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@BridgeActivity, 4) })
        status = Design.text(this, 23f, 500).apply {
            gravity = Gravity.CENTER
            tag = BoardGameActivity.STATUS_TAG
        }
        column.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, Design.dp(this, 64)))
        board = InkBoardView(this)
        board.underlay = { canvas -> BridgePainter.draw(canvas, geometry(), state, broken, weakest, density, currentPicture, resources, hint, driveFall) }
        column.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Design.dp(this@BridgeActivity, 8) })
        undoButton = Ui.iconButton(this, R.drawable.ic_undo, getString(R.string.button_undo)) { onUndo() }
        testButton = Ui.button(this, getString(R.string.button_test)) { onTest() }
        column.addView(Ui.buttonRow(this, undoButton, testButton), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        hintButton = Ui.button(this, getString(R.string.bridge_hint)) { onHint() }
        hintButton.visibility = View.GONE
        nextButton = Ui.button(this, getString(R.string.button_next_bridge)) { nextLevel() }
        nextButton.visibility = View.GONE
        val wide = resources.displayMetrics.widthPixels / resources.displayMetrics.density >= 500f
        if (wide) {
            // On wide screens Hint and Next bridge share one row, so a passed bridge with a hint
            // still fits the 600 dp phone height. With Hint hidden Next fills the row.
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            row.addView(hintButton, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = Design.dp(this@BridgeActivity, Design.GAP_DP) })
            row.addView(nextButton, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            column.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@BridgeActivity, 8) })
        } else {
            column.addView(hintButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@BridgeActivity, 8) })
        }
        bonusButton = Ui.button(this, getString(R.string.button_test)) { onBonus() }
        bonusButton.visibility = View.GONE
        column.addView(bonusButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@BridgeActivity, 8) })
        if (!wide) {
            val nextRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            nextRow.addView(nextButton, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            column.addView(nextRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@BridgeActivity, 8) })
        }
        timing = Ui.debugLabel(this)?.also { column.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) }
        root.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val splashView = TextView(this).apply {
            text = getString(R.string.bridge_splash)
            textSize = 40f
            gravity = Gravity.CENTER
            setTextColor(Design.INK)
            typeface = Design.typeface(this@BridgeActivity, 700)
            background = Design.rounded(this@BridgeActivity, fill = Design.PAPER, stroke = Design.INK, radiusDp = 32)
            setPadding(Design.dp(this@BridgeActivity, 32), Design.dp(this@BridgeActivity, 24), Design.dp(this@BridgeActivity, 32), Design.dp(this@BridgeActivity, 24))
            visibility = View.GONE
            tag = "bridgeSplash"
        }
        splash = splashView
        root.addView(
            splashView,
            FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = Design.dp(this@BridgeActivity, 150)
            },
        )

        startPage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Design.PAPER)
            setPadding(
                Design.dp(this@BridgeActivity, Design.MARGIN_DP), Design.dp(this@BridgeActivity, 24),
                Design.dp(this@BridgeActivity, Design.MARGIN_DP), Design.dp(this@BridgeActivity, Design.GAP_DP),
            )
            visibility = View.GONE
        }
        startPage.addView(
            Design.header(
                this,
                getString(R.string.title_bridge),
                onBack = { finish() },
                onHelp = null,
                onRestart = null,
                onRules = { RuleCard.show(this, GAME_ID) },
                onMenu = null,
            ),
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT),
        )
        startPage.addView(
            Design.text(this, 34f, 600).apply { text = getString(R.string.bridge_choose); gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = Design.dp(this@BridgeActivity, Design.GAP_DP) },
        )
        startList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        startPage.addView(startList, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Design.dp(this@BridgeActivity, Design.GAP_DP) })
        root.addView(startPage, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        tapCatcher = View(this).apply {
            isClickable = true
            tag = "bridgeDriveTap"
            contentDescription = getString(R.string.button_test)
            visibility = View.GONE
            setOnClickListener { if (driveRunning) finishDrive(skip = true) }
        }
        root.addView(tapCatcher, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        pen = PenSession(this, board)
        pen.chrome = listOf(levelLabel, inkLabel, status, inkBar, woodButton, ropeButton, eraserButton) + listOfNotNull(timing)
        pen.onStroke = { stroke -> if (erasing) eraseStroke(stroke) else onStroke(stroke) }
        pen.onEraseStroke = { stroke -> eraseStroke(stroke) }
        pen.onTiming = { ms -> showTiming(ms) }
        pen.onCreate()
        setContentView(root)
        insetScreen(root)
        if (!restore()) {
            freshLevel(0)
            showStartPage()
        }
        RuleCard.maybeShow(this, GAME_ID)
    }

    // ---------- game flow ----------

    private fun geometry(): BridgeGeometry =
        BridgeGeometry(BridgeRules.level(state), maxOf(1, board.width).toFloat(), maxOf(1, board.height).toFloat())

    private fun updateChrome() {
        updateTools()
        val level = BridgeRules.level(state)
        val starText = starRevealCount?.let { count -> (1..3).joinToString("") { if (it <= count) "★" else "☆" } }
            ?: starsText(progress.stars(state.level))
        levelLabel.text = getString(R.string.bridge_level, state.level + 1, BridgeLevels.all.size) + "  " + starText
        val stars = progress.stars(state.level)
        val hasStar = stars != 0
        hintButton.visibility = if (!showingStart && !driveRunning && progress.fails(state.level) >= 3) View.VISIBLE else View.GONE
        val bonus = level.bonus
        if (!showingStart && !driveRunning && hasStar && bonus != null) {
            bonusButton.text = getString(R.string.button_test_bonus, bonusTestName(bonus))
            bonusButton.visibility = View.VISIBLE
            bonusButton.isEnabled = BridgeRules.roadComplete(state)
            bonusButton.alpha = if (bonusButton.isEnabled) 1f else 0.35f
        } else {
            bonusButton.visibility = View.GONE
        }
        if (!showingStart && !driveRunning && hasStar) {
            nextButton.text = getString(
                if (state.level >= BridgeLevels.all.lastIndex) R.string.button_play_again else R.string.button_next_bridge,
            )
            nextButton.visibility = View.VISIBLE
        } else {
            nextButton.visibility = View.GONE
        }
        goalLabel.text = if (bonus != null && !showingStart) bonusGoalText(bonus) else ""
        val left = BridgeRules.inkLeft(state)
        inkLabel.text = getString(R.string.bridge_ink, Math.round(left), Math.round(level.ink))
        inkBar.update(left, level.ink, inkLabel.text.toString(), level.inkTarget)
        // Building stays open after a pass: only the drive locks the tools.
        undoButton.visibility = View.VISIBLE
        undoButton.isEnabled = history.isNotEmpty() && !driveRunning
        undoButton.alpha = if (undoButton.isEnabled) 1f else 0.35f
        woodButton.isEnabled = !driveRunning
        ropeButton.isEnabled = !driveRunning
        eraserButton.isEnabled = !driveRunning
        for (b in listOf(woodButton, ropeButton, eraserButton)) b.alpha = if (b.isEnabled) 1f else 0.35f
        val testLp = testButton.layoutParams as LinearLayout.LayoutParams
        testLp.marginStart = Design.dp(this, Design.GAP_DP)
        testButton.layoutParams = testLp
        testButton.text = getString(R.string.button_test)
        Ui.setOn(testButton, false)
        testButton.visibility = if (!showingStart && !driveRunning && (BridgeRules.roadComplete(state) || hasStar)) View.VISIBLE else View.GONE
        testButton.isEnabled = !driveRunning && BridgeRules.roadComplete(state)
    }

    /** The free-building tool bar: Wood, Rope (bridge 2+), Eraser; one is active. */
    private fun updateTools() {
        val rope = state.level > 0
        ropeButton.visibility = if (rope) View.VISIBLE else View.GONE
        if (!rope && tool == Tool.ROPE) tool = Tool.WOOD
        woodButton.active = tool == Tool.WOOD
        ropeButton.active = tool == Tool.ROPE
        eraserButton.active = tool == Tool.ERASER
    }

    private fun vehicleName(kind: VehicleKind): String = when (kind) {
        VehicleKind.ON_FOOT -> getString(R.string.bridge_vehicle_foot)
        VehicleKind.BICYCLE -> getString(R.string.bridge_vehicle_bicycle)
        VehicleKind.CART -> getString(R.string.bridge_vehicle_cart)
        VehicleKind.BUS -> getString(R.string.bridge_vehicle_bus)
        VehicleKind.ELEPHANT -> getString(R.string.bridge_vehicle_elephant)
    }

    private fun vehicleName(): String = vehicleName(BridgeRules.level(state).vehicle)

    private fun bonusOfferText(kind: VehicleKind): String = getString(bonusOfferRes(kind))

    private fun bonusTestName(kind: VehicleKind): String = getString(
        when (kind) {
            VehicleKind.ON_FOOT -> R.string.bridge_test_name_foot
            VehicleKind.BICYCLE -> R.string.bridge_test_name_bicycle
            VehicleKind.CART -> R.string.bridge_test_name_cart
            VehicleKind.BUS -> R.string.bridge_test_name_bus
            VehicleKind.ELEPHANT -> R.string.bridge_test_name_elephant
        },
    )
    private fun bonusOkText(kind: VehicleKind): String = getString(bonusOkRes(kind))
    private fun bonusBrokeText(kind: VehicleKind): String = getString(bonusBrokeRes(kind))
    private fun bonusGoalText(kind: VehicleKind): String = getString(bonusGoalRes(kind))

    private fun isGerman(): Boolean = resources.configuration.locales[0].language.startsWith("de")

    private fun vehicleStartText(): String {
        val kind = BridgeRules.level(state).vehicle
        if (kind == VehicleKind.ON_FOOT && isGerman()) return getString(R.string.bridge_vehicle_start_foot)
        return getString(R.string.bridge_vehicle_start, vehicleName(kind))
    }

    private fun starsText(bits: Int): String {
        val count = (0..2).count { bits and (1 shl it) != 0 }
        return (1..3).joinToString("") { if (it <= count) "★" else "☆" }
    }

    /** Start page: all bridges with their stars; locked bridges cannot be opened yet. */
    private fun showStartPage() {
        if (driveRunning) cancelDriveOnLeave()
        cancelStarReveal()
        if (::pen.isInitialized) pen.setPaused(true)
        showingStart = true
        refreshStartPage()
        startPage.visibility = View.VISIBLE
        column.visibility = View.GONE
        splash?.visibility = View.GONE
    }

    private fun refreshStartPage() {
        startList.removeAllViews()
        var row: LinearLayout? = null
        for (level in BridgeLevels.all.indices) {
            if (level % 2 == 0) {
                row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                startList.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f).apply { topMargin = Design.dp(this@BridgeActivity, 8) })
            }
            val open = progress.unlocked(level)
            val card = BridgeStartCard(this, level, open, starsText(progress.stars(level))) { startLevel(level) }
            card.tag = "bridgeCard$level"
            row!!.addView(card, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                if (level % 2 == 0) marginEnd = Design.dp(this@BridgeActivity, 8) else marginStart = Design.dp(this@BridgeActivity, 8)
            })
        }
        // An odd number of bridges (5 or 7 before all ten exist) keeps the last card half width.
        if (BridgeLevels.all.size % 2 == 1) {
            row?.addView(View(this), LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply {
                marginStart = Design.dp(this@BridgeActivity, 8)
            })
        }
    }

    private fun startLevel(level: Int) {
        if (!progress.unlocked(level)) return
        showingStart = false
        startPage.visibility = View.GONE
        column.visibility = View.VISIBLE
        freshLevel(level)
    }

    private fun onHint() {
        if (driveRunning) return
        splash?.visibility = View.GONE
        val pair = BridgeRules.hintPair(state, broken, weakest)
        if (pair == null) {
            status.text = getString(R.string.bridge_hint_none)
            pen.requestRedraw(full = false, region = null)
            return
        }
        hint = pair
        status.text = getString(R.string.bridge_hint_status)
        updateChrome()
        pen.requestRedraw(full = false, region = null)
    }

    private fun recordFailure() {
        if (failureRecorded || showingStart) return
        failureRecorded = true
        progress.addFail(state.level)
    }

    private fun findViewByTag(v: View, tag: String): View? {
        if (v.tag == tag) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) findViewByTag(v.getChildAt(i), tag)?.let { return it }
        return null
    }

    private fun idleStatus(): String = when {
        BridgeRules.roadComplete(state) -> getString(R.string.bridge_road_closed)
        state.beams.isEmpty() -> vehicleStartText()
        else -> getString(R.string.bridge_start_hint)
    }

    private fun freshLevel(level: Int) {
        cancelDriveOnLeave()
        cancelStarReveal()
        state = BridgeState(level)
        history.clear()
        broken = emptyList()
        weakest = -1
        hint = null
        failureRecorded = false
        phase = Phase.BUILD
        tool = Tool.WOOD
        currentPicture = null
        splash?.visibility = View.GONE
        pen.setInkVisible(true)
        pen.setSideButtonErase(true)
        status.text = idleStatus()
        updateChrome()
        save()
        pen.setPaused(false)
        pen.requestRedraw(full = true, region = null)
    }

    /** All snap points on the straight line between the snapped ends, in stroke order. */
    private fun woodLinePoints(level: BridgeLevel, geo: BridgeGeometry, stroke: Stroke, a: Pt, b: Pt): List<Pt> {
        if (a == b) return listOf(a, b)
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        val pts = ArrayList<Pair<Float, Pt>>()
        for (p in BridgeRules.snapTargets(level)) {
            val t = ((p.x - a.x) * dx + (p.y - a.y) * dy) / len2
            if (t < -1e-3f || t > 1f + 1e-3f) continue
            val px = a.x + t * dx
            val py = a.y + t * dy
            val dist = kotlin.math.hypot((p.x - px).toDouble(), (p.y - py).toDouble()).toFloat()
            if (dist <= 0.75f) pts.add(t to p)
        }
        pts.sortBy { it.first }
        val out = pts.map { it.second }.distinct()
        return if (out.size >= 2) out else listOf(a, b)
    }

    private fun onStroke(stroke: Stroke) {
        if (driveRunning) return
        val geo = geometry()
        val level = BridgeRules.level(state)
        val first = stroke.points.firstOrNull()
        val last = stroke.points.lastOrNull()
        val a = first?.let { BridgeRules.snap(level, geo.toWorld(it.x, it.y)) }
        val b = last?.let { BridgeRules.snap(level, geo.toWorld(it.x, it.y)) }
        if (a == null || b == null) {
            refuse(R.string.bridge_draw_dots)
            return
        }
        val material = if (tool == Tool.ROPE) Material.ROPE else Material.WOOD
        val points = if (material == Material.WOOD) woodLinePoints(level, geo, stroke, a, b) else listOf(a, b)
        when (val result = BridgeRules.tryAddLine(state, points, material)) {
            is AddResult.Ok -> {
                history.add(state)
                applyState(result.state, null)
            }
            is AddResult.Refused -> refuse(
                when (result.reason) {
                    AddResult.Reason.NOT_A_POINT -> R.string.bridge_draw_dots
                    AddResult.Reason.SAME_POINT -> R.string.bridge_same
                    AddResult.Reason.DUPLICATE -> R.string.bridge_twice
                    AddResult.Reason.OVERLAP -> R.string.bridge_overlap
                    AddResult.Reason.TOO_LONG -> R.string.bridge_too_long
                    AddResult.Reason.NO_INK -> R.string.bridge_no_ink
                    AddResult.Reason.WRONG_MATERIAL -> R.string.bridge_wrong_material
                    AddResult.Reason.NOT_ROAD -> R.string.bridge_rope_road
                    AddResult.Reason.ROPE_UNSUPPORTED -> R.string.bridge_rope_unsupported
                    AddResult.Reason.BLOCKED -> R.string.bridge_blocked
                    AddResult.Reason.SAME_CLIFF -> R.string.bridge_same_cliff
                },
            )
        }
    }

    private fun refuse(message: Int) {
        status.text = getString(message)
        pen.requestRedraw(full = false, region = null)
    }

    /** Every accepted change: clear the old marks, save, show the new frame. */
    private fun applyState(next: BridgeState, note: String?) {
        val wasPassed = state.passed
        state = if (wasPassed) next.copy(passed = true) else next
        broken = emptyList()
        weakest = -1
        hint = null
        currentPicture = null
        splash?.visibility = View.GONE
        status.text = note ?: idleStatus()
        updateChrome()
        save()
        pen.requestRedraw(full = false, region = null)
    }

    private fun onUndo() {
        if (driveRunning || history.isEmpty()) return
        val undone = history.removeAt(history.size - 1)
        state = if (state.passed) undone.copy(passed = true) else undone
        broken = emptyList()
        weakest = -1
        hint = null
        currentPicture = null
        splash?.visibility = View.GONE
        status.text = idleStatus()
        updateChrome()
        save()
        pen.requestRedraw(full = false, region = null)
    }

    private fun eraseStroke(stroke: Stroke) {
        if (driveRunning) return
        val geo = geometry()
        val pic = currentPicture
        val hit = state.beams.withIndex().filter { (_, beam) ->
            // After a break the bridge is drawn bent: hit-test the displaced endpoints.
            val pa = BridgeRules.drawnPoint(pic, beam.a)
            val pb = BridgeRules.drawnPoint(pic, beam.b)
            val piece = Stroke(
                listOf(
                    InkPoint(geo.viewX(pa.x), geo.viewY(pa.y), 1f),
                    InkPoint(geo.viewX(pb.x), geo.viewY(pb.y), 1f),
                ),
            )
            StrokeHit.hits(stroke, listOf(piece), ERASE_DP * density)
        }.map { it.index }
        if (hit.isEmpty()) {
            // Nothing there: just clear the swipe off the page again.
            pen.requestRedraw(full = false, region = null)
            return
        }
        val before = state
        val next = BridgeRules.removeAll(state, hit.toSet())
        history.add(before)
        applyState(next, null)
    }

    private fun selectTool(next: Tool) {
        splash?.visibility = View.GONE
        if (driveRunning) return
        if (next == Tool.ROPE && state.level == 0) return
        tool = next
        pen.setInkVisible(next != Tool.ERASER)
        // The pen's own side-button eraser works with every tool while building.
        pen.setSideButtonErase(true)
        status.text = if (next == Tool.ERASER) getString(R.string.bridge_erasing) else idleStatus()
        updateChrome()
        pen.requestRedraw(full = false, region = null)
    }

    private fun animationsEnabled(): Boolean = !animationsDisabledForTest && ValueAnimator.areAnimatorsEnabled()

    private fun frameDelay(): Long = if (Settings.isOnyx()) BridgeDrive.ONYX_FRAME_MS else BridgeDrive.SMOOTH_FRAME_MS

    /**
     * Draws the current drive frame. On an e-ink panel the refresh is asked for only after the
     * frame is committed, and only for the board region that changed (beams, vehicle, faces),
     * in the fast black-and-white animation waveform (5 frames per second). The splash view is a
     * separate view, so it gets its own small refresh the first time it shows.
     */
    private fun presentDriveFrame() {
        val onyx = Settings.isOnyx()
        // Computed on every frame (pure math): the Onyx refresh asks for this region, and the
        // recorded value lets a test see that the previous frame's fall is part of it.
        val region = BridgePainter.changedRegion(
            geometry(), state, density, lastFramePicture, currentPicture, driveFall, board.width, board.height,
            fromFall = lastFrameFall,
        )
        lastDriveRegionForTest = region
        lastDriveRegionFallsForTest = lastFrameFall to driveFall
        lastFramePicture = currentPicture
        lastFrameFall = driveFall
        board.invalidate()
        if (onyx) {
            val obs = board.viewTreeObserver
            val refresh = Runnable { if (driveRunning) OnyxRefresh.animation(board, region) }
            if (obs.isAlive) obs.registerFrameCommitCallback(refresh) else board.post(refresh)
        }
        val splashView = splash
        val splashing = splashView != null && splashView.visibility == View.VISIBLE
        if (splashing != splashShowing) {
            splashShowing = splashing
            if (splashing && splashView != null && onyx) {
                val obs = splashView.viewTreeObserver
                val refresh = Runnable { if (driveRunning) OnyxRefresh.animation(splashView, null) }
                if (obs.isAlive) obs.registerFrameCommitCallback(refresh) else splashView.post(refresh)
            }
        }
    }

    private fun scheduleDriveFrame() {
        mainHandler.removeCallbacks(driveTick)
        mainHandler.postDelayed(driveTick, frameDelay())
    }

    private fun startDrive(mode: DriveMode, kind: VehicleKind) {
        if (driveRunning) return
        cancelStarReveal()
        driveRunning = true
        driveMode = mode
        driveToken++
        val token = driveToken
        driveSkipRequested = false
        splash?.visibility = View.GONE
        hint = null
        currentPicture = null
        broken = emptyList()
        weakest = -1
        driveFall = 0f
        lastFramePicture = null
        lastFrameFall = 0f
        lastDriveRegionForTest = null
        lastDriveRegionFallsForTest = null
        splashShowing = false
        pen.setInkVisible(true)
        pen.setSideButtonErase(false)
        pen.setPaused(true)
        tapCatcher.visibility = View.VISIBLE
        tapCatcher.bringToFront()
        failureRecorded = false
        status.text = getString(R.string.bridge_testing)
        updateChrome()
        // Show "Testing…" and the straight bridge while the plan is computed off the UI thread.
        pen.requestRedraw(full = false, region = null)
        val snapshot = state
        driveExecutor.execute {
            val plan = BridgeDrive.plan(snapshot, kind)
            mainHandler.post {
                if (token == driveToken && driveRunning) beginDrive(token, plan)
            }
        }
    }

    private fun beginDrive(token: Int, plan: BridgeDrive.Plan) {
        if (token != driveToken || !driveRunning) return
        drivePlan = plan
        driveStart = SystemClock.uptimeMillis()
        driveFall = 0f
        lastFrameFall = 0f
        if (driveSkipRequested) { finishDrive(skip = true); return }
        if (!animationsEnabled()) {
            // System animations off: only the start picture and then the result.
            currentPicture = plan.pictures.firstOrNull()
            presentDriveFrame()
            mainHandler.postDelayed({
                if (token == driveToken && driveRunning) finishDrive(skip = true)
            }, 120L)
            return
        }
        tickDrive()
    }

    private fun tickDrive() {
        if (!driveRunning) return
        val plan = drivePlan ?: return
        val elapsed = SystemClock.uptimeMillis() - driveStart
        if (plan.breakAt < 0 || plan.result is TestResult.Passed) {
            val frac = (elapsed.toFloat() / BridgeDrive.DURATION_MS).coerceIn(0f, 1f)
            currentPicture = BridgeDrive.interpolate(plan.pictures, frac)
            broken = emptyList()
            weakest = -1
            driveFall = 0f
            presentDriveFrame()
            if (elapsed >= BridgeDrive.DURATION_MS) { finishDrive(skip = false); return }
            scheduleDriveFrame()
            return
        }
        val failTime = plan.failTimeMs
        if (elapsed < failTime) {
            val frac = (elapsed.toFloat() / BridgeDrive.DURATION_MS).coerceIn(0f, 1f)
            currentPicture = BridgeDrive.interpolate(plan.pictures, frac)
            broken = emptyList()
            weakest = -1
            presentDriveFrame()
            scheduleDriveFrame()
            return
        }
        val since = elapsed - failTime
        val bp = plan.breakAt.coerceIn(0, plan.pictures.lastIndex)
        val pic = plan.pictures[bp]
        val lastStep = plan.pictures.lastIndex.coerceAtLeast(1)
        currentPicture = BridgeDrive.interpolate(plan.pictures, bp.toFloat() / lastStep)
        broken = pic.broken
        weakest = if (pic.broken.isNotEmpty()) (plan.result as? TestResult.Failed)?.weakest ?: -1 else -1
        val maxFall = BridgeRules.level(state).depth + 200f
        when {
            since < BridgeDrive.BREAK_PAUSE_MS -> {
                driveFall = 0f
                splash?.visibility = View.GONE
                presentDriveFrame(); scheduleDriveFrame()
            }
            since < BridgeDrive.BREAK_PAUSE_MS + BridgeDrive.FALL_MS -> {
                val f = (since - BridgeDrive.BREAK_PAUSE_MS).toFloat() / BridgeDrive.FALL_MS
                driveFall = maxFall * f * f
                splash?.visibility = View.GONE
                presentDriveFrame(); scheduleDriveFrame()
            }
            since < BridgeDrive.BREAK_PAUSE_MS + BridgeDrive.FALL_MS + BridgeDrive.SPLASH_MS -> {
                driveFall = maxFall
                splash?.visibility = View.VISIBLE
                presentDriveFrame(); scheduleDriveFrame()
            }
            else -> { presentDriveFrame(); finishDrive(skip = false) }
        }
    }

    private fun cancelStarReveal() {
        starToken++
        starRevealCount = null
    }

    private fun popStars(bits: Int): Int = Integer.bitCount(bits and 7)

    /** Stars light up one after another after the vehicle stops (main + ink stars, or the bonus). */
    private fun revealStars(beforeBits: Int, afterBits: Int, skip: Boolean) {
        cancelStarReveal()
        val from = popStars(beforeBits)
        val to = popStars(afterBits)
        if (skip || to <= from) return
        val token = starToken
        starRevealCount = from
        updateChrome()
        pen.requestRedraw(full = false, region = null)
        for (k in from + 1..to) {
            mainHandler.postDelayed({
                if (token != starToken || showingStart) return@postDelayed
                starRevealCount = k
                updateChrome()
                pen.requestRedraw(full = false, region = null)
                if (k == to) {
                    mainHandler.postDelayed({
                        if (token == starToken) { starRevealCount = null; updateChrome(); pen.requestRedraw(full = false, region = null) }
                    }, 350L)
                }
            }, (k - from) * 350L)
        }
    }

    private fun finishDrive(skip: Boolean) {
        if (!driveRunning) return
        val plan = drivePlan
        if (plan == null && skip) { driveSkipRequested = true; return }
        driveRunning = false
        driveSkipRequested = false
        driveToken++
        mainHandler.removeCallbacks(driveTick)
        tapCatcher.visibility = View.GONE
        splash?.visibility = View.GONE
        splashShowing = false
        lastFramePicture = null
        lastFrameFall = 0f
        driveFall = 0f
        drivePlan = null
        val mode = driveMode
        if (plan == null) {
            currentPicture = null; broken = emptyList(); weakest = -1
            pen.setPaused(false); pen.setSideButtonErase(true); pen.setInkVisible(true)
            status.text = idleStatus()
            updateChrome(); pen.requestRedraw(full = true, region = null)
            return
        }
        currentPicture = null
        broken = emptyList()
        weakest = -1
        if (mode == DriveMode.BONUS) applyBonusResult(plan, skip) else applyMainResult(plan, skip)
    }

    private fun applyMainResult(plan: BridgeDrive.Plan, skip: Boolean) {
        when (val result = plan.result) {
            is TestResult.Passed -> {
                val before = progress.stars(state.level)
                phase = Phase.PASSED
                state = state.copy(passed = true)
                progress.award(state.level, 1 or (if (BridgeRules.inkStar(state)) 2 else 0))
                broken = emptyList()
                weakest = BridgeRules.weakest(result.forces)
                currentPicture = plan.pictures.last()
                status.text = getString(R.string.bridge_holds)
                pen.setInkVisible(true)
                pen.setSideButtonErase(true)
                pen.setPaused(false)
                revealStars(before, progress.stars(state.level), skip)
                updateChrome()
                save()
                pen.requestRedraw(full = true, region = null)
            }
            is TestResult.Failed -> {
                // The same break and weakest mark BridgeRules.test reported at the first broken picture.
                broken = result.broken
                weakest = result.weakest
                phase = if (state.passed) Phase.PASSED else Phase.BUILD
                recordFailure()
                status.text = getString(R.string.bridge_broke)
                pen.setInkVisible(true)
                pen.setSideButtonErase(true)
                pen.setPaused(false)
                updateChrome()
                save()
                pen.requestRedraw(full = true, region = null)
            }
            TestResult.Unstable -> {
                broken = emptyList()
                weakest = -1
                phase = if (state.passed) Phase.PASSED else Phase.BUILD
                recordFailure()
                status.text = getString(R.string.bridge_wobbles)
                pen.setInkVisible(true)
                pen.setSideButtonErase(true)
                pen.setPaused(false)
                updateChrome()
                save()
                pen.requestRedraw(full = true, region = null)
            }
        }
    }

    private fun applyBonusResult(plan: BridgeDrive.Plan, skip: Boolean) {
        when (plan.result) {
            is TestResult.Passed -> {
                val before = progress.stars(state.level)
                progress.award(state.level, 4 or (if (BridgeRules.inkStar(state)) 2 else 0))
                currentPicture = plan.pictures.last()
                weakest = -1
                status.text = bonusOkText(plan.kind)
                state = state.copy(passed = true)
                phase = Phase.PASSED
                broken = emptyList()
                weakest = -1
                revealStars(before, progress.stars(state.level), skip)
                pen.setInkVisible(true)
                pen.setSideButtonErase(true)
                pen.setPaused(false)
                updateChrome()
                save()
                pen.requestRedraw(full = true, region = null)
            }
            is TestResult.Failed -> {
                currentPicture = null
                broken = plan.result.broken
                weakest = plan.result.weakest
                phase = if (state.passed) Phase.PASSED else Phase.BUILD
                recordFailure()
                status.text = bonusBrokeText(plan.kind)
                pen.setInkVisible(true)
                pen.setSideButtonErase(true)
                pen.setPaused(false)
                updateChrome()
                save()
                pen.requestRedraw(full = true, region = null)
            }
            TestResult.Unstable -> {
                currentPicture = null
                broken = emptyList()
                weakest = -1
                phase = if (state.passed) Phase.PASSED else Phase.BUILD
                recordFailure()
                status.text = getString(R.string.bridge_wobbles) + " " + getString(R.string.bridge_bonus_keep_stars)
                pen.setInkVisible(true)
                pen.setSideButtonErase(true)
                pen.setPaused(false)
                updateChrome()
                save()
                pen.requestRedraw(full = true, region = null)
            }
        }
    }

    private fun onTest() {
        if (driveRunning || !BridgeRules.roadComplete(state)) return
        startDrive(DriveMode.MAIN, BridgeRules.level(state).vehicle)
    }

    private fun onBonus() {
        if (driveRunning || progress.stars(state.level) == 0 || !BridgeRules.roadComplete(state)) return
        val bonus = BridgeRules.level(state).bonus ?: return
        startDrive(DriveMode.BONUS, bonus)
    }

    private fun nextLevel() {
        val next = if (state.level >= BridgeLevels.all.lastIndex) 0 else state.level + 1
        freshLevel(next)
    }

    private fun restartFromMenu() {
        if (state.beams.isEmpty() && phase == Phase.BUILD) {
            freshLevel(state.level)
            return
        }
        GameDialogs.alert(
            pen,
            AlertDialog.Builder(this).setMessage(R.string.restart_confirm),
            positive = R.string.menu_restart,
            onPositive = { freshLevel(state.level) },
            negative = R.string.button_cancel,
        )
    }

    // ---------- saving and restoring ----------

    private fun save() {
        if (state.beams.isEmpty()) {
            // Nothing built yet: no session (through the queue, so a wait-ing save cannot bring it back).
            saver.post { store.clearSession(GAME_ID) }
            return
        }
        saver.save(
            Session(
                GAME_ID, BridgeCodec.encode(state),
                undo = history.map { UndoSnapshot(BridgeCodec.encode(it), 0) },
            ),
        )
    }

    /** Restores the bridge being built (also a passed one); false when there is nothing yet. */
    private fun restore(): Boolean {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID } ?: return false
        val restored = runCatching { BridgeCodec.decode(session.state) }.getOrNull() ?: return false
        if (restored.beams.isEmpty()) return false
        state = restored
        history.clear()
        // The real undo history comes back from the session; old files fall back to prefixes
        // with the turns counted from Fox's first beam.
        val stored = session.undo.mapNotNull { runCatching { BridgeCodec.decode(it.state) }.getOrNull() }
        if (stored.isNotEmpty()) {
            history.addAll(stored)
        } else {
            for (count in 0 until restored.beams.size) {
                history.add(restored.copy(beams = restored.beams.take(count), turn = 0, passed = false))
            }
        }
        broken = emptyList()
        weakest = -1
        hint = null
        failureRecorded = false
        tool = Tool.WOOD
        pen.setInkVisible(true)
        pen.setSideButtonErase(true)
        if (restored.passed) {
            val result = BridgeRules.test(state)
            if (result is TestResult.Passed) {
                phase = Phase.PASSED
                weakest = BridgeRules.weakest(result.forces)
                val bonus = BridgeRules.level(state).bonus
                val bonusWon = bonus != null && (progress.stars(state.level) and 4) != 0 &&
                    BridgeRules.test(state, bonus) is TestResult.Passed
                if (bonusWon && bonus != null) {
                    currentPicture = BridgeRules.pictures(state, bonus).last()
                    weakest = -1
                    status.text = bonusOkText(bonus)
                } else {
                    currentPicture = null
                    status.text = getString(R.string.bridge_holds)
                }
            } else {
                phase = Phase.PASSED
                weakest = -1
                currentPicture = null
                status.text = idleStatus()
            }
            updateChrome()
            pen.setPaused(false)
            pen.setSideButtonErase(true)
            pen.setInkVisible(true)
            pen.requestRedraw(full = true, region = null)
            return true
        }
        phase = Phase.BUILD
        status.text = idleStatus()
        updateChrome()
        pen.setPaused(false)
        pen.setSideButtonErase(true)
        pen.requestRedraw(full = true, region = null)
        return true
    }

    private fun showTiming(ms: Long) {
        val label = timing ?: return
        label.text = getString(R.string.pen_lift_ms, ms)
        pen.refreshView(label)
    }

    override fun onStart() {
        super.onStart()
        pen.onStart()
    }

    private fun cancelDriveOnLeave() {
        if (!driveRunning) return
        driveRunning = false
        driveSkipRequested = false
        driveToken++
        mainHandler.removeCallbacks(driveTick)
        drivePlan = null
        driveFall = 0f
        lastFramePicture = null
        lastFrameFall = 0f
        splashShowing = false
        tapCatcher.visibility = View.GONE
        splash?.visibility = View.GONE
        currentPicture = null
        broken = emptyList()
        weakest = -1
        updateChrome()
        pen.setInkVisible(true)
        pen.setSideButtonErase(true)
        pen.setPaused(false)
    }

    override fun onStop() {
        if (driveRunning) cancelDriveOnLeave()
        cancelStarReveal()
        // A reveal that was stopped mid-way must not leave the older, partial star count on the label.
        updateChrome()
        pen.onStop()
        save()
        saver.flush()
        super.onStop()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(driveTick)
        cancelStarReveal()
        driveExecutor.shutdownNow()
        pen.onDestroy()
        super.onDestroy()
    }

    companion object {
        const val GAME_ID = "bridgeBuilders2"
        const val LEVEL_TAG = "bridgeLevel"
        const val INK_TAG = "bridgeInk"
        internal const val ERASE_DP = 24f
    }
}

/** Draws the bridge page: cliffs, the light grid, the anchors, every beam and the test marks. */
object BridgePainter {

    /** Pure view-pixel point (kept Android-free so the tests run without graphics). */
    data class VP(val x: Float, val y: Float)

    /** Pure view-pixel rectangle. */
    data class VR(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        fun width(): Float = right - left
        fun height(): Float = bottom - top
    }

    /** View points of every beam end as drawn for [picture] (clamped sag); used by drawing and erase. */
    internal fun beamPoints(
        geo: BridgeGeometry, state: BridgeState, picture: Picture?, fall: Float = 0f,
    ): List<Pair<VP, VP>> = state.beams.map { beam ->
        val a = BridgeRules.drawnPoint(picture, beam.a)
        val b = BridgeRules.drawnPoint(picture, beam.b)
        VP(geo.viewX(a.x), geo.viewY(a.y + fall)) to VP(geo.viewX(b.x), geo.viewY(b.y + fall))
    }

    /** A beam at or above this share of its limit is shown strained (thicker, orange, inked pips). */
    const val STRAIN_UTIL = 0.80

    /** A face box standing on [yWorld] at [xWorld], never poking out of the board. */
    internal fun faceRect(geo: BridgeGeometry, density: Float, xWorld: Float, yWorld: Float, size: Float): VR {
        val cx = geo.viewX(xWorld)
        var top = geo.viewY(yWorld) - size * 0.52f - size / 2f
        // Never let a face poke out above the board.
        if (top < 2f * density) top = 2f * density
        if (top + size > geo.height - 2f * density) top = (geo.height - 2f * density - size).coerceAtLeast(2f * density)
        return VR(cx - size / 2f, top, cx + size / 2f, top + size)
    }

    /** Fox's and Owl's faces before building: side by side on the left cliff. */
    internal fun cliffFaces(geo: BridgeGeometry, density: Float): List<VR> {
        val size = 45f * density
        val cliff = BridgeGeometry.CLIFF
        val cliffViewW = geo.viewX(0f) - geo.viewX(-cliff)
        val cliffSize = minOf(size, cliffViewW / 2f - 2f * density)
        return listOf(
            faceRect(geo, density, -cliff * 0.72f, 0f, cliffSize),
            faceRect(geo, density, -cliff * 0.28f, 0f, cliffSize),
        )
    }

    /** Fox's and Owl's face rectangles (view pixels) standing on the bent road or a cliff. */
    internal fun faceRects(geo: BridgeGeometry, picture: Picture, density: Float, fall: Float = 0f): List<VR> {
        val size = 45f * density // about 1.5 times the old 30 dp faces
        val gap = geo.level.gap
        val cliff = BridgeGeometry.CLIFF
        fun roadY(x: Float): Float = BridgeRules.roadSagAt(picture, x)
        val same = picture.foxX == picture.owlX
        return if (same) {
            // Two faces side by side on a cliff: shrink only if the cliff is too narrow for them.
            val cliffViewW = geo.viewX(gap + cliff) - geo.viewX(gap)
            val cliffSize = minOf(size, cliffViewW / 2f - 2f * density)
            if (picture.foxX <= 1f) {
                listOf(faceRect(geo, density, -cliff * 0.72f, 0f, cliffSize), faceRect(geo, density, -cliff * 0.28f, 0f, cliffSize))
            } else {
                listOf(faceRect(geo, density, gap + cliff * 0.28f, 0f, cliffSize), faceRect(geo, density, gap + cliff * 0.72f, 0f, cliffSize))
            }
        } else {
            listOf(
                faceRect(geo, density, picture.foxX + BridgeRules.roadDxAt(picture, picture.foxX), roadY(picture.foxX) + fall, size),
                faceRect(geo, density, picture.owlX + BridgeRules.roadDxAt(picture, picture.owlX), roadY(picture.owlX) + fall, size),
            )
        }
    }

    /** A little boat on the blocked water below the road (scaled to fit the water at any size). */
    private fun drawBoat(canvas: Canvas, cx: Float, cy: Float, density: Float, line: Paint, paper: Paint, k: Float) {
        val hw = 48f * density * k
        val h = 18f * density * k
        val hull = android.graphics.Path().apply {
            moveTo(cx - hw, cy)
            lineTo(cx + hw, cy)
            lineTo(cx + hw * 0.72f, cy + h)
            lineTo(cx - hw * 0.72f, cy + h)
            close()
        }
        canvas.drawPath(hull, paper)
        canvas.drawPath(hull, line)
        val mastTop = cy - 72f * density * k
        canvas.drawLine(cx, cy, cx, mastTop, line)
        val sail = android.graphics.Path().apply {
            moveTo(cx + 5f * density * k, mastTop + 4f * density * k)
            lineTo(cx + 42f * density * k, cy - 22f * density * k)
            lineTo(cx + 5f * density * k, cy - 22f * density * k)
            close()
        }
        canvas.drawPath(sail, paper)
        canvas.drawPath(sail, line)
    }

    /** Left and right drawn view pixels of a vehicle standing on [axleXs] (mirrors [drawVehicle]). */
    internal fun vehicleExtent(geo: BridgeGeometry, kind: VehicleKind, axleXs: List<Float>, density: Float): Pair<Float, Float> {
        val r = when (kind) {
            VehicleKind.BICYCLE -> 6f * density
            VehicleKind.ELEPHANT -> 4.5f * density
            else -> 5.5f * density
        }
        val x1 = geo.viewX(axleXs[0])
        val x2 = geo.viewX(axleXs[1])
        val lo = minOf(x1, x2)
        val hi = maxOf(x1, x2)
        val mx = (x1 + x2) / 2f
        var left = lo - r
        var right = hi + r
        when (kind) {
            VehicleKind.BICYCLE -> right = maxOf(right, mx + 14f * density)
            VehicleKind.CART -> {
                left = minOf(left, lo - 4f * density)
                right = maxOf(right, mx + 12f * density)
            }
            VehicleKind.BUS -> {
                left = minOf(left, lo - 6f * density)
                right = maxOf(right, hi + 6f * density)
            }
            VehicleKind.ELEPHANT -> {
                val bodyW = maxOf(x2 - x1, 26f * density)
                val cx = mx - 4f * density
                left = minOf(left, cx - bodyW / 2f)
                right = maxOf(right, cx + bodyW / 2f + 8f * density)
            }
            VehicleKind.ON_FOOT -> {}
        }
        return left to right
    }

    /** Placement of the vehicle preview waiting on the left cliff: axles, uniform scale and shift. */
    internal data class Preview(val axleXs: List<Float>, val scaleK: Float, val shiftX: Float)

    /**
     * Where and how big the "who must cross" vehicle stands before building: centred on the left
     * cliff body and shrunk uniformly when it is wider than that cliff (a long bus on a narrow
     * phone cliff), so no part of it is ever cut off by the board edge.
     */
    internal fun preBuildPreview(geo: BridgeGeometry, vehicle: Vehicle, density: Float): Preview {
        val half = vehicle.length / 2f
        val centre = -BridgeGeometry.CLIFF * 0.5f
        val axleXs = listOf(centre - half, centre + half)
        if (geo.scale <= 0f) return Preview(axleXs, 1f, 0f)
        val margin = 4f * density
        val room = ((geo.viewX(0f) - margin) - (geo.originX + margin)).coerceAtLeast(1f)
        val (l, r) = vehicleExtent(geo, vehicle.kind, axleXs, density)
        val width = (r - l).coerceAtLeast(1f)
        val k = if (width > room) room / width else 1f
        return Preview(axleXs, k, geo.viewX(centre) - (l + r) / 2f)
    }

    /** Drawn left/right of the preview after its scale and shift, for the bounds test. */
    internal fun previewExtent(geo: BridgeGeometry, vehicle: Vehicle, density: Float): Pair<Float, Float> {
        val pv = preBuildPreview(geo, vehicle, density)
        val (l, r) = vehicleExtent(geo, vehicle.kind, pv.axleXs, density)
        val c = (l + r) / 2f
        return (c + (l - c) * pv.scaleK + pv.shiftX) to (c + (r - c) * pv.scaleK + pv.shiftX)
    }

    /** The jagged underside of the overhanging rock, along the bottom of the blocked space. */
    private fun drawRockEdge(canvas: Canvas, l: Float, r: Float, b: Float, density: Float, line: Paint) {
        val step = 36f * density
        val teeth = ((r - l) / step).toInt().coerceAtLeast(1)
        val real = (r - l) / teeth
        val base = (b - 14f * density).coerceAtLeast(4f * density)
        val path = android.graphics.Path().apply {
            moveTo(l, b)
            lineTo(l, base)
            for (i in 0 until teeth) {
                val x0 = l + real * i
                lineTo(x0 + real / 2f, b)
                lineTo(x0 + real, base)
            }
            lineTo(r, b)
        }
        canvas.drawPath(path, line)
    }

    /**
     * The board region (view pixels) that a drive frame can change: every beam of the previous
     * picture at its own [fromFall] (the frame before this one) and of the new picture at [fall],
     * the vehicle or faces on both, and — when there was no previous drive frame ([from] is null)
     * — the preview that waited on the left cliff (faces, or the vehicle stood on the cliff).
     * Null when nothing of it lies on the board.
     */
    internal fun changedRegion(
        geo: BridgeGeometry, state: BridgeState, density: Float,
        from: Picture?, to: Picture?, fall: Float, width: Int, height: Int,
        fromFall: Float = fall,
    ): android.graphics.Rect? {
        var l = Float.MAX_VALUE
        var t = Float.MAX_VALUE
        var r = -Float.MAX_VALUE
        var b = -Float.MAX_VALUE
        fun add(x0: Float, y0: Float, x1: Float, y1: Float) {
            l = minOf(l, x0); t = minOf(t, y0); r = maxOf(r, x1); b = maxOf(b, y1)
        }
        val pad = 16f * density
        val tall = 56f * density
        if (from == null) {
            // What was on the page before the drive: the preview waiting on the left cliff.
            val level = BridgeRules.level(state)
            val roadY = geo.viewY(0f)
            if (level.vehicle == VehicleKind.ON_FOOT) {
                for (vr in cliffFaces(geo, density)) add(vr.left - pad, vr.top - pad, vr.right + pad, vr.bottom + pad)
            } else {
                val (vl, vr) = previewExtent(geo, Vehicles.of(level.vehicle), density)
                add(vl - pad, roadY - tall - pad, vr + pad, roadY + pad)
            }
        }
        for ((pic, picFall) in listOfNotNull(from?.let { it to fromFall }, to?.let { it to fall })) {
            for ((idx, pair) in beamPoints(geo, state, pic, picFall).withIndex()) {
                val (pa, pb) = pair
                add(minOf(pa.x, pb.x) - pad, minOf(pa.y, pb.y) - pad, maxOf(pa.x, pb.x) + pad, maxOf(pa.y, pb.y) + pad)
                val beam = state.beams.getOrNull(idx)
                if (pic != null && beam != null && beam.a.y == 0f && beam.b.y == 0f) {
                    for (q in BridgeRules.roadCurve(pic, beam.a, beam.b, 8)) {
                        val qx = geo.viewX(q.x)
                        val qy = geo.viewY(q.y + picFall)
                        add(qx - pad, qy - pad, qx + pad, qy + pad)
                    }
                }
            }
            if (pic.vehicle == VehicleKind.ON_FOOT) {
                for (vr in faceRects(geo, pic, density, picFall)) add(vr.left - pad, vr.top - pad, vr.right + pad, vr.bottom + pad)
            } else if (pic.axleXs.size >= 2) {
                val (vl, vr) = vehicleExtent(geo, pic.vehicle, pic.axleXs, density)
                val roadYs = ArrayList<Float>()
                for (i in pic.nodes.indices) if (pic.nodes[i].y == 0f) {
                    roadYs.add(geo.viewY(BridgeRules.clampedSag(pic.displacement.getOrElse(i) { Pt(0f, 0f) }).y + picFall))
                }
                for (ax in pic.axleXs) roadYs.add(geo.viewY(BridgeRules.roadSagAt(pic, ax) + picFall))
                val top = (roadYs.minOrNull() ?: geo.viewY(picFall)) - tall
                val bottom = (roadYs.maxOrNull() ?: geo.viewY(picFall)) + pad
                var lx = vl
                var rx = vr
                for (ax in pic.axleXs) {
                    val dx = geo.viewX(ax + BridgeRules.roadDxAt(pic, ax)) - geo.viewX(ax)
                    lx = minOf(lx, vl + dx); rx = maxOf(rx, vr + dx)
                }
                add(lx - pad, top, rx + pad, bottom)
            }
        }
        if (r <= l || b <= t) return null
        val left = l.toInt().coerceIn(0, width)
        val top = t.toInt().coerceIn(0, height)
        val right = r.toInt().coerceIn(0, width)
        val bottom = b.toInt().coerceIn(0, height)
        return if (right > left && bottom > top) android.graphics.Rect(left, top, right, bottom) else null
    }

    fun draw(
        canvas: Canvas, geo: BridgeGeometry, state: BridgeState, broken: List<Int>, weakest: Int,
        density: Float, picture: Picture? = null, resources: android.content.res.Resources? = null,
        hint: Pair<Pt, Pt>? = null, fall: Float = 0f,
    ) {
        val level = BridgeRules.level(state)
        val w = canvas.width.toFloat()
        val h = canvas.height.toFloat()
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Design.INK; style = Paint.Style.STROKE; strokeWidth = 3.5f * density; strokeCap = Paint.Cap.ROUND
        }
        val faint = Paint(line).apply { color = Color.rgb(150, 150, 150); strokeWidth = 1.8f * density }
        val hatch = Paint(faint).apply { color = Color.rgb(0xC6, 0xC6, 0xC6); strokeWidth = 1.4f * density }
        val dash = Paint(faint).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f * density, 7f * density), 0f) }
        val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Design.INK; style = Paint.Style.STROKE; strokeWidth = 6f * density; strokeCap = Paint.Cap.ROUND
        }
        val heavy = Paint(beamPaint).apply { strokeWidth = 10f * density }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Design.INK; style = Paint.Style.FILL }
        val paper = Paint(fill).apply { color = Design.PAPER }
        val cliffFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xEA, 0xEA, 0xEA); style = Paint.Style.FILL }

        val roadY = geo.viewY(0f)
        val leftWall = geo.viewX(0f)
        val rightWall = geo.viewX(level.gap)
        val cliffTop = roadY
        canvas.drawRect(0f, cliffTop, leftWall, h, cliffFill)
        canvas.drawRect(rightWall, cliffTop, w, h, cliffFill)
        val step = 24f * density
        fun hatchRegion(left: Float, right: Float) {
            canvas.save()
            canvas.clipRect(left, cliffTop, right, h)
            val height = h - cliffTop
            var x = left - height
            while (x < right) {
                canvas.drawLine(x, h, x + height, cliffTop, hatch)
                x += step
            }
            canvas.restore()
        }
        hatchRegion(0f, leftWall)
        hatchRegion(rightWall, w)
        canvas.drawLine(leftWall, cliffTop, leftWall, h, line)
        canvas.drawLine(rightWall, cliffTop, rightWall, h, line)
        canvas.drawLine(0f, cliffTop, leftWall, cliffTop, line)
        canvas.drawLine(rightWall, cliffTop, w, cliffTop, line)
        canvas.drawLine(0f, roadY, leftWall, roadY, line)
        canvas.drawLine(rightWall, roadY, w, roadY, line)
        canvas.drawLine(leftWall, roadY, rightWall, roadY, dash)
        // Towers: slim wooden posts standing on the cliffs, their tops the only anchors up high.
        if (level.towers && level.aboveCells > 0) {
            val towerTopY = geo.viewY(-level.above)
            val half = 4f * density
            for (tx in listOf(0f, level.gap)) {
                val cx = geo.viewX(tx)
                canvas.drawRect(cx - half, towerTopY, cx + half, roadY, paper)
                canvas.drawLine(cx - half, roadY, cx - half, towerTopY, line)
                canvas.drawLine(cx + half, roadY, cx + half, towerTopY, line)
                canvas.drawLine(cx - half, towerTopY, cx + half, towerTopY, line)
                canvas.drawLine(cx - half, roadY, cx + half, roadY, line)
            }
        }
        // Blocked space (boat below, overhanging rock above): no dots, nothing may cross it.
        for (blk in level.blocks) {
            val l = maxOf(leftWall, geo.viewX(blk.x0))
            val r = minOf(rightWall, geo.viewX(blk.x1))
            val t = maxOf(0f, geo.viewY(blk.y0))
            val b = minOf(h, geo.viewY(blk.y1))
            if (r <= l || b <= t) continue
            val isAbove = blk.y0 < 0f && blk.y1 <= 0f
            // The rock hangs higher: leave room for the vehicle between the rock and the road.
            val clearance = 62f * density
            val visB = if (isAbove) maxOf(t, minOf(b, roadY - clearance)) else b
            if (visB > t) {
                canvas.save()
                canvas.clipRect(l, t, r, visB)
                var xx = l - (visB - t)
                while (xx < r) {
                    canvas.drawLine(xx, visB, xx + (visB - t), t, hatch)
                    xx += step
                }
                canvas.restore()
                canvas.drawRect(l, t, r, visB, faint)
            }
            if (blk.y0 >= 0f) {
                // Float the boat near the valley floor (geo.viewY(level.depth)), fully in the water.
                val floorY = geo.viewY(level.depth)
                val waterH = (floorY - roadY).coerceAtLeast(1f)
                val baseH = 90f * density
                val k = minOf(1f, ((waterH - 12f * density) / baseH).coerceAtLeast(0.01f))
                val cy = floorY - 18f * density * k - 6f * density
                drawBoat(canvas, (l + r) / 2f, cy, density, line, paper, k)
            } else {
                drawRockEdge(canvas, l, r, visB, density, line)
            }
        }
        for (p in BridgeRules.grid(level)) {
            canvas.drawCircle(geo.viewX(p.x), geo.viewY(p.y), 4f * density, faint)
        }
        for (p in BridgeRules.anchors(level)) {
            canvas.drawCircle(geo.viewX(p.x), geo.viewY(p.y), 5.5f * density, fill)
        }
        val ropeThin = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Design.INK; style = Paint.Style.STROKE; strokeWidth = 3.2f * density; strokeCap = Paint.Cap.ROUND
        }
        val ropeHeavy = Paint(ropeThin).apply { strokeWidth = 4.8f * density }
        val strainWood = Paint(beamPaint).apply { color = Color.rgb(0xE0, 0x7A, 0x1E); strokeWidth = 10f * density }
        val strainRope = Paint(ropeThin).apply { color = Color.rgb(0xE0, 0x7A, 0x1E); strokeWidth = 5.2f * density }
        val tickPaint = Paint(beamPaint).apply { color = Design.INK; strokeWidth = 2.2f * density; strokeCap = Paint.Cap.ROUND }
        val placed = beamPoints(geo, state, picture, fall)
        placed.forEachIndexed { index, (pa, pb) ->
            val rope = state.beams.getOrNull(index)?.material == Material.ROPE
            val util = picture?.utilisation?.getOrElse(index) { 0.0 } ?: 0.0
            val strained = picture != null && util >= STRAIN_UTIL
            val paint = when {
                strained -> if (rope) strainRope else strainWood
                rope -> ropeThin
                else -> beamPaint
            }
            val brokenPaint = if (rope) ropeHeavy else heavy
            val beam = state.beams.getOrNull(index)
            val smoothRoad = picture != null && beam != null && beam.a.y == 0f && beam.b.y == 0f && index !in broken
            fun piece(ax: Float, ay: Float, bx: Float, by: Float) {
                val mx = (ax + bx) / 2f
                val my = (ay + by) / 2f
                if (smoothRoad && beam != null) {
                    val pts = BridgeRules.roadCurve(picture, beam.a, beam.b, 8)
                    val path = android.graphics.Path()
                    path.moveTo(geo.viewX(pts[0].x), geo.viewY(pts[0].y + fall))
                    for (k in 1 until pts.size) path.lineTo(geo.viewX(pts[k].x), geo.viewY(pts[k].y + fall))
                    canvas.drawPath(path, paint)
                } else if (rope && picture != null && picture.slack.getOrElse(index) { false }) {
                    // Slack rope: a little hanging curve under pressure.
                    val path = android.graphics.Path()
                    path.moveTo(ax, ay)
                    path.quadTo(mx, my + 14f * density, bx, by)
                    canvas.drawPath(path, paint)
                } else {
                    canvas.drawLine(ax, ay, bx, by, paint)
                }
            }
            if (picture != null && index in broken) {
                val dx = pb.x - pa.x
                val dy = pb.y - pa.y
                val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                val gap = 0.10f * len
                val ux = dx / len
                val uy = dy / len
                val mx = (pa.x + pb.x) / 2f
                val my = (pa.y + pb.y) / 2f
                piece(pa.x, pa.y, mx - ux * gap, my - uy * gap)
                piece(mx + ux * gap, my + uy * gap, pb.x, pb.y)
                canvas.drawLine(pa.x, pa.y, mx - ux * gap, my - uy * gap, brokenPaint)
                canvas.drawLine(mx + ux * gap, my + uy * gap, pb.x, pb.y, brokenPaint)
            } else {
                piece(pa.x, pa.y, pb.x, pb.y)
            }
            if (strained && !(picture != null && index in broken)) {
                // Orange is the colour warning; on e-ink the thicker beam and these black pips
                // show the strain without colour.
                val dx = pb.x - pa.x
                val dy = pb.y - pa.y
                val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                val ux = dx / len
                val uy = dy / len
                for (at in listOf(0.35f, 0.65f)) {
                    val cx = pa.x + dx * at
                    val cy = pa.y + dy * at
                    val tick = 7f * density
                    canvas.drawLine(cx - uy * tick, cy + ux * tick, cx + uy * tick, cy - ux * tick, tickPaint)
                }
            }
            if (index == weakest) {
                val mx = (pa.x + pb.x) / 2f
                val my = (pa.y + pb.y) / 2f
                canvas.drawCircle(mx, my, 14f * density, fill)
                canvas.drawCircle(mx, my, 5.5f * density, paper)
            }
        }
        fun drawTokens(rects: List<VR>) {
            val fox = resources?.getDrawable(io.github.wdaniel1993.inkduo.R.drawable.token_fox, null)
            val owl = resources?.getDrawable(io.github.wdaniel1993.inkduo.R.drawable.token_owl, null)
            if (fox != null) {
                fox.setBounds(rects[0].left.toInt(), rects[0].top.toInt(), rects[0].right.toInt(), rects[0].bottom.toInt())
                fox.draw(canvas)
            }
            if (owl != null) {
                owl.setBounds(rects[1].left.toInt(), rects[1].top.toInt(), rects[1].right.toInt(), rects[1].bottom.toInt())
                owl.draw(canvas)
            }
        }
        if (picture != null && !picture.unstable) {
            if (picture.vehicle == VehicleKind.ON_FOOT) {
                drawTokens(faceRects(geo, picture, density, fall))
            } else {
                drawVehicle(canvas, geo, picture.vehicle, picture.axleXs, picture, density, fall)
            }
        } else if (picture == null) {
            // Before building: who must cross stands ready on the left cliff.
            if (level.vehicle == VehicleKind.ON_FOOT) {
                drawTokens(cliffFaces(geo, density))
            } else {
                val pv = preBuildPreview(geo, Vehicles.of(level.vehicle), density)
                val (l, r) = vehicleExtent(geo, level.vehicle, pv.axleXs, density)
                canvas.save()
                // Scale about the silhouette's own centre, then put that centre on the cliff centre.
                canvas.translate(pv.shiftX, 0f)
                canvas.scale(pv.scaleK, pv.scaleK, (l + r) / 2f, geo.viewY(0f))
                drawVehicle(canvas, geo, level.vehicle, pv.axleXs, null, density)
                canvas.restore()
            }
        }
        if (hint != null) {
            val ring = Paint(line).apply { strokeWidth = 5f * density }
            val halo = Paint(ring).apply { color = Design.PAPER; strokeWidth = 9f * density }
            for (p in listOf(hint.first, hint.second)) {
                val cx = geo.viewX(p.x)
                val cy = geo.viewY(p.y)
                canvas.drawCircle(cx, cy, 15f * density, halo)
                canvas.drawCircle(cx, cy, 15f * density, ring)
            }
        }
    }

    /** Simple two-axle vehicle silhouettes: bicycle, cart, long bus, elephant; wheels on the road. */
    private fun drawVehicle(
        canvas: Canvas, geo: BridgeGeometry, kind: VehicleKind, axleXs: List<Float>, picture: Picture?, density: Float, fall: Float = 0f,
    ) {
        if (axleXs.size < 2) return
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Design.INK; style = Paint.Style.STROKE; strokeWidth = 3f * density; strokeCap = Paint.Cap.ROUND
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(0xEA, 0xEA, 0xEA); style = Paint.Style.FILL }
        fun sagAt(x: Float): Float = BridgeRules.roadSagAt(picture, x)
        val r = when (kind) {
            VehicleKind.BICYCLE -> 6f * density
            VehicleKind.ELEPHANT -> 4.5f * density
            else -> 5.5f * density
        }
        val x1 = geo.viewX(axleXs[0] + BridgeRules.roadDxAt(picture, axleXs[0]))
        val x2 = geo.viewX(axleXs[1] + BridgeRules.roadDxAt(picture, axleXs[1]))
        val y1 = geo.viewY(sagAt(axleXs[0]) + fall) - r
        val y2 = geo.viewY(sagAt(axleXs[1]) + fall) - r
        val wheel = Paint(stroke).apply { strokeWidth = 2.4f * density }
        val white = Paint(body).apply { color = Design.PAPER }
        fun wheelAt(cx: Float, cy: Float) {
            canvas.drawCircle(cx, cy, r, white)
            canvas.drawCircle(cx, cy, r, wheel)
        }
        val mx = (x1 + x2) / 2f
        val my = (y1 + y2) / 2f
        when (kind) {
            VehicleKind.BICYCLE -> {
                val top = my - 18f * density
                canvas.drawLine(x1, y1, mx, top, stroke)
                canvas.drawLine(x2, y2, mx, top, stroke)
                canvas.drawLine(x1, y1, x2, y2, stroke)
                canvas.drawLine(mx, top, mx + 12f * density, top - 6f * density, stroke)
                canvas.drawCircle(mx, top - 10f * density, 4f * density, white)
                canvas.drawCircle(mx, top - 10f * density, 4f * density, wheel)
                wheelAt(x1, y1); wheelAt(x2, y2)
            }
            VehicleKind.CART -> {
                val l = minOf(x1, x2) - 4f * density
                val rr = maxOf(x1, x2) + 4f * density
                val top = my - 26f * density
                canvas.drawRect(l, top, rr, my - 4f * density, body)
                canvas.drawRect(l, top, rr, my - 4f * density, stroke)
                canvas.drawLine(mx, top, mx + 10f * density, top - 6f * density, stroke)
                wheelAt(x1, y1); wheelAt(x2, y2)
            }
            VehicleKind.BUS -> {
                val l = minOf(x1, x2) - 6f * density
                val rr = maxOf(x1, x2) + 6f * density
                val top = my - 34f * density
                canvas.drawRoundRect(l, top, rr, my - 3f * density, 8f * density, 8f * density, body)
                canvas.drawRoundRect(l, top, rr, my - 3f * density, 8f * density, 8f * density, stroke)
                val wline = (rr - l) / 4f
                for (i in 0 until 3) {
                    val wx = l + wline * (i + 0.5f)
                    canvas.drawRect(wx, top + 6f * density, wx + wline * 0.5f, top + 15f * density, stroke)
                }
                wheelAt(x1, y1); wheelAt(x2, y2)
            }
            VehicleKind.ELEPHANT -> {
                val bodyW = maxOf(x2 - x1, 26f * density)
                val cx = (x1 + x2) / 2f - 4f * density
                val cy = my - 20f * density
                canvas.drawOval(cx - bodyW / 2f, cy - 14f * density, cx + bodyW / 2f, cy + 12f * density, body)
                canvas.drawOval(cx - bodyW / 2f, cy - 14f * density, cx + bodyW / 2f, cy + 12f * density, stroke)
                val hx = cx + bodyW / 2f - 2f * density
                canvas.drawCircle(hx, cy - 4f * density, 10f * density, body)
                canvas.drawCircle(hx, cy - 4f * density, 10f * density, stroke)
                canvas.drawLine(hx + 6f * density, cy + 2f * density, hx + 8f * density, cy + 20f * density, stroke)
                wheelAt(x1, y1); wheelAt(x2, y2)
            }
            else -> { wheelAt(x1, y1); wheelAt(x2, y2) }
        }
    }
}

/** The shared ink bar: how much of the level's ink is left, a black fill inside the pill. */
class BridgeInkBar(context: Context) : View(context) {

    private val density = resources.displayMetrics.density
    private var fraction = 1f
    private var targetFraction = 0f
    internal val targetFractionForTest: Float get() = targetFraction

    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Design.INK; style = Paint.Style.STROKE; strokeWidth = 2.5f * density
    }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Design.INK; style = Paint.Style.FILL }

    /** [left] of [total] ink is still there; [target] marks the ink-star threshold. */
    fun update(left: Float, total: Float, label: String, target: Float = 0f) {
        fraction = if (total > 0f) (left / total).coerceIn(0f, 1f) else 0f
        targetFraction = if (total > 0f) (target / total).coerceIn(0f, 1f) else 0f
        contentDescription = label
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = h / 2f
        val inset = track.strokeWidth / 2f
        val clip = android.graphics.Path().apply {
            addRoundRect(inset, inset, w - inset, h - inset, radius, radius, android.graphics.Path.Direction.CW)
        }
        canvas.drawPath(clip, track)
        val fillW = (w - 2f * inset) * fraction
        if (fillW > 1f) {
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawRect(inset, inset, inset + fillW, h - inset, ink)
            canvas.restore()
        }
        if (targetFraction > 0f && targetFraction < 1f) {
            val x = inset + (w - 2f * inset) * targetFraction
            val halo = Paint(ink).apply { color = Design.PAPER; strokeWidth = 7f * density; style = Paint.Style.STROKE }
            val tick = Paint(ink).apply { strokeWidth = 3f * density; style = Paint.Style.STROKE }
            for (p in listOf(halo, tick)) {
                canvas.drawLine(x, inset - 2f * density, x, h - inset + 2f * density, p)
            }
        }
    }
}

/**
 * One bridge card on the start page: a small sketch of the bridge's terrain, the bridge number
 * and its stars. Works for all ten cards in a two-column grid without scrolling.
 */
class BridgeStartCard(
    context: Context,
    val level: Int,
    val open: Boolean,
    val stars: String,
    onClick: () -> Unit,
) : LinearLayout(context) {
    private val density = resources.displayMetrics.density
    private val title = context.getString(R.string.bridge_card_title, level + 1)
    val text: CharSequence get() = "$title   $stars"

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(8), dp(6), dp(8), dp(6))
        background = Design.rounded(context, fill = Design.PAPER, stroke = Design.INK, radiusDp = 20)
        isClickable = true
        isFocusable = true
        isEnabled = open
        alpha = if (open) 1f else 0.35f
        contentDescription = if (open) text else "$text, ${context.getString(R.string.bridge_locked)}"
        addView(BridgeSketchView(context, BridgeLevels.level(level)), LayoutParams(MATCH_PARENT, 0, 1f))
        addView(Design.text(context, 21f, 600).apply {
            text = "$title  $stars"
            gravity = Gravity.CENTER
            maxLines = 1
        }, LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        setOnClickListener { if (open) onClick() }
    }

    private fun dp(v: Int): Int = (v * density).toInt()
}

/** Tiny line drawing for a bridge card: gap, towers, boat and rock from the level's terrain. */
class BridgeSketchView(context: Context, private val level: BridgeLevel) : View(context) {
    private val density = resources.displayMetrics.density
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Design.INK; style = Paint.Style.STROKE; strokeWidth = 2f * density; strokeCap = Paint.Cap.ROUND
    }
    private val faint = Paint(ink).apply { color = Color.rgb(0x99, 0x99, 0x99); strokeWidth = 1.4f * density }
    private val fill = Paint(ink).apply { color = Color.rgb(0xEA, 0xEA, 0xEA); style = Paint.Style.FILL }
    private val paper = Paint(fill).apply { color = Design.PAPER }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val cliffW = w * 0.20f
        val sky = level.towers || level.blocks.any { it.y1 <= 0f }
        val roadY = if (sky) h * 0.62f else h * 0.32f
        val l = cliffW
        val r = w - cliffW
        // Cliffs on both sides, leaving the gap in the middle.
        canvas.drawRect(0f, roadY, l, h, fill)
        canvas.drawRect(r, roadY, w, h, fill)
        canvas.drawLine(l, roadY, l, h, ink)
        canvas.drawLine(r, roadY, r, h, ink)
        canvas.drawLine(0f, roadY, l, roadY, ink)
        canvas.drawLine(r, roadY, w, roadY, ink)
        // Anchor dots on the cliffs below the road: bridge 5 has them on the left cliff only.
        val cliffDots = Paint(ink).apply { style = Paint.Style.FILL }
        val belowAnchors = BridgeRules.anchors(level).filter { it.y > 0f }
        if (belowAnchors.isNotEmpty() && level.depth > 0f) {
            for (p in belowAnchors) {
                val x = if (p.x <= 0f) l - cliffW * 0.5f else r + cliffW * 0.5f
                val y = roadY + (p.y / level.depth) * (h - roadY) * 0.75f
                canvas.drawCircle(x, y, 2.6f * density, cliffDots)
            }
        }
        // Dotted road across the gap.
        val dash = Paint(faint).apply { pathEffect = android.graphics.DashPathEffect(floatArrayOf(3f * density, 4f * density), 0f) }
        canvas.drawLine(l, roadY, r, roadY, dash)
        if (level.towers) {
            val top = h * 0.16f
            for (x in listOf(l, r)) {
                canvas.drawRect(x - 2f * density, top, x + 2f * density, roadY, paper)
                canvas.drawLine(x - 2f * density, roadY, x - 2f * density, top, ink)
                canvas.drawLine(x + 2f * density, roadY, x + 2f * density, top, ink)
                canvas.drawLine(x - 2f * density, top, x + 2f * density, top, ink)
                canvas.drawCircle(x, top, 3f * density, Paint(ink).apply { style = Paint.Style.FILL })
            }
        }
        for (blk in level.blocks) {
            val gapW = r - l
            val bx0 = (blk.x0.coerceIn(0f, level.gap) / level.gap)
            val bx1 = (blk.x1.coerceIn(0f, level.gap) / level.gap)
            val x0 = l + gapW * bx0
            val x1 = l + gapW * bx1
            if (x1 <= x0) continue
            if (blk.y0 >= 0f) {
                // Boat below the road, centred under its block.
                val cx = (x0 + x1) / 2f
                val by = (roadY + h) / 2f + 3f * density
                val bw = minOf((x1 - x0) * 0.5f, h * 0.42f, 44f * density).coerceAtLeast(14f * density)
                val path = android.graphics.Path().apply {
                    moveTo(cx - bw / 2, by)
                    lineTo(cx + bw / 2, by)
                    lineTo(cx + bw / 2 - 3f * density, by + 5f * density)
                    lineTo(cx - bw / 2 + 3f * density, by + 5f * density)
                    close()
                }
                canvas.drawPath(path, ink)
                val mast = minOf(h * 0.32f, 18f * density)
                canvas.drawLine(cx, by, cx, by - mast, ink)
                canvas.drawLine(cx, by - mast, cx + bw * 0.35f, by - mast * 0.4f, ink)
            } else {
                // Overhanging rock above the road: a hatched mass with a jagged lower edge.
                val top = 2f * density
                val bottom = roadY - 13f * density
                if (bottom > top) {
                    canvas.drawRect(x0, top, x1, bottom, fill)
                    canvas.drawRect(x0, top, x1, bottom, ink)
                    var xx = x0 - (bottom - top)
                    canvas.save()
                    canvas.clipRect(x0, top, x1, bottom)
                    while (xx < x1) {
                        canvas.drawLine(xx, bottom, xx + (bottom - top), top, faint)
                        xx += 7f * density
                    }
                    canvas.restore()
                }
            }
        }
    }
}
