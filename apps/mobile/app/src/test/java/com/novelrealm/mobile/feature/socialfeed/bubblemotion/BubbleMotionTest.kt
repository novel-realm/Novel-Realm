package com.novelrealm.mobile.feature.socialfeed.bubblemotion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleMotionTest {
    @Test
    fun aCancelledKeyboardSwipeReturnsToTheSameStopBeforeTheNextBack() {
        val motion = BubbleMotion().apply { progress = 2f }
        val slide = KeyboardSlide(motion)

        assertFalse(slide.advance(1f, 840))
        assertFalse(slide.advance(0.75f, 0))
        assertTrue(motion.tracking)
        assertEquals(1f to 0.5f, motion.opening to motion.writing)

        assertFalse(slide.advance(1f, 840))
        assertFalse(motion.tracking)
        assertEquals(2f, motion.progress)

        assertTrue(slide.advance(0f, 0))
        slide.finish()
        assertEquals(0f, motion.progress)
        assertFalse(motion.tracking)
    }

    @Test
    fun aHardwareKeyboardAndAnInterruptedOpeningLeaveTheEditorAlone() {
        val motion = BubbleMotion().apply { progress = 1f }
        val slide = KeyboardSlide(motion)

        assertFalse(slide.advance(0f, 0))
        assertFalse(slide.advance(0.25f, 840))
        assertFalse(slide.advance(0f, 0))
        assertFalse(motion.tracking)
        assertEquals(1f, motion.progress)
    }

    @Test
    fun leavingForAPickerReleasesTheGestureWithoutDismissingTheDraft() {
        val motion = BubbleMotion().apply { progress = 1f }
        val slide = KeyboardSlide(motion)

        slide.advance(1f, 840)
        slide.advance(0.5f, 0)
        slide.finish()

        assertFalse(motion.tracking)
        assertEquals(0.5f, motion.opening)
    }
}
