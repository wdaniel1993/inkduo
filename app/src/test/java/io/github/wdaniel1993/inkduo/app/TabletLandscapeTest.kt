package io.github.wdaniel1993.inkduo.app

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A tablet keeps its own density and stays in portrait, as before. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1323dp-h992dp-300dpi")
class TabletLandscapeTest {

    @Test
    fun aTabletInLandscapeIsNotScaled() {
        val dm = RuntimeEnvironment.getApplication().resources.displayMetrics
        assertEquals("physical density 300 dpi", 1.875f, dm.density, 0.01f)
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            assertEquals("no density override on a tablet", 1.875f, activity.resources.displayMetrics.density, 0.01f)
        } finally {
            c.pause().stop().destroy()
        }
    }
}
