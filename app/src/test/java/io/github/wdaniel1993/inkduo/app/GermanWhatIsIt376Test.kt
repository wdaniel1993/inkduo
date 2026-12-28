package io.github.wdaniel1993.inkduo.app

import org.robolectric.annotation.Config
import java.io.File

@Config(sdk = [29], qualifiers = "de-rDE-w376dp-h844dp-480dpi")
class GermanWhatIsIt376Test : WhatIsItScreensTest() {
    override val outDir: File get() = File("build/screens-376").apply { mkdirs() }
    override val prefix: String get() = "de-376-whatisit-"
    override val shortPrefix: String get() = "de-376-"
    override val realWidthDp: Float? = 376f
}
