package com.novelrealm.mobile.core.data.passage

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val CHAPTER_ID = 7L
private const val BLOCK_INDEX = 4

/** The activity of a chapter stays in memory for its next opening, within the session of one member. */
class PassageActivityMemoryTest {

    private val api = FakePassageActivityApi()
    private val calls = mutableListOf<Long>()
    private val memory = PassageRepository(api, FakePassageCommentApi()).activities

    init {
        api.onActivity = { chapterId ->
            calls += chapterId
            chapterActivity(listOf(blockActivity(BLOCK_INDEX, commentCount = calls.size.toLong())))
        }
    }

    @Test
    fun theActivityFetchedStaysInMemoryAndALaterRequestReplacesIt() = runTest {
        assertNull(memory.cached(CHAPTER_ID))

        memory.fetch(CHAPTER_ID)

        assertEquals(1L, memory.cached(CHAPTER_ID)?.blocks?.single()?.commentCount)

        memory.fetch(CHAPTER_ID)

        assertEquals(listOf(CHAPTER_ID, CHAPTER_ID), calls)
        assertEquals(2L, memory.cached(CHAPTER_ID)?.blocks?.single()?.commentCount)
    }

    @Test
    fun theNextMemberNeverStartsFromTheActivityThePreviousOneFetched() = runTest {
        memory.fetch(CHAPTER_ID)

        memory.onSessionEnded()

        assertNull(memory.cached(CHAPTER_ID))
    }

    @Test
    fun anAnswerThePreviousMemberWaitedForIsNotKept() = runTest {
        api.onActivity = { chapterId ->
            memory.onSessionEnded()
            chapterActivity(listOf(blockActivity(BLOCK_INDEX, commentCount = chapterId)))
        }

        memory.fetch(CHAPTER_ID)

        assertNull(memory.cached(CHAPTER_ID))
    }
}
