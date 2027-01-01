package io.github.wdaniel1993.inkduo.app

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Growing Map rules picture: the two numbered places must not collide at any picture aspect.
 * At phone aspect the picture is short and wide (cw ≈ 1.35 ch) and the old layout sized the places
 * from the height while placing them by the width, so badge "1" sat on the tree's canopy.
 */
class RulesPictureGeometryTest {

    @Test
    fun theNumberOneNeverTouchesTheTreeAtAnyAspect() {
        val pictureWidth = 1000f
        for (height in listOf(500f, 650f, 740f, 900f, 1200f, 1800f)) {
            val left = pictureWidth * 0.08f
            val right = pictureWidth * 0.92f
            val top = height * 0.08f
            val bottom = height * 0.62f
            val lay = growingMapPlaces(left, right - left, top, bottom - top)
            assertTrue(
                "badge 1 clears the tree canopy at $pictureWidth x $height " +
                    "(badge right ${lay.badge1Right}, canopy left ${lay.canopyLeft})",
                lay.badge1Right < lay.canopyLeft,
            )
            // The tree stays inside the map area and the house starts inside it too.
            assertTrue("the tree stays inside the coast at $pictureWidth x $height", lay.treeX + lay.s * 0.36f < right)
            assertTrue("the house stays inside the coast at $pictureWidth x $height", lay.houseX - lay.s * 0.38f > left)
            // Badge 1 clears the house's own wall (a gap of 0.35 s between badge edge and wall).
            val houseRight = lay.houseX + lay.s * 0.8f
            assertTrue("badge 1 sits right of the house wall", lay.badge1X - lay.badgeR > houseRight)
            assertTrue("badge 1 stays inside the coast", lay.badge1Right < right)
            // Badge 2 clears the tree's canopy on its right and stays inside the coast.
            assertTrue(
                "badge 2 clears the tree canopy at $pictureWidth x $height " +
                    "(badge left ${lay.badge2Left}, canopy ${lay.treeX} + 0.36 s)",
                lay.badge2Left > lay.treeX + lay.s * 0.36f,
            )
            assertTrue("badge 2 stays inside the coast", lay.badge2Right < right)
        }
    }
}
