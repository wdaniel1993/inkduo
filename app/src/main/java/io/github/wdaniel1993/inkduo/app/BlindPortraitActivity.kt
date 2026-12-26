package io.github.wdaniel1993.inkduo.app

import android.os.Bundle
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.BlindPortraitCodec
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.PortraitSnapshot
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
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
    private val foxStrokes = ArrayList<Stroke>()
    private val owlStrokes = ArrayList<Stroke>()
    private var drawing = false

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
            onRestart = { restartFromMenu() },
        )
        screen.board.hideInk = true
        if (!restore()) handoverFox()
    }

    /** Restores a half-finished portrait; false when there is nothing to continue. */
    private fun restore(): Boolean {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID }
        val snapshot = session?.let { runCatching { BlindPortraitCodec.decode(it.state) }.getOrNull() } ?: return false
        if (snapshot.fox.isEmpty() && snapshot.owl.isEmpty() && snapshot.phase == 0) return false
        phase = if (snapshot.phase == 1) Phase.OWL_DRAW else Phase.FOX_DRAW
        foxStrokes.clear(); foxStrokes.addAll(snapshot.fox)
        owlStrokes.clear(); owlStrokes.addAll(snapshot.owl)
        if (phase == Phase.FOX_DRAW) handoverFox() else handoverOwl()
        return true
    }

    private fun save() {
        if (phase == Phase.REVEAL) return
        if (foxStrokes.isEmpty() && owlStrokes.isEmpty()) {
            // Nothing is drawn any more: drop the old session instead of leaving it on disk.
            saver.post { store.clearSession(GAME_ID) }
            return
        }
        saver.save(
            Session(
                GAME_ID,
                BlindPortraitCodec.encode(
                    PortraitSnapshot(if (phase == Phase.OWL_DRAW) 1 else 0, foxStrokes.toList(), owlStrokes.toList()),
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
        onReady()
        save()
    }

    private fun onReady() {
        screen.hideHandover()
        // Blind: pen input on, the raw surface told to draw nothing: no live ink, no redrawn ink.
        drawing = true
        screen.pen.setInkVisible(false)
        val who = if (phase == Phase.FOX_DRAW) 0 else 1
        val what = getString(if (phase == Phase.FOX_DRAW) R.string.how_portrait_owl else R.string.how_portrait_fox)
        screen.setTurn(who, what)
        screen.setStatus("")
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun onStroke(stroke: Stroke) {
        if (phase == Phase.REVEAL) return
        if (phase == Phase.FOX_DRAW) foxStrokes.add(stroke) else owlStrokes.add(stroke)
        save()
        // The page refreshes where the stroke landed and stays blank: the ink is invisible.
        screen.pen.requestRedraw(full = false, region = stroke.bounds(24f * resources.displayMetrics.density))
    }

    private fun onDone() {
        when (phase) {
            Phase.FOX_DRAW -> {
                phase = Phase.OWL_DRAW
                drawing = false
                save()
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
        if (phase == Phase.REVEAL) return
        val list = if (phase == Phase.FOX_DRAW) foxStrokes else owlStrokes
        if (list.isEmpty()) return
        list.removeAt(list.size - 1)
        save()
        screen.pen.requestRedraw(full = false, region = null)
    }

    /**
     * Both portraits side by side in one picture: Fox's drawing of Owl on the left, Owl's drawing
     * of Fox on the right. Each is scaled by half on both axes, so nothing is squeezed.
     */
    private fun combined(): List<DrawnStroke> {
        val half = screen.board.width / 2f
        fun place(strokes: List<Stroke>, offset: Float, player: Int): List<DrawnStroke> = strokes.map { stroke ->
            DrawnStroke(InkStyle.SOLID, Stroke(stroke.points.map { p -> InkPoint(offset + p.x * 0.5f, p.y * 0.5f, p.pressure) }))
        }
        val out = ArrayList<DrawnStroke>()
        out += place(foxStrokes, 0f, 0)
        out += place(owlStrokes, half, 1)
        return out
    }

    /** For tests: whether the raw surface is allowed to draw ink right now. */
    internal fun inkVisibleNow(): Boolean = screen.pen.inkVisible

    /** Restart from the header menu: at any moment; asks only when something has been drawn. */
    private fun restartFromMenu() {
        if (foxStrokes.isEmpty() && owlStrokes.isEmpty()) {
            restart()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setMessage(R.string.restart_confirm)
            .setPositiveButton(R.string.menu_restart) { _, _ -> restart() }
            .setNegativeButton(R.string.button_cancel, null)
            .show()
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
        val captions = Pair(getString(R.string.portrait_reveal_owl), getString(R.string.portrait_reveal_fox))
        screen.showReveal(RevealView(this, picture, "", captions) { restart() })
    }

    private fun restart() {
        foxStrokes.clear()
        owlStrokes.clear()
        phase = Phase.FOX_DRAW
        drawing = false
        screen.hideReveal()
        screen.setStatus("")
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
