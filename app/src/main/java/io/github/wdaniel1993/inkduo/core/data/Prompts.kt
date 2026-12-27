package io.github.wdaniel1993.inkduo.core.data

import java.util.Random

/** The drawing prompts of the Together games (Two Halves, Blind Portrait, One Line Each). */
object Prompts {

    /** About sixty short, open prompts, stored in the app; nothing is fetched or generated. */
    val all: List<String> = listOf(
        "A cat asleep in a teacup",
        "A rocket made of fruit",
        "A lighthouse on a hill",
        "A dragon who fears water",
        "A robot watering flowers",
        "The moon wearing a hat",
        "A fish reading a letter",
        "A castle in the clouds",
        "A bicycle for three",
        "A snail going fast",
        "A teapot with a secret",
        "A tree full of shoes",
        "A bear at a bus stop",
        "An owl writing a book",
        "A fox flying a kite",
        "A whale in the sky",
        "A snowman in July",
        "A train through a tunnel",
        "A garden on a roof",
        "A bird carrying a key",
        "A mouse in a coat",
        "A boat made of paper",
        "A penguin at a birthday",
        "A lamp that tells stories",
        "A lion at a tea party",
        "A mushroom with a door",
        "A cloud full of stars",
        "A turtle carrying a garden",
        "A rabbit with a lantern",
        "An elephant on a scooter",
        "A book that grew a tree",
        "A kettle singing a song",
        "A bridge of stepping stones",
        "A hedgehog in a library",
        "A windmill at sunset",
        "A frog with a map",
        "A house on a hill's nose",
        "A paper bird in a storm",
        "A pocket full of rainbows",
        "A monkey in a library",
        "A well with a wish",
        "A frog playing a drum",
        "A giraffe wearing glasses",
        "A train at a station",
        "A camel at the seaside",
        "An octopus with a camera",
        "A castle made of books",
        "A garden in a bottle",
        "A window with a view",
        "A campfire in the rain",
        "A bat with a lantern",
        "A duck in a library",
        "A mountain with a door",
        "A hedgehog carrying a lamp",
        "A clock with a secret",
        "A cactus at a party",
        "A key to somewhere odd",
        "A wedding of two kites",
        "A whale singing opera",
        "A basket of fish tales",
    )

    /** Die deutschen Fassungen der Prompts: frei übersetzt, nicht Wort für Wort. */
    val allDe: List<String> = listOf(
        "Eine Katze, die in einer Teetasse schläft",
        "Eine Rakete aus Obst",
        "Ein Leuchtturm auf einem Hügel",
        "Ein Drache mit Angst vor Wasser",
        "Ein Roboter, der Blumen gießt",
        "Der Mond mit Hut",
        "Ein Fisch, der einen Brief liest",
        "Ein Schloss in den Wolken",
        "Ein Fahrrad für drei",
        "Eine Schnecke auf der Überholspur",
        "Eine Teekanne mit einem Geheimnis",
        "Ein Baum voller Schuhe",
        "Ein Bär an der Haltestelle",
        "Eine Eule, die ein Buch schreibt",
        "Ein Fuchs, der einen Drachen steigen lässt",
        "Ein Wal am Himmel",
        "Ein Schneemann im Juli",
        "Ein Zug durch einen Tunnel",
        "Ein Garten auf dem Dach",
        "Ein Vogel mit einem Schlüssel",
        "Eine Maus im Mantel",
        "Ein Boot aus Papier",
        "Ein Pinguin auf einer Geburtstagsfeier",
        "Eine Lampe, die Geschichten erzählt",
        "Ein Löwe bei der Teerunde",
        "Ein Pilz mit Tür",
        "Eine Wolke voller Sterne",
        "Eine Schildkröte mit einem Garten als Gepäck",
        "Ein Hase mit Laterne",
        "Ein Elefant auf dem Roller",
        "Ein Buch, aus dem ein Baum wächst",
        "Ein Wasserkessel, der ein Lied singt",
        "Eine Brücke aus Trittsteinen",
        "Ein Igel in der Bibliothek",
        "Eine Windmühle im Abendrot",
        "Ein Frosch mit Landkarte",
        "Ein Haus auf der Nase eines Hügels",
        "Ein Vogel aus Papier im Sturm",
        "Eine Tasche voller Regenbögen",
        "Ein Affe in der Bibliothek",
        "Ein Brunnen mit einem Wunsch",
        "Ein Frosch, der Trommel spielt",
        "Eine Giraffe mit Brille",
        "Ein Zug im Bahnhof",
        "Ein Kamel am Meer",
        "Ein Oktopus mit Kamera",
        "Ein Schloss aus Büchern",
        "Ein Garten in einer Flasche",
        "Ein Fenster mit Aussicht",
        "Ein Lagerfeuer im Regen",
        "Eine Fledermaus mit Laterne",
        "Eine Ente in der Bibliothek",
        "Ein Berg mit einer Tür",
        "Ein Igel, der eine Lampe trägt",
        "Eine Uhr mit einem Geheimnis",
        "Ein Kaktus auf einer Party",
        "Ein Schlüssel irgendwohin, wo es komisch ist",
        "Hochzeit zweier Drachen",
        "Ein Wal, der Oper singt",
        "Ein Korb voller Seemannsgarn",
    )

    /** The prompts in the device language: German for a "de" language, English otherwise. */
    fun forLanguage(language: String): List<String> = if (language.startsWith("de")) allDe else all

    /** A prompt for a round, chosen by [seed] so a replay with the same seed asks the same thing. */
    fun pick(seed: Long, language: String = "en"): String {
        val list = forLanguage(language)
        return list[Math.floorMod(seed, list.size.toLong()).toInt()]
    }

    /** A prompt from a fresh random source. */
    fun next(random: Random, language: String = "en"): String {
        val list = forLanguage(language)
        return list[random.nextInt(list.size)]
    }
}
