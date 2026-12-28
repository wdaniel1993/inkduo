package io.github.wdaniel1993.inkduo.games.bridge

import org.junit.Test

class MirTmpTest {
    private fun build(mirror: Boolean): BridgeState {
        val gap = 200f
        fun x(v: Float) = if (mirror) gap - v else v
        var s = BridgeState(1)
        val pairs = listOf(
            Pt(x(0f), 0f) to Pt(x(50f), 0f), Pt(x(50f), 0f) to Pt(x(100f), 0f),
            Pt(x(100f), 0f) to Pt(x(150f), 0f), Pt(x(150f), 0f) to Pt(x(200f), 0f),
            Pt(x(100f), 0f) to Pt(x(0f), 50f), Pt(x(150f), 0f) to Pt(x(200f), 50f),
        )
        for ((a, b) in pairs) {
            val r = BridgeRules.tryAdd(s, a, b)
            if (r is AddResult.Ok) s = r.state
        }
        return s
    }

    @Test
    fun check() {
        val a = build(false)
        val b = build(true)
        println("M beamsA=${a.beams}")
        println("M beamsB=${b.beams}")
        for ((n, s) in listOf("A" to a, "B" to b)) {
            for (pic in BridgeRules.pictures(s)) {
                println("M $n pic${pic.index} fox=${pic.foxX} owl=${pic.owlX} u=${pic.utilisation.map { "%.4f".format(it) }}")
            }
        }
        println("M RES A=${BridgeRules.test(a)}")
        println("M RES B=${BridgeRules.test(b)}")
    }
}
