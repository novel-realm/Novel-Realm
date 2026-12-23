package com.novelrealm.mobile.core.data.paging

import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private const val PAGE = 2

class ReadAgainTest {
    private val asked = mutableListOf<Int?>()
    private val server = mutableListOf(1, 2, 3, 4, 5, 6, 7)

    /** The numbered page [index] of the server's rows. */
    private fun page(index: Int?): ApiResult<ListSlice<Int, Int>> {
        val from = (index ?: 0) * PAGE

        asked += index

        return ApiResult.Success(ListSlice(server.drop(from).take(PAGE),
            ((index ?: 0) + 1).takeIf { from + PAGE < server.size }))
    }

    @Test
    fun readsNoFurtherThanWhatTheListShows() = runTest {
        val read = readAgain({ it }, ::page) { rows -> rows.size >= 3 }

        assertEquals(ApiResult.Success(ListSlice(listOf(1, 2, 3, 4), 2)), read)
        assertEquals(listOf(null, 1), asked)
    }

    @Test
    fun aRowTwoPagesRepeatIsKeptOnce() = runTest {
        val read = readAgain({ it }, { index: Int? ->
            page(index).also { if (index == null) server.add(0, 0) }
        }) { rows -> rows.size >= 3 }

        assertEquals(ApiResult.Success(ListSlice(listOf(1, 2, 3), 2)), read)
    }

    @Test
    fun aPageThatFailsKeepsTheNewestRowsReadBeforeIt() = runTest {
        val lost = ApiResult.Error(null, "lost")

        assertEquals(ApiResult.Success(ListSlice(listOf(1, 2), 1)),
            readAgain({ it }, { index: Int? -> if (index == null) page(null) else lost }) { false })
        assertEquals(lost, readAgain<Int, Int>({ it }, { lost }) { false })
    }

    @Test
    fun aPageThatFailsBeforeTheRowsShownFailsTheReading() = runTest {
        val lost = ApiResult.Error(null, "lost")
        val fetch = { index: Int? -> if (index == null) page(null) else lost }

        assertEquals(lost, readAgain({ it }, fetch, joins = { rows -> 5 in rows }) { false })
        assertEquals(ApiResult.Success(ListSlice(listOf(1, 2), 1)),
            readAgain({ it }, fetch, joins = { rows -> 2 in rows }) { false })
    }

    @Test
    fun theRowsUnderThoseReadAgainStayWithTheirCursor() {
        val shown = ListSlice(listOf(1, 2, 3, 4, 5, 6), 3)

        assertEquals(ListSlice(listOf(9, 1, 2, 3, 4, 5, 6), 3), ListSlice(listOf(9, 1, 2), 1).over(shown, { it }))
        assertEquals(ListSlice(listOf(1, 2), null), ListSlice<Int, Int>(listOf(1, 2), null).over(shown, { it }))
    }

    @Test
    fun aNumberedListGoesOnFromTheRowsItHolds() {
        val shown = ListSlice(listOf(1, 2, 4, 5, 6), 3)

        assertEquals(ListSlice(listOf(1, 2, 4, 5, 6), 2),
            ListSlice(listOf(1, 2, 4), 2).over(shown, { it }) { rows -> rows / PAGE })
    }
}
