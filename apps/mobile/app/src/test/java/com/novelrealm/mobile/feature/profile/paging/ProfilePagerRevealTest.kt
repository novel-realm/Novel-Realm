package com.novelrealm.mobile.feature.profile.paging

import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection.HTTP_FORBIDDEN

/** What the pager of a profile does with a row the member reveals. */
class ProfilePagerRevealTest {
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

        settled { pager.load(first = true) }
        settled { pager.reveal(1, keep) { reply.await() } }

        listed = Entry(1, "Veiled again")
        settled { pager.refresh() }
        settled { reply.complete(ApiResult.Success(Entry(1, "The old ending"))) }
        assertEquals(listOf(listed), pager.page.value.items)

        settled { pager.reveal(1, keep) { ApiResult.Success(Entry(1, "The new ending")) } }
        assertEquals(listOf(Entry(1, "The new ending")), pager.page.value.items)
    }

    @Test
    fun thePageKeepsARowAsTheServerOpenedItUntilTheListLoadsAgain() = runTest {
        val opened = Entry(1, "The ending, edited since")
        val pager = ProfilePager(this, Entry::id) { ApiResult.Success(ProfileSlice(listOf(Entry(1), Entry(2)), null)) }

        settled { pager.load(first = true) }
        settled { pager.reveal(1) { ApiResult.Success(opened) } }
        assertEquals(mapOf(1L to opened), pager.page.value.opened)

        settled { pager.load(first = true) }
        assertTrue(pager.page.value.opened.isEmpty())
    }

    /** Runs [step], then all it started. */
    private fun TestScope.settled(step: () -> Unit) {
        step()
        testScheduler.runCurrent()
    }
}
