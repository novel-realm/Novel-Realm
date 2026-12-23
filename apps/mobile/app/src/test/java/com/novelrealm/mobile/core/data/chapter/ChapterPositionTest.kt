package com.novelrealm.mobile.core.data.chapter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val BLOCKS = 40L

class ChapterPositionTest {

    @Test
    fun theShareReadCountsThePartOfTheParagraphScrolledPast() {
        assertEquals(51, ChapterPosition(20, 5_000).percentRead(BLOCKS, read = false))
        assertEquals(1, ChapterPosition(0, 1).percentRead(BLOCKS, read = false))
        assertEquals(99, ChapterPosition(39, 9_999).percentRead(BLOCKS, read = false))
    }

    @Test
    fun aChapterReadNotBegunOrNeverOpenedHasNoShare() {
        assertNull(ChapterPosition(20, 5_000).percentRead(BLOCKS, read = true))
        assertNull(ChapterPosition.START.percentRead(BLOCKS, read = false))
        assertNull(ChapterPosition(20, 5_000).percentRead(blockCount = null, read = false))
    }
}
