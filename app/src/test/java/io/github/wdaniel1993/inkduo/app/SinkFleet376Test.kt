package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "w376dp-h844dp-480dpi")
class SinkFleet376Test : SinkFleetScreensTest() {
    override val outDir: File get() = File("build/screens-376").apply { mkdirs() }
    override val realWidthDp: Float? = 376f
}
