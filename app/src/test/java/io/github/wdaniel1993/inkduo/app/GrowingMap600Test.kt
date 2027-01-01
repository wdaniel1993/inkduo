package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "w600dp-h800dp-300dpi")
class GrowingMap600Test : GrowingMapScreensTest() {
    override val outDir: File get() = File("build/screens-600").apply { mkdirs() }
    override val realWidthDp: Float? get() = null
}
