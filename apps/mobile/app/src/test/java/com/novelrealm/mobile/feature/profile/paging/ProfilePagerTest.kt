package com.novelrealm.mobile.feature.profile.paging

import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection.HTTP_FORBIDDEN

class ProfilePagerTest {
    private data class Entry(val id: Long, val body: String? = null)

    @Test
    fun retryRevealsOnlyTheRequestedPostAndRetainsTheNextPage() = runTest {
        val first = Entry(1)
        val second = Entry(2)
        val pager = ProfilePager(this, Entry::id) { cursor ->
            val slice = if (cursor == null) ProfileSlice(listOf(first, second), "next")
                else ProfileSlice(listOf(second, Entry(3)), null)
            ApiResult.Success(slice)
        }

        pager.load(first = true)
        testScheduler.runCurrent()

        val networkError = ApiResult.Error(null, "offline")
        pager.reveal(first.id) { networkError }
        testScheduler.runCurrent()
        assertEquals(networkError, pager.page.value.revealErrors[first.id])
        assertNull(pager.page.value.error)

        val revealed = first.copy(body = "First ending")
        pager.reveal(first.id) { ApiResult.Success(revealed) }
        testScheduler.runCurrent()
        pager.load(first = false)
        testScheduler.runCurrent()
        assertEquals(listOf(revealed, second, Entry(3)), pager.page.value.items)
        assertTrue(pager.page.value.revealErrors.isEmpty())
    }

    @Test
    fun anEarlierRevealCannotRestoreContentAfterAccessIsLost() = runTest {
        val first = Entry(1)
        var allowed = true
        val denied = ApiResult.Error(HTTP_FORBIDDEN, "Private profile")
        val pager = ProfilePager(this, Entry::id) {
            if (allowed) ApiResult.Success(ProfileSlice(listOf(first), null)) else denied
        }

        pager.load(first = true)
        testScheduler.runCurrent()

        val reply = CompletableDeferred<ApiResult<Entry>>()
        pager.reveal(first.id) { reply.await() }
        testScheduler.runCurrent()
        assertEquals(setOf(first.id), pager.page.value.revealing)

        allowed = false
        pager.load(first = true)
        testScheduler.runCurrent()
        reply.complete(ApiResult.Success(first.copy(body = "Hidden ending")))
        testScheduler.runCurrent()
        assertTrue(pager.page.value.items.isEmpty())
        assertEquals(denied, pager.page.value.error)
    }

    @Test
    fun aRefreshKeepsTheRowsUntilTheFirstPageReplacesThem() = runTest {
        val reply = CompletableDeferred<ApiResult<ProfileSlice<Entry>>>()
        var refreshed = false
        val pager = ProfilePager(this, Entry::id) { cursor ->
            when {
                refreshed -> reply.await()
                cursor == null -> ApiResult.Success(ProfileSlice(listOf(Entry(1), Entry(2)), "next"))
                else -> ApiResult.Success(ProfileSlice(listOf(Entry(3)), "last"))
            }
        }

        pager.load(first = true)
        testScheduler.runCurrent()
        pager.load(first = false)
        testScheduler.runCurrent()

        refreshed = true
        pager.load(first = true)
        pager.load(first = false)
        testScheduler.runCurrent()
        assertEquals(listOf(Entry(1), Entry(2), Entry(3)), pager.page.value.items)
        assertTrue(pager.page.value.refreshing)

        reply.complete(ApiResult.Success(ProfileSlice(listOf(Entry(4), Entry(1)), "next")))
        testScheduler.runCurrent()
        assertEquals(listOf(Entry(4), Entry(1)), pager.page.value.items)
        assertFalse(pager.page.value.refreshing)
        assertFalse(pager.page.value.loading)
    }

    @Test
    fun aFailedRefreshKeepsTheRowsAndSaysWhyUntilTheNextOneSucceeds() = runTest {
        var offline = false
        val pager = ProfilePager(this, Entry::id) {
            if (offline) ApiResult.Error(null, "offline") else ApiResult.Success(ProfileSlice(listOf(Entry(1)), null))
        }

        pager.load(first = true)
        testScheduler.runCurrent()

        offline = true
        pager.load(first = true)
        testScheduler.runCurrent()
        assertEquals(listOf(Entry(1)), pager.page.value.items)
        assertNull(pager.page.value.error)
        assertFalse(pager.page.value.refreshing)
        assertEquals(ApiResult.Error(null, "offline"), pager.page.value.refreshError)

        pager.refresh()
        testScheduler.runCurrent()
        assertEquals(ApiResult.Error(null, "offline"), pager.page.value.refreshError)

        offline = false
        pager.refresh()
        testScheduler.runCurrent()
        assertNull(pager.page.value.refreshError)
    }

    @Test
    fun onlyAListAlreadyShownRefreshesInPlace() = runTest {
        val reply = CompletableDeferred<ApiResult<ProfileSlice<Entry>>>()
        var calls = 0
        val pager = ProfilePager(this, Entry::id) {
            calls++

            when (calls) {
                1 -> ApiResult.Error(null, "offline")
                2 -> ApiResult.Success(ProfileSlice(emptyList(), null))
                else -> reply.await()
            }
        }

        pager.load(first = true)
        testScheduler.runCurrent()
        pager.load(first = true)
        assertFalse(pager.page.value.refreshing)
        assertFalse(pager.page.value.empty)

        testScheduler.runCurrent()
        pager.load(first = true)
        testScheduler.runCurrent()
        assertTrue(pager.page.value.refreshing)
        assertTrue(pager.page.value.empty)

        reply.complete(ApiResult.Success(ProfileSlice(emptyList(), null)))
        testScheduler.runCurrent()
    }

    @Test
    fun aReturnReadsAgainThePagesShownAndKeepsThem() = runTest {
        val cursors = mutableListOf<String?>()
        val pager = ProfilePager(this, Entry::id) { cursor ->
            cursors += cursor

            val page = cursor?.toLong() ?: 0L
            ApiResult.Success(ProfileSlice((1L..20L).map { Entry(page * 100 + it) }, "${page + 1}".takeIf { page < 2 }))
        }

        pager.load(first = true)
        testScheduler.runCurrent()
        pager.load(first = false)
        testScheduler.runCurrent()
        pager.load(first = false)
        testScheduler.runCurrent()
        cursors.clear()
        pager.refresh()
        testScheduler.runCurrent()

        assertEquals(60, pager.page.value.items.size)
        assertEquals(listOf(null, "1", "2"), cursors)
        assertNull(pager.page.value.cursor)
        assertFalse(pager.page.value.refreshing)
    }

    @Test
    fun aRowDeletedFromNumberedPagesSkipsNoneOfTheNextOnes() = runTest {
        val server = (1L..45L).toMutableList()
        val pager = ProfilePager(this, Entry::id, numbered = 20) { cursor ->
            val page = cursor?.toInt() ?: 0
            val next = "${page + 1}".takeIf { (page + 1) * 20 < server.size }

            ApiResult.Success(ProfileSlice(server.drop(page * 20).take(20).map { Entry(it) }, next))
        }

        pager.load(first = true)
        testScheduler.runCurrent()

        listOf(1L, 2L, 3L).forEach { gone ->
            server.remove(gone)
            pager.change { rows -> rows.filterNot { it.id == gone } }
            pager.refresh()
            testScheduler.runCurrent()
        }

        repeat(2) {
            pager.load(first = false)
            testScheduler.runCurrent()
        }

        assertEquals((4L..45L).toList(), pager.page.value.items.map { it.id })
    }

    @Test
    fun aRowDeletedSkipsNoneEvenWhenTheRowsCannotBeReadAgain() = runTest {
        val server = (1L..45L).toMutableList()
        var offline = false
        val pager = ProfilePager(this, Entry::id, numbered = 20) { cursor ->
            val page = cursor?.toInt() ?: 0
            val next = "${page + 1}".takeIf { (page + 1) * 20 < server.size }

            if (offline) ApiResult.Error(null, "offline")
            else ApiResult.Success(ProfileSlice(server.drop(page * 20).take(20).map { Entry(it) }, next))
        }

        pager.load(first = true)
        testScheduler.runCurrent()

        offline = true
        server.remove(1L)
        pager.change { rows -> rows.filterNot { it.id == 1L } }
        pager.refresh()
        testScheduler.runCurrent()
        offline = false

        repeat(3) {
            pager.load(first = false)
            testScheduler.runCurrent()
        }

        assertEquals((2L..45L).toList(), pager.page.value.items.map { it.id })
    }

    @Test
    fun aReturnShowsNoSignOfReadingAndKeepsWhatTheMemberRevealed() = runTest {
        val reply = CompletableDeferred<ApiResult<ProfileSlice<Entry>>>()
        var returned = false
        val pager = ProfilePager(this, Entry::id) {
            if (returned) reply.await() else ApiResult.Success(ProfileSlice(listOf(Entry(1)), null))
        }

        pager.load(first = true)
        testScheduler.runCurrent()
        pager.reveal(1) { ApiResult.Success(Entry(1, "The ending")) }
        testScheduler.runCurrent()

        val shown = pager.page.value
        returned = true
        pager.refresh()
        testScheduler.runCurrent()
        assertEquals(shown, pager.page.value)

        reply.complete(ApiResult.Success(ProfileSlice(listOf(Entry(2), Entry(1)), null)))
        testScheduler.runCurrent()
        assertEquals(listOf(Entry(2), Entry(1, "The ending")), pager.page.value.items)
    }

    @Test
    fun aRowReadAgainDuringItsRevealStaysAsTheServerLastSaidUntilTheNextReveal() = runTest {
        val reply = CompletableDeferred<ApiResult<Entry>>()
        var listed = Entry(1, "Veiled")
        val pager = ProfilePager(this, Entry::id) { ApiResult.Success(ProfileSlice(listOf(listed), null)) }
        val keep: (Entry, Entry) -> Entry = { row, _ -> row }

        pager.load(first = true)
        testScheduler.runCurrent()
        pager.reveal(1, keep) { reply.await() }
        testScheduler.runCurrent()

        listed = Entry(1, "Veiled again")
        pager.refresh()
        testScheduler.runCurrent()
        reply.complete(ApiResult.Success(Entry(1, "The old ending")))
        testScheduler.runCurrent()
        assertEquals(listOf(listed), pager.page.value.items)

        pager.reveal(1, keep) { ApiResult.Success(Entry(1, "The new ending")) }
        testScheduler.runCurrent()
        assertEquals(listOf(Entry(1, "The new ending")), pager.page.value.items)
    }

    @Test
    fun theNextPageAskedDuringAReturnWaitsForItsCursor() = runTest {
        val reply = CompletableDeferred<ApiResult<ProfileSlice<Entry>>>()
        val cursors = mutableListOf<String?>()
        var returned = false
        val pager = ProfilePager(this, Entry::id) { cursor ->
            cursors += cursor

            when {
                cursor != null -> ApiResult.Success(ProfileSlice(listOf(Entry(3)), null))
                returned -> reply.await()
                else -> ApiResult.Success(ProfileSlice(listOf(Entry(1)), "old"))
            }
        }

        pager.load(first = true)
        testScheduler.runCurrent()
        returned = true
        pager.refresh()
        pager.load(first = false)
        testScheduler.runCurrent()
        reply.complete(ApiResult.Success(ProfileSlice(listOf(Entry(2), Entry(1)), "new")))
        testScheduler.runCurrent()

        assertEquals(listOf(null, null, "new"), cursors)
        assertEquals(listOf(2L, 1L, 3L), pager.page.value.items.map { it.id })
        assertFalse(pager.page.value.loading)
    }

    @Test
    fun aFailedReturnLeavesTheRowsAndTheirCursor() = runTest {
        var offline = false
        val pager = ProfilePager(this, Entry::id) {
            if (offline) ApiResult.Error(null, "offline") else ApiResult.Success(ProfileSlice(listOf(Entry(1)), "next"))
        }

        pager.load(first = true)
        testScheduler.runCurrent()

        val shown = pager.page.value
        offline = true
        pager.refresh()
        testScheduler.runCurrent()

        assertEquals(shown.copy(refreshError = ApiResult.Error(null, "offline")), pager.page.value)
    }
}
