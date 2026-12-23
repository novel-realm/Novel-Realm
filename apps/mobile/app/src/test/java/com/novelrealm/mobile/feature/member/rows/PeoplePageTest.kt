package com.novelrealm.mobile.feature.member.rows

import com.novelrealm.mobile.core.network.ApiResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PeoplePageTest {

    private val shown = PeoplePage(rows = listOf(1L, 2L), cursor = "next", loaded = true)

    @Test
    fun onlyALaterPageUnderShownRowsIsAppending() {
        assertTrue(shown.started(first = false).appending)
        assertFalse(shown.started(first = true).appending)
        assertFalse(PeoplePage<Long>().started(first = false).appending)
    }

    @Test
    fun onlyAFailedRefreshOverRowsSaysThatTheyCouldNotBeReadAgain() {
        val down = ApiResult.Error(500, "down")

        assertEquals(down, shown.started(first = true).failed(down, first = true).refreshError)
        assertNull(shown.started(first = false).failed(down, first = false).refreshError)
        assertNull(PeoplePage<Long>().failed(down, first = true).refreshError)
        assertNull(shown.failed(down, first = true).started(first = true).refreshError)
    }

    @Test
    fun theRowsOfAnotherSearchLeaveWhenTheNewOneFails() {
        val failed = shown.failed(ApiResult.Error(500, "down"), first = true)

        assertEquals(listOf(1L, 2L), failed.kept(ofThisSearch = true).rows)
        assertEquals(PeoplePage<Long>(loaded = true, error = failed.error), failed.kept(ofThisSearch = false))
    }

    @Test
    fun theAnswerOfALaterPageEndsTheAppending() {
        val appending = shown.started(first = false)

        assertFalse(appending.arrived(listOf(3L), null, first = false) { it }.appending)
        assertFalse(appending.failed(ApiResult.Error(500, "down"), first = false).appending)
        assertTrue(appending.failed(ApiResult.Error(500, "down"), first = false).pageError)
    }
}
