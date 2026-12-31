package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w750dp-h1000dp-300dpi")
class GermanRacetrack750Test : RacetrackScreensTest() {
    override val outDir: File get() = File("build/screens-750").apply { mkdirs() }
    override val prefix: String get() = "de-750-racetrack-"
    override val shortPrefix: String get() = "de-750-"
    override val realWidthDp: Float? = null
}
