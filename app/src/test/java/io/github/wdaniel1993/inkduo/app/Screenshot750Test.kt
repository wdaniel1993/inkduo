package io.github.wdaniel1993.inkduo.app

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The same screens at a 750 dp wide tablet (750 x 1000 dp, the same 3:4 page): every screen
 * must fit with nothing cut off or overlapping. Shots land in `build/screens-750`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w750dp-h1000dp-300dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Screenshot750Test : ScreenshotTest() {
    override val outDir: File get() = File("build/screens-750").apply { mkdirs() }
}
