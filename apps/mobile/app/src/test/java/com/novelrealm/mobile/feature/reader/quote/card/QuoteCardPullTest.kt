package com.novelrealm.mobile.feature.reader.quote.card

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuoteCardPullTest {
    @Test
    fun aPullFollowsTheFingerDownAndResistsUpwardTravel() {
        assertEquals(60f, pullOffset(60f))
        assertEquals(-8f, pullOffset(-64f))
        assertFalse(isDismissal(-100f, 10))
    }

    @Test
    fun aLongPullDismissesAtAnySpeedBeyondFortyEight() {
        assertFalse(isDismissal(48f, 300))
        assertTrue(isDismissal(49f, 300))
    }

    @Test
    fun aFlickNeedsBothDistanceAndSpeedMeasuredFromTheFirstTouch() {
        assertFalse(isDismissal(16f, 10))
        assertFalse(isDismissal(20f, 50))
        assertTrue(isDismissal(20f, 49))
    }
}
