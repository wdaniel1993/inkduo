package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w600dp-h800dp-300dpi")
class GermanTelephone600Test : GermanTelephoneTest() {
    override val outDir: File get() = File("build/screens-de-600").apply { mkdirs() }
    override val namePrefix: String get() = "de-600-"
    override val realWidthDp: Float? = null
}
