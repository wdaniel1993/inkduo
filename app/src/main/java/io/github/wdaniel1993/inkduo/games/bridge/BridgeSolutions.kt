package io.github.wdaniel1993.inkduo.games.bridge

/** One pinned design per bridge that gets all three stars (vehicle, ink target, bonus vehicle). */
object BridgeSolutions {
    private fun beams(spec: String): List<Beam> = spec.split(';').filter { it.isNotBlank() }.map { s ->
        val m = Material.valueOf(if (s[0] == 'R') "ROPE" else "WOOD")
        val nums = Regex("-?\\d+").findAll(s).map { it.value.toFloat() }.toList()
        Beam.of(Pt(nums[0], nums[1]), Pt(nums[2], nums[3]), m)
    }

    private val designs: Map<Int, List<Beam>> = mapOf(
        0 to beams("W(0,0)-(50,0);W(50,0)-(100,0);W(100,0)-(200,0);W(200,0)-(250,0);W(0,50)-(100,0);W(200,0)-(250,50)"),
        1 to beams("W(0,0)-(100,0);W(100,0)-(150,0);W(150,0)-(200,0);W(200,0)-(250,0);W(250,0)-(300,0);R(0,-150)-(50,0);R(250,0)-(300,-150);W(50,0)-(150,0);W(100,0)-(200,0);W(0,0)-(50,0);W(200,0)-(300,0)"),
        2 to beams("W(0,0)-(100,0);W(100,0)-(200,0);R(100,-50)-(100,0);R(50,-50)-(50,0);R(50,-50)-(150,0);W(50,-50)-(100,-50);W(0,0)-(50,-50);W(100,-50)-(200,0);W(100,-50)-(150,-50)"),
        3 to beams("W(0,0)-(50,0);W(50,0)-(100,0);W(100,0)-(150,0);W(150,0)-(200,0);W(50,0)-(50,50);W(100,0)-(100,50);W(150,0)-(150,50);W(100,50)-(150,50);R(0,0)-(50,50);R(150,50)-(200,0);R(50,0)-(100,50);R(50,50)-(150,0)"),
        4 to beams("W(0,0)-(50,0);W(50,0)-(100,0);W(100,0)-(200,0);W(200,0)-(250,0);W(50,0)-(50,50);R(0,0)-(50,50);W(100,0)-(100,50);R(0,0)-(100,50);R(100,50)-(250,0);W(200,0)-(200,50);R(200,50)-(250,0);W(50,50)-(100,50);R(100,0)-(200,50);R(100,50)-(200,50);W(150,0)-(200,50)"),
    )

    fun allStar(level: Int): List<Beam>? = designs[level]

    /** Pinned smallest winning designs (main vehicle only where the bonus needs more pieces). */
    private val smallestDesigns: Map<Int, List<Beam>> = mapOf(
        2 to beams("W(0,0)-(100,0);W(100,0)-(200,0);R(100,-50)-(100,0);R(50,-50)-(50,0);R(50,-50)-(150,0);W(50,-50)-(100,-50);W(0,0)-(50,-50);W(100,-50)-(200,0)"),
        3 to beams("W(100,0)-(200,0);R(0,0)-(100,50);R(100,50)-(200,0);W(100,50)-(150,0);W(50,0)-(150,0);W(0,0)-(100,0);W(50,0)-(100,50)"),
        4 to beams("W(0,0)-(50,0);W(200,0)-(200,50);R(200,50)-(250,0);W(50,0)-(150,0);W(150,0)-(250,0);W(100,0)-(200,50);W(0,50)-(50,0);R(50,0)-(200,50)"),
    )

    fun smallest(level: Int): List<Beam>? = smallestDesigns[level]
}
