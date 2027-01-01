package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "w360dp-h800dp-480dpi")
class GrowingMap360Test : GrowingMapScreensTest() {
    override val outDir: File get() = File("build/screens-360").apply { mkdirs() }
    override val realWidthDp: Float? get() = 360f
}
