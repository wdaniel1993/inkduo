package io.github.wdaniel1993.inkduo.app

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.Store
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.MoveResult
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.ink.MaskGeometry
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonster
import io.github.wdaniel1993.inkduo.games.foldedmonster.FoldedMonsterCodec
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterCreature
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterGeometry
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPart
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterPhase
import io.github.wdaniel1993.inkduo.games.foldedmonster.MonsterState

/**
 * Spec 4.3: A draws the head, B the body, A the legs; after every part everything except a strip
 * at the fold is hidden, and the next round starts with B. At the end a full reveal and a name.
 * The flow state (phases, masking, handovers) is saved, so a restart restores the same moment.
 */
class MonsterActivity : Activity() {

    private lateinit var board: InkBoardView
    private lateinit var pen: PenSession
    private lateinit var status: TextView
    private lateinit var done: Button
    private lateinit var handover: HandoverView
    private lateinit var finished: LinearLayout
    private lateinit var pairView: PicturePairView
    private lateinit var store: Store
    private var state: MonsterState? = null
    private var uncommitted = 0

    private val density = resources.displayMetrics.density
    private val foldPaint = Paint().apply {
        color = Color.GRAY
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }
    private val zonePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.DKGRAY
        textSize = 16f * density
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        setContentView(buildUi())
        pen = PenSession(this, board)
        pen.onStroke = { stroke -> onStroke(stroke) }
        pen.onCreate()
        board.underlay = { canvas -> drawZones(canvas) }
        board.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (state == null && r - l > 0 && b - t > 0) begin()
        }
        board.post { begin() }
    }

    override fun onStart() {
        super.onStart()
        pen.onStart()
    }

    override fun onStop() {
        pen.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        pen.onDestroy()
        super.onDestroy()
    }

    private fun buildUi(): View {
        val root = FrameLayout(this)

        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = Ui.textView(this, 15f)
        column.addView(status, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        board = InkBoardView(this)
        column.addView(board, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        done = Ui.button(this, getString(R.string.button_done)) { onDone() }
        val redraw = Ui.button(this, getString(R.string.button_redraw)) { redrawLast() }
        column.addView(Ui.buttonRow(this, done, redraw), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(column, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        handover = HandoverView(this)
        handover.onReady = { onReady() }
        root.addView(handover, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        finished = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pairView = PicturePairView(this)
        finished.addView(pairView, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        val doneRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        doneRow.addView(
            Ui.button(this, getString(R.string.button_back)) {
                store.clearSession(FoldedMonsterCodec.gameId)
                finish()
            },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f),
        )
        finished.addView(doneRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        finished.visibility = View.GONE
        root.addView(finished, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        return root
    }

    private fun begin() {
        if (state != null || board.width == 0 || board.height == 0) return
        val session = store.loadSession(FoldedMonsterCodec.gameId)?.takeIf { it.game == FoldedMonsterCodec.gameId }
        val restored = session?.let { s -> runCatching { FoldedMonsterCodec.decode(s.state) }.getOrNull() }
        state = restored ?: FoldedMonster.start(Area(0f, 0f, board.width.toFloat(), board.height.toFloat()))
        rebuildInk()
        uncommitted = 0
        applyPhase()
    }

    /** Draw every completed part of the current monster, each in its drawer's style. */
    private fun rebuildInk() {
        val s = state ?: return
        board.clearStrokes()
        for (i in s.parts.indices) addPart(i, s.parts[i])
    }

    private fun addPart(partIndex: Int, strokes: List<Stroke>) {
        val s = state ?: return
        val style = styleFor((s.firstDrawer + partIndex) % 2)
        for (stroke in strokes) board.add(DrawnStroke(style, stroke))
    }

    private fun applyPhase() {
        val s = state ?: return
        handover.hide()
        finished.visibility = View.GONE
        when (s.phase) {
            MonsterPhase.DRAWING -> {
                // Only the strip at the fold above this zone is visible; the new ink stays visible.
                val strip = MonsterGeometry.foldAbove(s.partIndex, board.height)
                pen.setMask(strip)
                board.visibleFrom = if (strip != null) board.strokeCount else 0
                board.liveStyle = styleFor(s.drawer)
                status.text = getString(R.string.monster_status_draw, Ui.playerName(this, s.drawer), partLabel(s.part))
                done.text = getString(R.string.button_done)
                done.visibility = View.VISIBLE
                pen.setPaused(false)
            }
            MonsterPhase.HANDOVER -> {
                pen.setMask(MonsterGeometry.foldAbove(s.partIndex, board.height))
                board.visibleFrom = board.strokeCount
                status.text = ""
                done.visibility = View.GONE
                handover.show(getString(R.string.handover_part, Ui.playerName(this, s.drawer), partLabel(s.part)))
                pen.setPaused(true)
            }
            MonsterPhase.REVEAL -> {
                pen.setMask(null)
                board.visibleFrom = 0
                status.text = getString(R.string.monster_status_reveal)
                done.text = getString(R.string.button_name)
                done.visibility = View.VISIBLE
                // Naming only: the pen stays off so no stroke sneaks onto a finished monster.
                pen.setPaused(true)
            }
            MonsterPhase.DONE -> {
                pen.setMask(null)
                finished.visibility = View.VISIBLE
                pairView.pictures = s.creatures.mapIndexed { index, creature -> toGallery(System.currentTimeMillis() + index, creature) }
                pairView.invalidate()
                pen.setPaused(true)
            }
        }
        pen.requestRedraw(full = true)
    }

    private fun partLabel(part: MonsterPart): String = when (part) {
        MonsterPart.HEAD -> getString(R.string.part_head)
        MonsterPart.BODY -> getString(R.string.part_body)
        MonsterPart.LEGS -> getString(R.string.part_legs)
    }

    private fun toGallery(id: Long, creature: MonsterCreature): GalleryPicture {
        val area = state?.area ?: Area(0f, 0f, board.width.toFloat(), board.height.toFloat())
        val layers = buildList {
            creature.parts.forEachIndexed { index, part ->
                val style = styleFor((creature.firstDrawer + index) % 2)
                for (stroke in part) add(DrawnStroke(style, stroke))
            }
        }
        return GalleryPicture(id, FoldedMonsterCodec.gameId, creature.name, System.currentTimeMillis(), area.width, area.height, layers)
    }

    private fun onStroke(stroke: Stroke) {
        val s = state ?: return
        when (val result = FoldedMonster.readStroke(s, stroke)) {
            is MoveResult.Accepted -> {
                board.add(DrawnStroke(styleFor(s.drawer), stroke))
                uncommitted++
                status.text = getString(R.string.monster_status_draw, Ui.playerName(this, s.drawer), partLabel(s.part))
                pen.requestRedraw(full = false)
            }
            is MoveResult.Rejected -> {
                // Ink outside the zone is refused: the app's own copy never had it, the redraw clears it.
                status.text = result.message
                pen.requestRedraw(full = true)
            }
        }
    }

    /** Fold lines at 1/3 and 2/3, and the zone of the part being drawn marked on the page. */
    private fun drawZones(canvas: Canvas) {
        val s = state ?: return
        val h = board.height.toFloat()
        val w = board.width.toFloat()
        if (h <= 0f || w <= 0f) return
        for (fold in 1 until MonsterGeometry.ZONES) {
            val y = MaskGeometry.foldRow(board.height, fold).toFloat()
            canvas.drawLine(0f, y, w, y, foldPaint)
        }
        if (s.phase == MonsterPhase.DRAWING) {
            val zone = MonsterGeometry.zone(s.partIndex, h)
            canvas.drawRect(1f, zone.top + 1f, w - 1f, zone.bottom - 1f, zonePaint)
            canvas.drawText(partLabel(s.part), labelPaint.textSize, zone.top + labelPaint.textSize, labelPaint)
        }
    }

    private fun redrawLast() {
        val s = state ?: return
        if (s.phase != MonsterPhase.DRAWING || uncommitted == 0) return
        board.truncate(board.strokeCount - 1)
        uncommitted--
        pen.requestRedraw(full = true)
    }

    private fun onDone() {
        val s = state ?: return
        when (s.phase) {
            MonsterPhase.DRAWING -> {
                if (uncommitted == 0) return
                val partStrokes = board.strokes().takeLast(uncommitted).map { it.stroke }
                state = FoldedMonster.commitPart(s, partStrokes)
                uncommitted = 0
                save()
                applyPhase()
            }
            MonsterPhase.REVEAL -> askName(s)
            else -> Unit
        }
    }

    private fun askName(s: MonsterState) {
        val input = EditText(this)
        AlertDialog.Builder(this)
            .setTitle(R.string.monster_name_prompt)
            .setView(input)
            .setCancelable(false)
            .setPositiveButton(R.string.button_ok) { _, _ ->
                val named = FoldedMonster.name(s, input.text.toString().ifBlank { getString(R.string.monster_unnamed) })
                store.addPicture(toGallery(store.nextPictureId(), named.creatures.last()))
                state = named
                save()
                rebuildInk()
                // A second monster comes back as HANDOVER (B starts), the end as DONE.
                applyPhase()
            }
            .setNegativeButton(R.string.button_cancel, null)
            .show()
    }

    private fun onReady() {
        handover.hide()
        val s = state ?: return
        if (s.phase == MonsterPhase.HANDOVER) {
            state = FoldedMonster.handOver(s)
            save()
        }
        applyPhase()
    }

    private fun save() {
        val s = state ?: return
        store.saveSession(Session(FoldedMonsterCodec.gameId, FoldedMonsterCodec.encode(s)))
    }
}
