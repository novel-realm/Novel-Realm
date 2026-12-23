package com.novelrealm.mobile.core.ui.gif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GifImageTest {

    @Test
    fun aGifOffScreenOrInReducedMotionShowsItsStillOnly() {
        val still = GifLayers(still = true, animation = false)

        assertEquals(still, gifLayers(animate = false, inView = true, separateStill = true, animationShown = false))
        assertEquals(still, gifLayers(animate = true, inView = false, separateStill = false, animationShown = true))
    }

    @Test
    fun aGifNotLaidOutYetLoadsNothing() {
        val nothing = GifLayers(still = false, animation = false)

        assertEquals(nothing, gifLayers(animate = true, inView = null, separateStill = true, animationShown = false))
    }

    @Test
    fun aGifOnScreenDropsItsStillOnceItsAnimationShows() {
        val loading = gifLayers(animate = true, inView = true, separateStill = true, animationShown = false)
        val shown = gifLayers(animate = true, inView = true, separateStill = true, animationShown = true)

        assertEquals(GifLayers(still = true, animation = true), loading)
        assertEquals(GifLayers(still = false, animation = true), shown)
    }

    @Test
    fun aGifWhoseStillIsTheSameFileLoadsItOnce() {
        val layers = gifLayers(animate = true, inView = true, separateStill = false, animationShown = false)

        assertEquals(GifLayers(still = false, animation = true), layers)
    }

    @Test
    fun aGifIsBrokenOnceEveryLayerItIsDrawnWithFailed() {
        val source = GifSource("moving", "still")
        val both = GifLayers(still = true, animation = true)
        val still = GifLayers(still = true, animation = false)

        assertFalse(both.broken(source, setOf("moving")))
        assertTrue(both.broken(source, setOf("moving", "still")))
        assertTrue(still.broken(source, setOf("still")))
        assertFalse(GifLayers(still = false, animation = false).broken(source, setOf("moving", "still")))
    }
}
