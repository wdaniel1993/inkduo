package io.github.wdaniel1993.inkduo.app

import android.os.Bundle
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Prompts
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesCodec
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesSnapshot
import io.github.wdaniel1993.inkduo.core.data.fitInto
import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.ScribbleErase
import io.github.wdaniel1993.inkduo.core.game.InkLine
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.LineTools
import io.github.wdaniel1993.inkduo.core.game.SeamCut
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/**
 * Two Halves (Together): both get the same prompt. Fox draws the left half, Owl the right half,
 * seeing only a strip at the seam of Fox's half. A stroke that starts in the own half may run over
 * the seam and is really cut there. Undo and Redo walk through the lines of the current turn, the
 * eraser removes whole lines of the current player of this turn (Undo brings them back). A
 * half-finished picture survives closing the app and "Back to drawing".
 */
class TwoHalvesActivity : TogetherActivity() {

    private enum class Phase { FOX_DRAW, OWL_DRAW, REVEAL }

    private lateinit var screen: TogetherScreen
    private lateinit var prompt: String
    /** The prompt of the running game (for tests: it must stay through a language switch). */
    internal val currentPrompt: String get() = prompt
    /** The device language: German prompts on a German device, English everywhere else. */
    private val deviceLanguage: String get() = resources.configuration.locales[0].language
    private var phase = Phase.FOX_DRAW
    private var tools = LineTools().apply { startTurn(0, 1) }
    private var leftCount = 0
    private var boardStarted = false
    /**
     * The rectangle the saved drawing was fitted into in this board (null while the drawing
     * fills the board or is a fresh game): a save writes this rectangle, never the window's own
     * shape, so opening at another size and back does not wear the drawing down (BoardFit).
     */
    private var drawingArea: Area? = null
    private val random = Random()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::prompt.isInitialized) outState.putString(KEY_PROMPT, prompt)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        // A recreate (e.g. after the language setting changed) keeps the running game's prompt;
        // only the next prompt is drawn in the new language.
        prompt = savedInstanceState?.getString(KEY_PROMPT) ?: Prompts.next(random, deviceLanguage)
        screen = TogetherScreen(
            this,
            getString(R.string.title_twohalves),
            gameId = GAME_ID,
            onReady = { onReady() },
            onStroke = { stroke -> onStroke(stroke) },
            onDone = { onDone() },
            onUndo = { undo() },
            onRedo = { redo() },
            showAnother = true,
            onRestart = { restartFromMenu() },
            showEraser = true,
            onEraseStroke = { stroke -> eraseStroke(stroke) },
        )
        screen.onAnother = { anotherPrompt() }
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.setAnotherVisible(true)
        screen.board.underlay = { canvas -> drawSeam(canvas) }
        screen.board.example = { canvas -> drawExample(canvas) }
        // Restored once the board has its size: a save from another window is fitted to it.
        screen.board.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            if (!boardStarted && r - l > 0 && b - t > 0) {
                boardStarted = true
                if (!restore()) handoverFox()
                screen.setTools(tools.canUndo(), tools.canRedo())
            }
        }
    }

    /** Restores a half-finished picture; false when there is nothing to continue. */
    private fun restore(): Boolean {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID }
        val boardArea = Area(0f, 0f, screen.board.width.toFloat(), screen.board.height.toFloat())
        val snapshot = session?.let { runCatching { TwoHalvesCodec.decode(it.state) }.getOrNull() }
            ?.fitInto(boardArea) ?: return false
        if (snapshot.groups.isEmpty() && snapshot.phase == 0) return false
        drawingArea = snapshot.area
        prompt = snapshot.prompt
        phase = if (snapshot.phase == 1) Phase.OWL_DRAW else Phase.FOX_DRAW
        val lines = snapshot.groups.mapIndexed { index, pieces ->
            val fox = index < snapshot.foxGroups
            InkLine(pieces, owner = if (fox) 0 else 1, turn = if (fox) 1 else 2)
        }
        tools = LineTools()
        tools.restore(lines, owner = if (phase == Phase.FOX_DRAW) 0 else 1, turn = if (phase == Phase.FOX_DRAW) 1 else 2)
        leftCount = snapshot.leftLayers
        rebuildBoard()
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.setAnotherVisible(false)
        if (phase == Phase.FOX_DRAW) handoverFox() else handoverOwl(back = true)
        return true
    }

    private fun rebuildBoard() {
        val board = screen.board
        board.clearStrokes()
        for (drawn in tools.strokes()) board.add(drawn)
        if (phase == Phase.OWL_DRAW && board.revealStrip != null) board.revealFrom = tools.firstLayerOf(1)
    }

    private fun save() {
        val board = screen.board
        if (board.width == 0 || phase == Phase.REVEAL) return
        if (tools.lines.isEmpty()) {
            saver.post { store.clearSession(GAME_ID) }
            return
        }
        saver.save(
            Session(
                GAME_ID,
                TwoHalvesCodec.encode(
                    TwoHalvesSnapshot(
                        prompt = prompt,
                        phase = if (phase == Phase.OWL_DRAW) 1 else 0,
                        groups = tools.lines.map { it.pieces },
                        foxGroups = tools.lines.count { it.owner == 0 },
                        leftLayers = tools.firstLayerOf(1),
                        area = drawingArea ?: Area(0f, 0f, board.width.toFloat(), board.height.toFloat()),
                    ),
                ),
            ),
        )
    }

    private fun drawSeam(canvas: android.graphics.Canvas) {
        val x = screen.board.width / 2f
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.GRAY
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 2f * resources.displayMetrics.density
            pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 8f), 0f)
        }
        canvas.drawLine(x, 0f, x, screen.board.height.toFloat(), paint)
    }

    /** Example: a dotted line inside the half of the player who is about to draw. */
    private fun drawExample(canvas: android.graphics.Canvas) {
        if (tools.lines.isNotEmpty() || RuleCard.exampleDone(this, GAME_ID)) return
        val w = screen.board.width.toFloat()
        val h = screen.board.height.toFloat()
        val paint = Design.dotted(resources.displayMetrics.density)
        if (phase == Phase.FOX_DRAW) {
            canvas.drawLine(w * 0.12f, h * 0.5f, w * 0.36f, h * 0.32f, paint)
        } else {
            canvas.drawLine(w * 0.64f, h * 0.32f, w * 0.88f, h * 0.5f, paint)
        }
    }

    private fun handoverFox() {
        screen.showHandover(
            getString(R.string.handover_to, Ui.playerName(this, 0)),
            getString(R.string.handover_prompt, getString(R.string.how_twohalves_left), prompt),
            0,
            getString(R.string.title_twohalves),
        )
    }

    private fun handoverOwl(back: Boolean = false) {
        screen.showHandover(
            getString(R.string.handover_to, Ui.playerName(this, 1)),
            getString(R.string.handover_prompt, getString(R.string.how_twohalves_right), prompt),
            1,
            getString(R.string.title_twohalves),
            onBack = if (back) ({ backToFox() }) else null,
        )
    }

    /** "Back to drawing" on Owl's handover: Fox carries on with the same half; his turn's lines stay editable. */
    private fun backToFox() {
        if (phase != Phase.OWL_DRAW) return
        phase = Phase.FOX_DRAW
        tools.resume(0, 1)
        screen.board.revealStrip = null
        screen.board.revealFrom = 0
        onReady()
        save()
    }

    private fun onReady() {
        screen.hideHandover()
        if (phase == Phase.OWL_DRAW) beginOwlView()
        val who = if (phase == Phase.FOX_DRAW) 0 else 1
        val how = getString(if (phase == Phase.FOX_DRAW) R.string.how_twohalves_left else R.string.how_twohalves_right)
        screen.setTurn(who, how)
        screen.setStatus("")
        screen.setTools(tools.canUndo(), tools.canRedo())
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun beginOwlView() {
        // Owl sees only a strip of Fox's half at the seam; her own strokes show in full.
        val strip = Design.dp(this, 40)
        screen.board.revealStrip = android.graphics.Rect(screen.board.width / 2 - strip, 0, screen.board.width / 2, screen.board.height)
        screen.board.revealFrom = tools.firstLayerOf(1)
    }

    private fun onStroke(stroke: Stroke) {
        if (phase == Phase.REVEAL) return
        val board = screen.board
        // Scribble to erase (setting): a tight zigzag over this turn's lines erases what it
        // touches; on empty paper it is ordinary ink.
        if (Settings.isEraseScribble(this, stroke) && tools.erase(stroke, 24f * resources.displayMetrics.density, ScribbleErase.MIN_CROSSINGS)) {
            rebuildBoard()
            save()
            screen.setTools(tools.canUndo(), tools.canRedo())
            screen.pen.requestRedraw(full = false, region = null)
            return
        }
        val seam = board.width / 2f
        val fox = phase == Phase.FOX_DRAW
        val start = stroke.points.first()
        // A stroke has to start in the player's own half; it may run over the seam and is cut
        // there at the crossing point, so a line drawn on both halves can connect at the fold.
        val startsOwn = if (fox) start.x <= seam else start.x >= seam
        val pieces = if (startsOwn) SeamCut.cut(stroke, seam, fox) else emptyList()
        if (pieces.isEmpty()) {
            screen.setStatus(getString(R.string.twohalves_wrong_half))
            screen.pen.requestRedraw(full = false, region = stroke.bounds(24f * resources.displayMetrics.density))
            return
        }
        val exampleShown = !RuleCard.exampleDone(this, GAME_ID)
        tools.add(InkLine(pieces, owner = if (fox) 0 else 1, turn = tools.turn))
        rebuildBoard()
        screen.setAnotherVisible(false)
        screen.setStatus("")
        screen.setTools(tools.canUndo(), tools.canRedo())
        save()
        if (exampleShown) {
            RuleCard.markExampleDone(this, GAME_ID)
            screen.pen.requestRedraw(full = false, region = null)
        } else {
            screen.pen.requestRedraw(full = false, region = stroke.bounds(24f * resources.displayMetrics.density))
        }
    }

    /** The eraser: a stroke over the current player's lines of this turn removes whole lines. */
    private fun eraseStroke(stroke: Stroke) {
        if (phase == Phase.REVEAL) return
        val hit = tools.erase(stroke, 24f * resources.displayMetrics.density)
        if (hit) {
            rebuildBoard()
            save()
            screen.setTools(tools.canUndo(), tools.canRedo())
        }
        // The eraser stroke itself is never ink on the page: the whole board is refreshed without it.
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun undo() {
        if (phase == Phase.REVEAL || !tools.canUndo()) return
        tools.undo()
        rebuildBoard()
        save()
        screen.setTools(tools.canUndo(), tools.canRedo())
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun redo() {
        if (phase == Phase.REVEAL || !tools.canRedo()) return
        tools.redo()
        rebuildBoard()
        save()
        screen.setTools(tools.canUndo(), tools.canRedo())
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun onDone() {
        when (phase) {
            Phase.FOX_DRAW -> {
                if (tools.lines.none { it.owner == 0 }) return
                leftCount = tools.firstLayerOf(1)
                phase = Phase.OWL_DRAW
                tools.startTurn(1, 2)
                save()
                handoverOwl(back = true)
            }
            Phase.OWL_DRAW -> reveal()
            Phase.REVEAL -> Unit
        }
    }

    private fun reveal() {
        phase = Phase.REVEAL
        val board = screen.board
        val picture = GalleryPicture(
            id = store.nextPictureId(),
            game = GAME_ID,
            title = prompt,
            createdAt = System.currentTimeMillis(),
            width = board.width.toFloat(),
            height = board.height.toFloat(),
            layers = tools.strokes(),
        )
        saver.post { store.addPicture(picture) }
        saver.post { store.clearSession(GAME_ID) }
        screen.board.revealStrip = null
        screen.showReveal(RevealView(this, picture, prompt) { restart() })
    }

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

    /** Another prompt before the first line: nothing is drawn yet, so nothing to save. */
    private fun anotherPrompt() {
        if (tools.lines.isNotEmpty() || phase == Phase.REVEAL) return
        prompt = Prompts.next(random, deviceLanguage)
        screen.setPrompt(getString(R.string.prompt_line, prompt))
    }

    private fun restart() {
        tools = LineTools().apply { startTurn(0, 1) }
        drawingArea = null
        leftCount = 0
        phase = Phase.FOX_DRAW
        prompt = Prompts.next(random, deviceLanguage)
        screen.hideReveal()
        screen.board.clearStrokes()
        screen.board.revealStrip = null
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.setAnotherVisible(true)
        screen.setTools(tools.canUndo(), tools.canRedo())
        saver.post { store.clearSession(GAME_ID) }
        handoverFox()
    }

    override fun onStart() {
        super.onStart()
        screen.pen.onStart()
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
        private const val KEY_PROMPT = "inkduo.prompt"


        const val GAME_ID = "twoHalves"
    }
}
