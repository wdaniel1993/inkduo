package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "w750dp-h1000dp-300dpi")
class GrowingMap750Test : GrowingMapScreensTest() {
    override val outDir: File get() = File("build/screens-750").apply { mkdirs() }
    override val realWidthDp: Float? get() = null
}
