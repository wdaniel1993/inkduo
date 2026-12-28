package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w360dp-h800dp-480dpi")
class GermanBridge360Test : GermanBridgeTest() {
    override val outDir: File get() = File("build/screens-de-360").apply { mkdirs() }
    override val namePrefix: String get() = "de-360-"
    override val realWidthDp: Float? = 360f
}
