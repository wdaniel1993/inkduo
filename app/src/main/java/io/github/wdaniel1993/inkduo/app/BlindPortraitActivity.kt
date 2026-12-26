package io.github.wdaniel1993.inkduo.app

import android.os.Bundle
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.styleFor
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke

/**
 * Blind Portrait (Together): Fox draws Owl and Owl draws Fox while the ink stays hidden — the
 * page is wiped after every stroke and the drawing lives only in memory. Then both portraits are
 * revealed side by side and saved to the gallery.
 */
class BlindPortraitActivity : TogetherActivity() {

    private enum class Phase { FOX_DRAW, OWL_DRAW, REVEAL }

    private lateinit var screen: TogetherScreen
    private var phase = Phase.FOX_DRAW
    private val foxStrokes = ArrayList<Stroke>()
    private val owlStrokes = ArrayList<Stroke>()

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
        )
        screen.board.hideInk = true
        handoverFox()
    }

    private fun handoverFox() {
        screen.showHandover(
            getString(R.string.handover_to, Ui.playerName(this, 0)),
            getString(R.string.portrait_handover_line, Ui.playerName(this, 1)),
            0,
            getString(R.string.title_blindportrait),
        )
    }

    private fun handoverOwl() {
        screen.showHandover(
            getString(R.string.handover_to, Ui.playerName(this, 1)),
            getString(R.string.portrait_handover_line, Ui.playerName(this, 0)),
            1,
            getString(R.string.title_blindportrait),
        )
    }

    private fun onReady() {
        screen.hideHandover()
        // Blind: pen input on, the live raw ink off; the page is wiped after every stroke.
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
        // The page is wiped where the stroke landed: the ink stays hidden, the screen refreshes.
        screen.pen.requestRedraw(full = false, region = stroke.bounds(24f * resources.displayMetrics.density))
    }

    private fun onDone() {
        when (phase) {
            Phase.FOX_DRAW -> {
                phase = Phase.OWL_DRAW
                screen.pen.setInkVisible(true)
                handoverOwl()
            }
            Phase.OWL_DRAW -> {
                screen.pen.setInkVisible(true)
                reveal()
            }
            Phase.REVEAL -> Unit
        }
    }

    private fun undo() {
        val list = if (phase == Phase.FOX_DRAW) foxStrokes else owlStrokes
        if (list.isEmpty()) return
        list.removeAt(list.size - 1)
        screen.pen.requestRedraw(full = false, region = null)
    }

    /**
     * Both portraits side by side in one picture: Fox's drawing of Owl on the left, Owl's drawing
     * of Fox on the right. Each is scaled by half on both axes, so nothing is squeezed.
     */
    private fun combined(): List<DrawnStroke> {
        val half = screen.board.width / 2f
        fun place(strokes: List<Stroke>, offset: Float, player: Int): List<DrawnStroke> = strokes.map { stroke ->
            DrawnStroke(styleFor(player), Stroke(stroke.points.map { p -> InkPoint(offset + p.x * 0.5f, p.y * 0.5f, p.pressure) }))
        }
        val out = ArrayList<DrawnStroke>()
        out += place(foxStrokes, 0f, 0)
        out += place(owlStrokes, half, 1)
        return out
    }

    /** For tests: whether the raw surface is allowed to draw ink right now. */
    internal fun inkVisibleNow(): Boolean = screen.pen.inkVisible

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
        // Left: Owl drawn by Fox. Right: Fox drawn by Owl.
        val captions = Pair(getString(R.string.portrait_reveal_owl), getString(R.string.portrait_reveal_fox))
        screen.showReveal(RevealView(this, picture, "", captions) { restart() })
    }

    private fun restart() {
        foxStrokes.clear()
        owlStrokes.clear()
        phase = Phase.FOX_DRAW
        screen.hideReveal()
        screen.setStatus("")
        handoverFox()
    }

    override fun onStart() {
        super.onStart()
        screen.pen.onStart()
    }

    override fun onStop() {
        screen.pen.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        screen.pen.onDestroy()
        super.onDestroy()
    }
}
