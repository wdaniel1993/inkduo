package io.github.wdaniel1993.inkduo.app

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The same screens at screens-600 (w600dp-h800dp-300dpi): every screen must fit, audit included. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w600dp-h800dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Screenshot600Test : ScreenshotTest() {
    override val outDir: File get() = File("build/screens-600").apply { mkdirs() }}
