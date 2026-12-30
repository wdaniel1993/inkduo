package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w992dp-h1323dp-300dpi")
class GermanRacetrack992Test : RacetrackScreensTest() {
    override val outDir: File get() = File("build/screens").apply { mkdirs() }
    override val prefix: String get() = "de-992-racetrack-"
    override val shortPrefix: String get() = "de-992-"
    override val realWidthDp: Float? = null
}
