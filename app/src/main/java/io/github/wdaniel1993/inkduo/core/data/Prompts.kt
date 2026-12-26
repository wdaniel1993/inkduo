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

    /** A prompt for a round, chosen by [seed] so a replay with the same seed asks the same thing. */
    fun pick(seed: Long): String = all[Math.floorMod(seed, all.size.toLong()).toInt()]

    /** A prompt from a fresh random source. */
    fun next(random: Random): String = all[random.nextInt(all.size)]
}
