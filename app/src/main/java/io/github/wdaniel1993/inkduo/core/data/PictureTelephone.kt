package io.github.wdaniel1993.inkduo.core.data

import io.github.wdaniel1993.inkduo.core.game.DrawnStroke
import io.github.wdaniel1993.inkduo.core.game.InkStyle
import io.github.wdaniel1993.inkduo.core.ink.InkPoint
import io.github.wdaniel1993.inkduo.core.ink.Stroke
import java.util.Random
import kotlin.math.min

/** One telephone chain: secret prompt, a drawing of it, a sentence about that drawing, a drawing of that sentence. */
data class TelephoneChain(
    val prompt: String,
    val drawing1: List<Stroke> = emptyList(),
    val sentence: List<Stroke> = emptyList(),
    val drawing2: List<Stroke> = emptyList(),
)

/** Both chains and the turn being played (0..5); [turn] 6 means both chains are complete. */
data class TelephoneSnapshot(val chains: List<TelephoneChain>, val turn: Int, val layout: Int = 2)

/** The six turns of Picture Telephone: who plays, which chain, and what they do. */
object TelephoneRules {
    const val MAX_LINES = 10
    const val TURNS = 6
    val TURN_PLAYER = intArrayOf(0, 1, 0, 1, 0, 1)
    val TURN_CHAIN = intArrayOf(0, 1, 1, 0, 0, 1)
    // 0 = first drawing, 1 = sentence, 2 = second drawing
    val TURN_KIND = intArrayOf(0, 0, 1, 1, 2, 2)

    fun player(turn: Int): Int = TURN_PLAYER[turn]
    fun chain(turn: Int): Int = TURN_CHAIN[turn]
    fun kind(turn: Int): Int = TURN_KIND[turn]

    /** Who plays stage (0 drawing 1, 1 sentence, 2 drawing 2) of chain [chain]: from the turn list. */
    fun stagePlayer(chain: Int, stage: Int): Int =
        player((0 until TURNS).first { chain(it) == chain && kind(it) == stage })

    /** Drawing turns take at most ten lines; the handwritten sentence has no line limit. */
    fun lineLimit(kind: Int): Int = if (kind == 1) Int.MAX_VALUE else MAX_LINES

    fun canAddLine(current: Int, kind: Int): Boolean = current < lineLimit(kind)

    /** The step before this turn in its chain (what the player may see); null for a first drawing. */
    fun previous(turn: Int, chain: TelephoneChain): List<Stroke>? = when (kind(turn)) {
        1 -> chain.drawing1
        2 -> chain.sentence
        else -> null
    }
}

object PictureTelephoneCodec : StateCodec<TelephoneSnapshot> {
    override val gameId = "pictureTelephone"

    override fun encode(state: TelephoneSnapshot): Json = obj(
        "layout" to Json.Num(state.layout.toDouble()),
        "turn" to Json.Num(state.turn.toDouble()),
        "chains" to arr(state.chains.map { c ->
            obj(
                "prompt" to Json.Str(c.prompt),
                "drawing1" to arr(c.drawing1.map { it.toJson() }),
                "sentence" to arr(c.sentence.map { it.toJson() }),
                "drawing2" to arr(c.drawing2.map { it.toJson() }),
            )
        }),
    )

    override fun decode(json: Json): TelephoneSnapshot {
        val o = json as Json.Obj
        // Older test builds (before the last two turns were moved to the right chains) have no layout field.
        val layout = (o.fields["layout"] as? Json.Num)?.value?.toInt() ?: 1
        require(layout in 1..2) { "telephone layout out of range: $layout" }
        val turn = o.int("turn")
        require(turn in 0..TelephoneRules.TURNS) { "telephone turn out of range: $turn" }
        val chains = o.arr("chains").items.map { item ->
            val c = item as Json.Obj
            TelephoneChain(
                prompt = c.str("prompt"),
                drawing1 = c.arr("drawing1").items.map { it.toStroke() },
                sentence = c.arr("sentence").items.map { it.toStroke() },
                drawing2 = c.arr("drawing2").items.map { it.toStroke() },
            )
        }
        require(chains.size == 2) { "picture telephone has two chains" }
        require(chains.all { it.prompt.isNotBlank() }) { "every chain has a prompt" }
        return TelephoneSnapshot(chains, turn, layout)
    }
}

/** Composes a chain into one gallery picture: drawing 1, the handwritten sentence, drawing 2 — three bands. */
object TelephoneCompose {
    fun layers(
        chain: TelephoneChain,
        boardWidth: Float,
        boardHeight: Float,
        pictureWidth: Float,
        pictureHeight: Float,
    ): List<DrawnStroke> {
        require(boardWidth > 0f && boardHeight > 0f && pictureWidth > 0f && pictureHeight > 0f) { "sizes must be positive" }
        val band = pictureHeight / 3f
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
            // Each step is scaled to its own ink bounding box, so a sentence on two ruled lines
            // fills its band instead of shrinking with the empty board around it.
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
        add(chain.drawing1, 0)
        add(chain.sentence, 1)
        add(chain.drawing2, 2)
        return out
    }
}

/** About forty funny Picture Telephone prompts per language: one subject with one twist. */
object TelephonePrompts {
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

    /** Two different prompts for the two chains; avoids repeating [used]. */
    fun two(random: Random, language: String, used: Set<String> = emptySet()): Pair<String, String> {
        val pool = (if (language == "de") allDe else allEn).filter { it !in used }.ifEmpty { if (language == "de") allDe else allEn }
        val first = pool[random.nextInt(pool.size)]
        val rest = pool.filter { it != first }
        val second = rest[random.nextInt(rest.size)]
        return first to second
    }
}
