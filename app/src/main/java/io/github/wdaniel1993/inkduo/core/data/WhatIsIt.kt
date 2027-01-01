package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.Area
import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random

/** One picture of "What Is It?": a secret prompt, the drawing and the other player's handwritten guess. */
data class WhatIsItPicture(
    val prompt: String,
    val drawing: List<Stroke> = emptyList(),
    val guess: List<Stroke> = emptyList(),
)

/** The four pictures and the turn being played (0..7); turn 8 means the game is finished. */
data class WhatIsItSnapshot(
    val pictures: List<WhatIsItPicture>,
    val turn: Int,
    /** The board rectangle the pictures were drawn on; null in saves from before window fitting. */
    val area: Area? = null,
)

/** A save from another window fitted into [target]: one uniform scale, centred, never stretched. */
fun WhatIsItSnapshot.fitInto(target: Area): WhatIsItSnapshot {
    val f = frameFor(area, target) ?: return this
    fun picture(p: WhatIsItPicture) = p.copy(drawing = p.drawing.map { f.map(it) }, guess = p.guess.map { f.map(it) })
    return copy(pictures = pictures.map { picture(it) }, area = f.map(checkNotNull(area)))
}

/**
 * The eight turns of What Is It?: Fox draws 1, Owl guesses 1 and draws 2, Fox guesses 2 and
 * draws 3, Owl guesses 3 and draws 4, Fox guesses 4. Handover only when the tablet changes
 * hands: turns 1, 3, 5 and 7 (four times).
 */
object WhatIsItRules {
    const val MAX_LINES = 10
    const val PICTURES = 4
    const val TURNS = 8
    val TURN_PLAYER = intArrayOf(0, 1, 1, 0, 0, 1, 1, 0)
    val TURN_PICTURE = intArrayOf(0, 0, 1, 1, 2, 2, 3, 3)
    // 0 = drawing, 1 = guessing (handwritten)
    val TURN_KIND = intArrayOf(0, 1, 0, 1, 0, 1, 0, 1)

    fun player(turn: Int): Int = TURN_PLAYER[turn]
    fun picture(turn: Int): Int = TURN_PICTURE[turn]
    fun kind(turn: Int): Int = TURN_KIND[turn]

    /** Who makes stage 0 (drawing) or 1 (guess) of picture [picture], from the turn list. */
    fun stagePlayer(picture: Int, stage: Int): Int =
        player((0 until TURNS).first { picture(it) == picture && kind(it) == stage })

    /** The tablet changes hands after turns 0, 2, 4, 6: four handover pages in one game. */
    fun needsHandover(turn: Int): Boolean = turn in 1 until TURNS && player(turn) != player(turn - 1)

    /** Drawing turns take at most ten lines; the handwritten guess has no line limit. */
    fun lineLimit(kind: Int): Int = if (kind == 1) Int.MAX_VALUE else MAX_LINES

    fun canAddLine(current: Int, kind: Int): Boolean = current < lineLimit(kind)

    /** What the player of this turn may see: only the drawing when guessing, nothing when drawing. */
    fun previous(turn: Int, picture: WhatIsItPicture): List<Stroke>? =
        if (kind(turn) == 1) picture.drawing else null
}

object WhatIsItCodec : StateCodec<WhatIsItSnapshot> {
    override val gameId = "whatIsIt"

    override fun encode(state: WhatIsItSnapshot): Json = obj(
        "turn" to Json.Num(state.turn.toDouble()),
        "area" to (state.area?.toJson() ?: Json.Null),
        "pictures" to arr(state.pictures.map { p ->
            obj(
                "prompt" to Json.Str(p.prompt),
                "drawing" to arr(p.drawing.map { it.toJson() }),
                "guess" to arr(p.guess.map { it.toJson() }),
            )
        }),
    )

    override fun decode(json: Json): WhatIsItSnapshot {
        val o = json as Json.Obj
        val turn = o.int("turn")
        require(turn in 0..WhatIsItRules.TURNS) { "what-is-it turn out of range: $turn" }
        val pictures = o.arr("pictures").items.map { item ->
            val c = item as Json.Obj
            WhatIsItPicture(
                prompt = c.str("prompt"),
                drawing = c.arr("drawing").items.map { it.toStroke() },
                guess = c.arr("guess").items.map { it.toStroke() },
            )
        }
        require(pictures.size == WhatIsItRules.PICTURES) { "what is it has four pictures" }
        require(pictures.all { it.prompt.isNotBlank() }) { "every picture has a prompt" }
        return WhatIsItSnapshot(pictures, turn, (o.fields["area"] as? Json.Obj)?.toArea())
    }
}

/**
 * Composes one picture into a gallery picture: the drawing on top and the handwritten guess
 * below, two bands, each with its caption line at the top.
 */
object WhatIsItCompose {
    fun layers(
        picture: WhatIsItPicture,
        boardWidth: Float,
        boardHeight: Float,
        pictureWidth: Float,
        pictureHeight: Float,
    ): List<DrawnStroke> {
        require(boardWidth > 0f && boardHeight > 0f && pictureWidth > 0f && pictureHeight > 0f) { "sizes must be positive" }
        val band = pictureHeight / 2f
        val out = ArrayList<DrawnStroke>()
        fun add(source: List<Stroke>, index: Int) {
            if (source.isEmpty()) return
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (s in source) for (p in s.points) {
                minX = minOf(minX, p.x); minY = minOf(minY, p.y)
                maxX = maxOf(maxX, p.x); maxY = maxOf(maxY, p.y)
            }
            val bw = (maxX - minX).coerceAtLeast(1f)
            val bh = (maxY - minY).coerceAtLeast(1f)
            val natural = pictureWidth / boardWidth
            // Each band keeps a caption line of its own at the top: the step sits below it.
            val captionZone = band * 0.17f
            val inkBand = band - captionZone
            val scale = minOf(pictureWidth * 0.88f / bw, inkBand * 0.90f / bh, 1.5f * natural)
            val offsetX = (pictureWidth - bw * scale) / 2f
            val offsetY = index * band + captionZone + (inkBand - bh * scale) / 2f
            source.forEach { stroke ->
                val points = stroke.points.map { p ->
                    InkPoint(offsetX + (p.x - minX) * scale, offsetY + (p.y - minY) * scale, p.pressure)
                }
                out.add(DrawnStroke(InkStyle.SOLID, Stroke(points)))
            }
        }
        add(picture.drawing, 0)
        add(picture.guess, 1)
        return out
    }
}

/** About forty funny What Is It? prompts per language: one subject with one twist. */
object WhatIsItPrompts {
    val allEn: List<String> = listOf(
        "A snail late for work",
        "A cat afraid of milk",
        "A detective who is a pigeon",
        "A vampire at the dentist",
        "A knight afraid of heights",
        "A dragon who cannot swim",
        "A robot on holiday",
        "A ghost with a cold",
        "A pirate doing the laundry",
        "An owl who needs glasses",
        "A bear on a bicycle",
        "A snowman in the sun",
        "A whale in a bathtub",
        "A witch teaching maths",
        "A penguin selling ice cream",
        "A dog driving a bus",
        "A crocodile at the hairdresser",
        "A llama in an elevator",
        "A king who lost his crown",
        "A giraffe hiding behind a flower",
        "A mermaid with a broken phone",
        "A monster who loves vegetables",
        "A superhero afraid of cats",
        "A cactus who wants a hug",
        "An elephant in a phone booth",
        "A duck doing karate",
        "A squirrel on a diet",
        "A farmer growing stars",
        "A tourist in a lighthouse",
        "A baker who bakes bridges",
        "A fish with a job",
        "A sheep counting people",
        "A frog wearing a crown",
        "A fox whispering a secret",
        "A turtle in a hurry",
        "A postman at the zoo",
        "A vampire eating pizza",
        "A bird who only swims",
        "A robot at a concert",
        "A rabbit frying burgers",
    )

    val allDe: List<String> = listOf(
        "Eine Schnecke kommt zu spät zur Arbeit",
        "Eine Katze mit Angst vor Milch",
        "Ein Detektiv, der eine Taube ist",
        "Ein Vampir beim Zahnarzt",
        "Ein Ritter mit Höhenangst",
        "Ein Drache, der nicht schwimmen kann",
        "Ein Roboter im Urlaub",
        "Ein Gespenst mit Schnupfen",
        "Ein Pirat beim Wäschewaschen",
        "Eine Eule, die eine Brille braucht",
        "Ein Bär auf dem Fahrrad",
        "Ein Schneemann in der Sonne",
        "Ein Wal in der Badewanne",
        "Eine Hexe unterrichtet Mathe",
        "Ein Pinguin verkauft Eis",
        "Ein Hund fährt einen Bus",
        "Ein Krokodil beim Friseur",
        "Ein Lama im Aufzug",
        "Ein König, der seine Krone verlor",
        "Eine Giraffe versteckt sich hinter einer Blume",
        "Eine Meerjungfrau mit kaputtem Handy",
        "Ein Monster, das Gemüse liebt",
        "Ein Superheld mit Angst vor Katzen",
        "Ein Kaktus, der eine Umarmung will",
        "Ein Elefant in der Telefonzelle",
        "Eine Ente macht Karate",
        "Ein Eichhörnchen auf Diät",
        "Ein Bauer züchtet Sterne",
        "Ein Tourist im Leuchtturm",
        "Ein Bäcker, der Brücken backt",
        "Ein Fisch mit einem Beruf",
        "Ein Schaf zählt Menschen",
        "Ein Frosch mit Krone",
        "Ein Fuchs flüstert ein Geheimnis",
        "Eine Schildkröte in Eile",
        "Ein Briefträger im Zoo",
        "Ein Vampir isst Pizza",
        "Ein Vogel, der nur schwimmt",
        "Ein Roboter auf einem Konzert",
        "Ein Hase brät Burger",
    )

    /** Four different prompts for one game; avoids repeating [used]. */
    fun four(random: Random, language: String, used: Set<String> = emptySet()): List<String> {
        val base = if (language == "de") allDe else allEn
        val pool = base.filter { it !in used }.ifEmpty { base }.toMutableList()
        val out = ArrayList<String>(4)
        while (out.size < WhatIsItRules.PICTURES && pool.isNotEmpty()) out.add(pool.removeAt(random.nextInt(pool.size)))
        // A tiny pool would have to repeat, normally never: 40 prompts.
        while (out.size < WhatIsItRules.PICTURES) out.add(base[out.size % base.size])
        return out
    }
}
