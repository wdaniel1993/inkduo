package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w992dp-h1323dp-300dpi")
class GermanBridge992Test : GermanBridgeTest() {
    override val outDir: File get() = File("build/screens").apply { mkdirs() }
    override val namePrefix: String get() = "de-992-"
}
