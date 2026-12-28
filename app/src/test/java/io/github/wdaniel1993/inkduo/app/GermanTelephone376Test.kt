package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w376dp-h844dp-480dpi")
class GermanTelephone376Test : GermanTelephoneTest() {
    override val outDir: File get() = File("build/screens-de-376").apply { mkdirs() }
    override val namePrefix: String get() = "de-376-"
    override val realWidthDp: Float? = 376f
}
