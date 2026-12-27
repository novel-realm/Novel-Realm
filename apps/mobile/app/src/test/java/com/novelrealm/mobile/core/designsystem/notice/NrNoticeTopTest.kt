package com.novelrealm.mobile.core.designsystem.notice

import org.junit.Assert.assertEquals
import org.junit.Test

class NrNoticeTopTest {
    @Test
    fun whatFloatsRisesAboveTheHighestSnackbarAndComesBackWithTheLast() {
        val notices = NrNoticeTop()

        notices.report("root", 240)
        notices.report("feed", 120)
        assertEquals(240, notices.height)

        notices.report("root", 0)
        assertEquals(120, notices.height)

        notices.report("feed", 0)
        assertEquals(0, notices.height)
    }
}
