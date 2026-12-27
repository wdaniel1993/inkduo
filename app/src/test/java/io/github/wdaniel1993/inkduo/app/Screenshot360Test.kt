package io.github.wdaniel1993.inkduo.app

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The same screens at screens-360 (w360dp-h800dp-480dpi): every screen must fit, audit included. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w360dp-h800dp-480dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Screenshot360Test : ScreenshotTest() {
    override val outDir: File get() = File("build/screens-360").apply { mkdirs() }
    override val realWidthDp: Float? = 360f
}
