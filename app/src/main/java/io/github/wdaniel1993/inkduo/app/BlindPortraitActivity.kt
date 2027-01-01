package io.github.wdaniel1993.inkduo.app

import android.os.Bundle
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.BlindPortraitCodec
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.PortraitSnapshot
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.fitInto
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkLine
import io.github.wdaniel1993.inkduo.core.game.LineTools
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * Blind Portrait (Together): Fox draws Owl and Owl draws Fox while the ink stays hidden — the raw
 * surface draws nothing (no live stroke, no redrawn stroke), the ink is simply invisible until the
 * end. Then both portraits are revealed side by side and saved to the gallery. A half-finished
 * portrait survives closing the app, and ink stays hidden through sleep and wake.
 */
class BlindPortraitActivity : TogetherActivity() {

    private enum class Phase { FOX_DRAW, OWL_DRAW, REVEAL }

    private lateinit var screen: TogetherScreen
    private var phase = Phase.FOX_DRAW
    private var tools = LineTools().apply { startTurn(0, 1) }
    private val foxStrokes: List<Stroke> get() = tools.lines.filter { it.owner == 0 }.flatMap { it.pieces }
    private val owlStrokes: List<Stroke> get() = tools.lines.filter { it.owner == 1 }.flatMap { it.pieces }
    private var drawing = false
    private var boardStarted = false
    /** The rectangle a restored portrait was fitted into; a save keeps it (see BoardFit). */
    private var drawingArea: Area? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        screen = TogetherScreen(
            this,
            getString(R.string.title_blindportrait),
            gameId = "blindPortrait",
            onReady = { onReady() },
            onStroke = { stroke -> onStroke(stroke) },
            onDone = { onDone() },
            onUndo = { undo() },
            onRedo = { redo() },
            onRestart = { restartFromMenu() },
        )
        screen.board.hideInk = true
        // Restored once the board has its size: a save from another window is fitted to it.
        screen.board.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (!boardStarted && r - l > 0 && b - t > 0) {
                boardStarted = true
                if (!restore()) handoverFox()
            }
        }
    }

    /** Restores a half-finished portrait; false when there is nothing to continue. */
    private fun restore(): Boolean {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID }
        val boardArea = Area(0f, 0f, screen.board.width.toFloat(), screen.board.height.toFloat())
        val snapshot = session?.let { runCatching { BlindPortraitCodec.decode(it.state) }.getOrNull() }
            ?.fitInto(boardArea) ?: return false
        if (snapshot.fox.isEmpty() && snapshot.owl.isEmpty() && snapshot.phase == 0) return false
        if (snapshot.fox.isEmpty() && snapshot.owl.isEmpty()) return false
        drawingArea = snapshot.area
        phase = if (snapshot.phase == 1) Phase.OWL_DRAW else Phase.FOX_DRAW
        val lines = snapshot.fox.map { InkLine(listOf(it), owner = 0, turn = 1) } +
            snapshot.owl.map { InkLine(listOf(it), owner = 1, turn = 2) }
        tools = LineTools()
        tools.restore(lines, owner = if (phase == Phase.FOX_DRAW) 0 else 1, turn = if (phase == Phase.FOX_DRAW) 1 else 2)
        if (phase == Phase.FOX_DRAW) handoverFox() else handoverOwl(back = true)
        return true
    }

    private fun save() {
        if (phase == Phase.REVEAL) return
        if (tools.lines.isEmpty()) {
            // Nothing is drawn any more: drop the old session instead of leaving it on disk.
            saver.post { store.clearSession(GAME_ID) }
            return
        }
        saver.save(
            Session(
                GAME_ID,
                BlindPortraitCodec.encode(
                    PortraitSnapshot(
                        if (phase == Phase.OWL_DRAW) 1 else 0,
                        foxStrokes,
                        owlStrokes,
                        drawingArea ?: Area(0f, 0f, screen.board.width.toFloat(), screen.board.height.toFloat()),
                    ),
                ),
            ),
        )
    }

    private fun handoverFox() {
        screen.showHandover(
            getString(R.string.handover_to, Ui.playerName(this, 0)),
            getString(R.string.portrait_handover_line, Ui.playerName(this, 1)),
            0,
            getString(R.string.title_blindportrait),
        )
    }

    private fun handoverOwl(back: Boolean = false) {
        screen.showHandover(
            getString(R.string.handover_to, Ui.playerName(this, 1)),
            getString(R.string.portrait_handover_line, Ui.playerName(this, 0)),
            1,
            getString(R.string.title_blindportrait),
            onBack = if (back) ({ backToFox() }) else null,
        )
    }

    /** "Back to drawing" on Owl's handover: Fox carries on drawing Owl, ink hidden again. */
    private fun backToFox() {
        if (phase != Phase.OWL_DRAW) return
        phase = Phase.FOX_DRAW
        tools.resume(0, 1)
        onReady()
        save()
    }

    private fun onReady() {
        screen.hideHandover()
        screen.setTools(tools.canUndo(), tools.canRedo())
        // Blind: pen input on, the raw surface told to draw nothing: no live ink, no redrawn ink.
        drawing = true
        screen.pen.setInkVisible(false)
        val who = if (phase == Phase.FOX_DRAW) 0 else 1
        val what = if (phase == Phase.FOX_DRAW) {
            getString(R.string.how_portrait_owl, Ui.playerName(this, 1))
        } else {
            getString(R.string.how_portrait_fox, Ui.playerName(this, 0))
        }
        screen.setTurn(who, what)
        screen.setStatus("")
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun onStroke(stroke: Stroke) {
        if (phase == Phase.REVEAL) return
        tools.add(InkLine(listOf(stroke), owner = if (phase == Phase.FOX_DRAW) 0 else 1, turn = tools.turn))
        save()
        screen.setTools(tools.canUndo(), tools.canRedo())
        // The page refreshes where the stroke landed and stays blank: the ink is invisible.
        screen.pen.requestRedraw(full = false, region = stroke.bounds(24f * resources.displayMetrics.density))
    }

    private fun onDone() {
        when (phase) {
            Phase.FOX_DRAW -> {
                if (tools.lines.none { it.owner == 0 }) return
                phase = Phase.OWL_DRAW
                drawing = false
                tools.startTurn(1, 2)
                save()
                screen.setTools(tools.canUndo(), tools.canRedo())
                screen.pen.setInkVisible(true)
                handoverOwl(back = true)
            }
            Phase.OWL_DRAW -> {
                screen.pen.setInkVisible(true)
                reveal()
            }
            Phase.REVEAL -> Unit
        }
    }

    private fun undo() {
        if (phase == Phase.REVEAL || !tools.canUndo()) return
        tools.undo()
        save()
        screen.setTools(tools.canUndo(), tools.canRedo())
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun redo() {
        if (phase == Phase.REVEAL || !tools.canRedo()) return
        tools.redo()
        save()
        screen.setTools(tools.canUndo(), tools.canRedo())
        screen.pen.requestRedraw(full = false, region = null)
    }

    /**
     * Both portraits side by side in one picture: Fox's drawing of Owl on the left, Owl's drawing
     * of Fox on the right. Each is scaled by half on both axes, so nothing is squeezed.
     */
    private fun combined(): List<DrawnStroke> {
        val half = screen.board.width / 2f
        fun place(strokes: List<Stroke>, offset: Float): List<DrawnStroke> = strokes.map { stroke ->
            DrawnStroke(InkStyle.SOLID, Stroke(stroke.points.map { p -> InkPoint(offset + p.x * 0.5f, p.y * 0.5f, p.pressure) }))
        }
        val out = ArrayList<DrawnStroke>()
        out += place(foxStrokes, 0f)
        out += place(owlStrokes, half)
        return out
    }

    /** For tests: whether the raw surface is allowed to draw ink right now. */
    internal fun inkVisibleNow(): Boolean = screen.pen.inkVisible

    /** Restart from the header menu: at any moment; asks only when something has been drawn. */
    private fun restartFromMenu() {
        if (tools.lines.isEmpty()) {
            restart()
            return
        }
        GameDialogs.alert(
            screen.pen,
            android.app.AlertDialog.Builder(this).setMessage(R.string.restart_confirm),
            positive = R.string.menu_restart,
            onPositive = { restart() },
            negative = R.string.button_cancel,
        )
    }

    private fun reveal() {
        phase = Phase.REVEAL
        val board = screen.board
        val picture = GalleryPicture(
            id = store.nextPictureId(),
            game = "blindPortrait",
            title = getString(R.string.portrait_reveal_title),
            createdAt = System.currentTimeMillis(),
            width = board.width.toFloat(),
            height = board.height / 2f,
            layers = combined(),
        )
        saver.post { store.addPicture(picture) }
        saver.post { store.clearSession(GAME_ID) }
        // Left: Owl drawn by Fox. Right: Fox drawn by Owl.
        val captions = Pair(
            getString(R.string.portrait_reveal_owl, Ui.playerName(this, 1), Ui.playerName(this, 0)),
            getString(R.string.portrait_reveal_fox, Ui.playerName(this, 0), Ui.playerName(this, 1)),
        )
        screen.showReveal(RevealView(this, picture, "", captions) { restart() })
    }

    private fun restart() {
        tools = LineTools().apply { startTurn(0, 1) }
        drawingArea = null
        phase = Phase.FOX_DRAW
        drawing = false
        screen.hideReveal()
        screen.setStatus("")
        screen.setTools(false, false)
        saver.post { store.clearSession(GAME_ID) }
        handoverFox()
    }

    override fun onStart() {
        super.onStart()
        screen.pen.onStart()
        // After sleep and wake the raw surface may come back ready to draw: hide it again.
        if (drawing && phase != Phase.REVEAL) {
            screen.pen.setInkVisible(false)
            screen.pen.requestRedraw(full = false, region = null)
        }
    }

    override fun onStop() {
        screen.pen.onStop()
        save()
        saver.flush()
        super.onStop()
    }

    override fun onDestroy() {
        screen.pen.onDestroy()
        super.onDestroy()
    }

    companion object {
        const val GAME_ID = "blindPortrait"
    }
}
