package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w360dp-h800dp-480dpi")
class GermanSinkFleet360Test : SinkFleetScreensTest() {
    override val outDir: File get() = File("build/screens-360").apply { mkdirs() }
    override val prefix: String get() = "de-360-sinkfleet-"
    override val shortPrefix: String get() = "de-360-"
    override val realWidthDp: Float? = 360f
}
