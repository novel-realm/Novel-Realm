package com.novelrealm.mobile.core.designsystem.motion

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.material3.MotionScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NrMotionTest {
    @Test
    fun bothBarsChangeImmediatelyWhenMotionIsReducedOrOff() {
        for (edge in NrBarEdge.entries) {
            assertEquals(EnterTransition.None, edge.enter(NrMotion.Reduced))
            assertEquals(ExitTransition.None, edge.exit(NrMotion.Reduced))
            assertEquals(EnterTransition.None, edge.enter(NrMotion.Instant))
            assertEquals(ExitTransition.None, edge.exit(NrMotion.Instant))
        }
    }

    @Test
    fun animationScaleSelectsTheMotionPolicy() {
        assertEquals(NrMotion.Instant, NrMotion.fromScale(0f))
        assertEquals(NrMotion.Reduced, NrMotion.fromScale(0.5f))
        assertEquals(NrMotion.Full, NrMotion.fromScale(1f))
        assertEquals(NrMotion.Full, NrMotion.fromScale(2f))
    }

    @Test
    fun fullMotionUsesTheSameSpatialSpringsAsMaterialControls() {
        val expressive = MotionScheme.expressive()

        assertEquals(expressive.fastSpatialSpec<Float>(), NrMotion.Full.controlSpring<Float>())
        assertEquals(expressive.defaultSpatialSpec<Float>(), NrMotion.Full.selectionSpring<Float>())
        assertEquals(expressive.slowSpatialSpec<Float>(), NrMotion.Full.sheetSpring<Float>())
    }

    @Test
    fun reducedMotionKeepsBriefEffectsOnlyAndZeroSkipsThemToo() {
        for (policy in listOf(NrMotion.Reduced, NrMotion.Instant)) {
            assertTrue(policy.controlSpring<Float>() is SnapSpec)
            assertTrue(policy.selectionSpring<Float>() is SnapSpec)
            assertTrue(policy.sheetSpring<Float>() is SnapSpec)
            assertTrue(policy.popSpring<Float>() is SnapSpec)
            assertTrue(policy.followSpring<Float>() is SnapSpec)
            assertTrue(policy.returnSpring<Float>() is SnapSpec)
        }

        assertTrue(NrMotion.Reduced.scheme.defaultEffectsSpec<Float>() is TweenSpec)
        assertTrue(NrMotion.Instant.scheme.defaultEffectsSpec<Float>() is SnapSpec)
    }
}
