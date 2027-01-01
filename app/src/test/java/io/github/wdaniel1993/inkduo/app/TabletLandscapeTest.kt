package io.github.wdaniel1993.inkduo.app

import android.view.View
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A tablet window wider than tall (1323 x 992 dp, 300 dpi) keeps the centred portrait page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], qualifiers = "w1323dp-h992dp-300dpi")
class TabletLandscapeTest {

    @Test
    fun aTabletLandscapeWindowShowsTheCentredPortraitPage() {
        val dm = RuntimeEnvironment.getApplication().resources.displayMetrics
        assertEquals("physical density 300 dpi", 1.875f, dm.density, 0.01f)
        val h = dm.heightPixels
        val c = Robolectric.buildActivity(MenuActivity::class.java).setup()
        try {
            val activity = c.get()
            val am = activity.resources.displayMetrics
            val frame = Math.round(InkActivity.BASE_WIDTH_DP * (h / InkActivity.PORTRAIT_HEIGHT_DP.toFloat()))
            assertEquals("the page is 600 dp wide", 600f, am.widthPixels / am.density, 1f)
            assertEquals("and 800 dp tall", 800f, am.heightPixels / am.density, 1.5f)
            assertEquals("density follows the page width", frame / 600f, am.density, 0.01f)
            val content = activity.findViewById<View>(android.R.id.content)
            assertEquals("content width is the centred column", frame, content.width)
        } finally {
            c.pause().stop().destroy()
        }
    }
}
