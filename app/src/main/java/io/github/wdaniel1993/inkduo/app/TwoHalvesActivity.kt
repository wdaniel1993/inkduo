package io.github.wdaniel1993.inkduo.app

import android.os.Bundle
import io.github.wdaniel1993.inkduo.R
import io.github.wdaniel1993.inkduo.core.data.GalleryPicture
import io.github.wdaniel1993.inkduo.core.data.Prompts
import io.github.wdaniel1993.inkduo.core.data.Session
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesCodec
import io.github.wdaniel1993.inkduo.core.data.TwoHalvesSnapshot
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.game.SeamCut
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/**
 * Two Halves (Together): both get the same prompt. Fox draws the left half, Owl the right half,
 * seeing only a strip at the seam of Fox's half. A stroke that starts in the own half may run over
 * the seam and is really cut there (the crossing point ends the piece; coming back starts another).
 * Then the two halves are revealed as one picture and saved to the gallery. A half-finished
 * picture survives closing the app.
 */
class TwoHalvesActivity : TogetherActivity() {

    private enum class Phase { FOX_DRAW, OWL_DRAW, REVEAL }

    private lateinit var screen: TogetherScreen
    private lateinit var prompt: String
    private var phase = Phase.FOX_DRAW
    private val strokes = ArrayList<DrawnStroke>()

    /** One pen stroke may become several pieces at the seam; Undo takes the whole group back. */
    private val groups = ArrayList<List<Stroke>>()
    private var foxGroups = 0
    private var leftCount = 0
    private val random = Random()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startSession()
        prompt = Prompts.next(random)
        screen = TogetherScreen(
            this,
            getString(R.string.title_twohalves),
            gameId = GAME_ID,
            onReady = { onReady() },
            onStroke = { stroke -> onStroke(stroke) },
            onDone = { onDone() },
            onUndo = { undo() },
            showAnother = true,
            onRestart = { restartFromMenu() },
        )
        screen.onAnother = { anotherPrompt() }
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.setAnotherVisible(true)
        screen.board.underlay = { canvas -> drawSeam(canvas) }
        screen.board.example = { canvas -> drawExample(canvas) }
        if (!restore()) handoverFox()
    }

    /** Restores a half-finished picture; false when there is nothing to continue. */
    private fun restore(): Boolean {
        val session = store.loadSession(GAME_ID)?.takeIf { it.game == GAME_ID }
        val snapshot = session?.let { runCatching { TwoHalvesCodec.decode(it.state) }.getOrNull() } ?: return false
        if (snapshot.groups.isEmpty() && snapshot.phase == 0) return false
        prompt = snapshot.prompt
        phase = if (snapshot.phase == 1) Phase.OWL_DRAW else Phase.FOX_DRAW
        groups.clear()
        groups.addAll(snapshot.groups)
        foxGroups = snapshot.foxGroups
        leftCount = snapshot.leftLayers
        strokes.clear()
        groups.forEachIndexed { index, pieces ->
            val style = InkStyle.SOLID
            for (piece in pieces) strokes.add(DrawnStroke(style, piece))
        }
        screen.board.clearStrokes()
        for (drawn in strokes) screen.board.add(drawn)
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.setAnotherVisible(false)
        if (phase == Phase.FOX_DRAW) handoverFox() else handoverOwl()
        return true
    }

    /** Restart from the header menu: at any moment; asks only when something has been drawn. */
    private fun restartFromMenu() {
        if (groups.isEmpty()) {
            restart()
            return
        }
        android.app.AlertDialog.Builder(this)
            .setMessage(R.string.restart_confirm)
            .setPositiveButton(R.string.menu_restart) { _, _ -> restart() }
            .setNegativeButton(R.string.button_cancel, null)
            .show()
    }

    /** Another prompt before the first line: nothing is drawn yet, so nothing to save. */
    private fun anotherPrompt() {
        if (groups.isNotEmpty() || phase == Phase.REVEAL) return
        prompt = Prompts.next(random)
        screen.setPrompt(getString(R.string.prompt_line, prompt))
    }

    private fun save() {
        val board = screen.board
        if (board.width == 0 || phase == Phase.REVEAL) return
        if (groups.isEmpty()) {
            // Nothing is drawn any more (e.g. the last line was undone): drop the old session.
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
                        groups = groups.map { it.toList() },
                        foxGroups = foxGroups,
                        leftLayers = leftCount,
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
        if (strokes.isNotEmpty() || RuleCard.exampleDone(this, GAME_ID)) return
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

    /** "Back to drawing" on Owl's handover: Fox carries on with the same half. */
    private fun backToFox() {
        if (phase != Phase.OWL_DRAW) return
        phase = Phase.FOX_DRAW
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
        screen.pen.requestRedraw(full = false, region = null)
    }

    private fun beginOwlView() {
        // Owl sees only a strip of Fox's half at the seam; her own strokes show in full.
        val strip = Design.dp(this, 40)
        screen.board.revealStrip = android.graphics.Rect(screen.board.width / 2 - strip, 0, screen.board.width / 2, screen.board.height)
        screen.board.revealFrom = leftCount
    }

    private fun onStroke(stroke: Stroke) {
        if (phase == Phase.REVEAL) return
        val board = screen.board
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
        val style = InkStyle.SOLID
        for (piece in pieces) {
            val drawn = DrawnStroke(style, piece)
            strokes.add(drawn)
            board.add(drawn)
        }
        groups.add(pieces)
        screen.setAnotherVisible(false)
        screen.setStatus("")
        save()
        if (exampleShown) {
            RuleCard.markExampleDone(this, GAME_ID)
            screen.pen.requestRedraw(full = false, region = null)
        } else {
            screen.pen.requestRedraw(full = false, region = stroke.bounds(24f * resources.displayMetrics.density))
        }
    }

    private fun onDone() {
        when (phase) {
            Phase.FOX_DRAW -> {
                foxGroups = groups.size
                leftCount = strokes.size
                phase = Phase.OWL_DRAW
                save()
                handoverOwl(back = true)
            }
            Phase.OWL_DRAW -> reveal()
            Phase.REVEAL -> Unit
        }
    }

    private fun undo() {
        if (phase == Phase.REVEAL || groups.isEmpty()) return
        if (phase == Phase.OWL_DRAW && groups.size <= foxGroups) return
        val removed = groups.removeAt(groups.size - 1)
        repeat(removed.size) { if (strokes.isNotEmpty()) strokes.removeAt(strokes.size - 1) }
        screen.board.truncate(strokes.size)
        save()
        screen.pen.requestRedraw(full = false, region = null)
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
            layers = strokes.toList(),
        )
        saver.post { store.addPicture(picture) }
        saver.post { store.clearSession(GAME_ID) }
        screen.board.revealStrip = null
        screen.showReveal(RevealView(this, picture, prompt) { restart() })
    }

    private fun restart() {
        strokes.clear()
        groups.clear()
        foxGroups = 0
        leftCount = 0
        phase = Phase.FOX_DRAW
        prompt = Prompts.next(random)
        screen.hideReveal()
        screen.board.clearStrokes()
        screen.board.revealStrip = null
        screen.setPrompt(getString(R.string.prompt_line, prompt))
        screen.setAnotherVisible(true)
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
        const val GAME_ID = "twoHalves"
    }
}
