package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w600dp-h800dp-300dpi")
class GermanRacetrack600Test : RacetrackScreensTest() {
    override val outDir: File get() = File("build/screens-600").apply { mkdirs() }
    override val prefix: String get() = "de-600-racetrack-"
    override val shortPrefix: String get() = "de-600-"
    override val realWidthDp: Float? = null
}
