package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "w992dp-h1323dp-300dpi")
class GermanSoccer992Test : SoccerScreensTest() {
    override val outDir: File get() = File("build/screens").apply { mkdirs() }
    override val prefix: String get() = "de-992-soccer-"
    override val realWidthDp: Float? = null
}
