package io.github.wdaniel1993.inkduo.app

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The same screens at screens-376 (w376dp-h844dp-480dpi): every screen must fit, audit included. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w376dp-h844dp-480dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Screenshot376Test : ScreenshotTest() {
    override val outDir: File get() = File("build/screens-376").apply { mkdirs() }
    override val realWidthDp: Float? = 376f
}
