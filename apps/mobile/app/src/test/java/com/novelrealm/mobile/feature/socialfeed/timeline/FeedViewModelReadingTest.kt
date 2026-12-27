package com.novelrealm.mobile.feature.socialfeed.timeline

import com.novelrealm.client.api.SocialFeedApi
import com.novelrealm.client.model.CursorPageResponseSocialPostResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.data.publication.withoutPublication
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.socialfeed.paging.PageChanges
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FeedViewModelReadingTest {
    @get:Rule val dispatcher = MainDispatcherRule()
    @get:Rule val folder = TemporaryFolder()

    private val testbed by lazy { FeedTestbed(dispatcher.dispatcher, folder.root) }

    @Test
    fun theFirstAndOlderPagesAlwaysAskForEveryReadablePost() {
        val model = testbed.model { cursor ->
            val first = cursor == null

            CursorPageResponseSocialPostResponse(listOf(socialPost(if (first) 2 else 1)), if (first) "tail" else null)
        }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.More)

        assertEquals(listOf(SocialFeedApi.ScopeFeed.COMMUNITY, SocialFeedApi.ScopeFeed.COMMUNITY), testbed.scopes)
        assertEquals(listOf(2L, 1L), model.uiState.value.visible.map { it.id })
    }

    @Test
    fun twoPublishesAnsweredOutOfOrderDuringARefreshKeepTheirServerOrderAndUniqueKeys() {
        val newest = socialPost(4).copy(mine = true)
        val earlier = socialPost(2).copy(mine = true)
        val changes = PageChanges()
        changes.changes += listOf(newest, earlier, newest).map { PostChange.Published(it) }

        val updated = changes.newest(listOf(socialPost(3), socialPost(1)))

        assertEquals(listOf(4L, 3L, 2L, 1L), updated.map { it.id })
    }

    @Test
    fun thePillMergesOtherArrivalsAroundTheMembersNewPostByTime() {
        val first = socialPost(1)
        val oldest = socialPost(2)
        val sent = socialPost(3).copy(mine = true)
        val latest = socialPost(4)
        var calls = 0
        val model = testbed.model {
            val rows = if (++calls == 1) listOf(first) else listOf(latest, sent, oldest, first)

            CursorPageResponseSocialPostResponse(rows, null)
        }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.Poll)

        assertEquals(listOf(sent, first), model.uiState.value.visible)
        assertEquals(listOf(latest, oldest), model.uiState.value.pending)

        model.onAction(FeedAction.ShowArrivals)

        assertEquals(listOf(latest, sent, oldest, first), model.uiState.value.visible)
    }

    @Test
    fun aRefreshAfterAFailedOlderPageBringsTheNewestPostsAndLeavesTheOlderPageToAsk() {
        val first = socialPost(2)
        val arrival = first.copy(id = 3)
        val older = first.copy(id = 1)
        val cursors = mutableListOf<String?>()
        val model = testbed.model { cursor ->
            cursors += cursor

            when (cursors.size) {
                1 -> CursorPageResponseSocialPostResponse(listOf(first), "tail")
                2 -> throw IOException("offline")
                3 -> CursorPageResponseSocialPostResponse(listOf(arrival, first), "tail")
                else -> CursorPageResponseSocialPostResponse(listOf(older), null)
            }
        }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.More)
        model.onAction(FeedAction.Pull)
        model.onAction(FeedAction.More)

        assertEquals(listOf(null, "tail", null, "tail"), cursors)
        assertEquals(listOf(arrival, first, older), model.uiState.value.posts)
    }

    @Test
    fun aPullDoesNotWaitForTheOlderPageOnItsWay() {
        val first = socialPost(2)
        val arrival = first.copy(id = 3)
        val slow = CompletableDeferred<CursorPageResponseSocialPostResponse>()
        var calls = 0
        val model = testbed.model {
            when (++calls) {
                1 -> CursorPageResponseSocialPostResponse(listOf(first), "tail")
                2 -> slow.await()
                else -> CursorPageResponseSocialPostResponse(listOf(arrival, first), "tail")
            }
        }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.More)
        model.onAction(FeedAction.Pull)
        slow.complete(CursorPageResponseSocialPostResponse(listOf(first.copy(id = 1)), null))

        assertEquals(3, calls)
        assertEquals(listOf(arrival, first), model.uiState.value.posts)
        assertEquals(false, model.uiState.value.pulling)
        assertEquals(OlderPage.Idle, model.uiState.value.older)
        assertEquals("tail", model.uiState.value.cursor)
    }

    @Test
    fun whatTheMemberDoesDuringARefreshOutlivesItsAnswer() {
        val first = socialPost(1)
        val note = socialPost(2).copy(mine = true)
        val slow = CompletableDeferred<CursorPageResponseSocialPostResponse>()
        var calls = 0
        val model = testbed.model {
            if (++calls == 1) CursorPageResponseSocialPostResponse(listOf(first), null) else slow.await()
        }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.Refresh)
        testbed.publications.announce(PostChange.Published(note))
        testbed.publications.announce(PostChange.Reacted(first.id, reacted = true, count = 1))
        slow.complete(CursorPageResponseSocialPostResponse(listOf(first), null))

        assertEquals(listOf(note, first.copy(reacted = true, reactionCount = 1)), model.uiState.value.visible)
    }

    @Test
    fun aRefreshCutAboveThePostsShownSaysSoRatherThanLeaveAHole() {
        val shown = socialPost(1)
        val newest = socialPost(9)
        val missing = socialPost(5)
        var calls = 0
        val model = testbed.model { cursor ->
            when {
                ++calls == 1 -> CursorPageResponseSocialPostResponse(listOf(shown), null)
                cursor == null -> CursorPageResponseSocialPostResponse(listOf(newest), "next")
                calls == 3 -> throw IOException("offline")
                else -> CursorPageResponseSocialPostResponse(listOf(missing, shown), null)
            }
        }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.Refresh)

        val cut = model.uiState.value
        model.onAction(FeedAction.Noticed(cut.shownNotices.single().id, NrNoticeResult.Performed))

        assertEquals(emptyList<Any>(), cut.pending)
        assertEquals(listOf(shown), cut.visible)
        assertEquals(listOf(newest, missing), model.uiState.value.pending)
    }

    @Test
    fun aRefreshFarDownTheFilReadsASettledNumberOfPostsAgainAndKeepsTheOnesUnder() {
        val posts = (100L downTo 1L).map { socialPost(it) }
        val cursors = mutableListOf<String?>()
        val model = testbed.model { cursor ->
            val from = cursor?.toInt() ?: 0

            cursors += cursor
            CursorPageResponseSocialPostResponse(posts.drop(from).take(20), "${from + 20}".takeIf { from + 20 < 100 })
        }

        model.onAction(FeedAction.Refresh)
        repeat(4) { model.onAction(FeedAction.More) }
        cursors.clear()
        model.onAction(FeedAction.Refresh)

        assertEquals(listOf(null, "20", "40"), cursors)
        assertEquals(posts, model.uiState.value.posts)
        assertEquals(null, model.uiState.value.cursor)
    }

    @Test
    fun aRetriedRefreshKeepsWithdrawalsMadeDuringTheLoadAndWhileOffline() {
        val first = socialPost(3, text = "Keep the discussion").copy(mine = true, replyCount = 1)
        val second = socialPost(2, text = "Remove entirely").copy(mine = true)
        val last = socialPost(1)
        val waiting = CompletableDeferred<CursorPageResponseSocialPostResponse>()
        var calls = 0
        val model = testbed.model {
            when (++calls) {
                1 -> CursorPageResponseSocialPostResponse(listOf(first, second, last), null)
                2 -> CursorPageResponseSocialPostResponse(listOf(first, second), "tail")
                3 -> waiting.await()
                else -> CursorPageResponseSocialPostResponse(listOf(first.withoutPublication(), last), null)
            }
        }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.Refresh)
        model.withdraw(first)
        waiting.completeExceptionally(IOException("offline"))
        model.withdraw(second)

        val offline = model.uiState.value.visible
        model.onAction(FeedAction.Refresh)

        assertEquals(listOf(first.withoutPublication(), last), offline)
        assertEquals(4, calls)
        assertEquals(listOf(first.withoutPublication(), last), model.uiState.value.visible)
    }

    @Test
    fun aPullOrATapOnThePillBringsTheArrivalsInAndAFailedRefreshSaysSoOnce() {
        val first = socialPost(2)
        val arrival = first.copy(id = 3, publishedAt = "2026-12-05T12:00:05Z")
        var calls = 0
        val model = testbed.model {
            calls++

            when (calls) {
                1 -> CursorPageResponseSocialPostResponse(listOf(first), null)
                3, 4 -> throw IOException("offline")
                else -> CursorPageResponseSocialPostResponse(listOf(arrival, first), null)
            }
        }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.Poll)

        val waiting = model.uiState.value.pending
        model.onAction(FeedAction.Pull)
        model.onAction(FeedAction.Poll)

        assertEquals(listOf(arrival), waiting)
        assertEquals(listOf(arrival, first), model.uiState.value.posts)
        assertEquals(listOf(UiText.Resource(R.string.feed_refresh_failed_message)),
            model.uiState.value.notices.map { it.message })
        assertEquals(false, model.uiState.value.pulling)

        val retry = model.uiState.value.shownNotices.single()
        model.onAction(FeedAction.Noticed(retry.id, NrNoticeResult.Performed))

        assertEquals(UiText.Resource(R.string.common_retry), retry.actionLabel)
        assertEquals(5, calls)
        assertEquals(null, model.uiState.value.error)
        assertEquals(emptyList<Any>(), model.uiState.value.shownNotices)
    }

    @Test
    fun aPullShowsTheArrivalsItBringsRatherThanAnnouncingThem() {
        val first = socialPost(2)
        val arrival = first.copy(id = 3, publishedAt = "2026-12-05T12:00:05Z")
        val answers = ArrayDeque(listOf(listOf(first), listOf(arrival, first)))
        val model = testbed.model { CursorPageResponseSocialPostResponse(answers.removeFirst(), null) }

        model.onAction(FeedAction.Refresh)
        model.onAction(FeedAction.Pull)

        assertEquals(listOf(arrival, first), model.uiState.value.posts)
        assertEquals(emptyList<Any>(), model.uiState.value.pending)
    }

    @Test
    fun theOlderPageLoadsAndFailsAtTheEndOfTheListWithoutANotice() {
        val first = socialPost(2)
        val older = first.copy(id = 1)
        val seen = mutableListOf<OlderPage>()
        var calls = 0
        lateinit var feed: FeedViewModel
        feed = testbed.model { cursor ->
            calls++
            seen += feed.uiState.value.older

            when {
                cursor == null -> CursorPageResponseSocialPostResponse(listOf(first), "tail")
                calls == 2 -> throw IOException("offline")
                else -> CursorPageResponseSocialPostResponse(listOf(older), null)
            }
        }

        feed.onAction(FeedAction.Refresh)
        feed.onAction(FeedAction.More)

        val failed = feed.uiState.value
        feed.onAction(FeedAction.More)

        assertEquals(listOf(OlderPage.Idle, OlderPage.Loading, OlderPage.Loading), seen)
        assertEquals(OlderPage.Failed(UiText.Resource(R.string.error_network_unreachable_message)), failed.older)
        assertEquals(emptyList<Any>(), failed.notices)
        assertEquals(OlderPage.Idle, feed.uiState.value.older)
        assertEquals(listOf(first, older), feed.uiState.value.posts)
    }

    private fun FeedViewModel.withdraw(post: SocialPostResponse) {
        onAction(FeedAction.Delete(post))
        onAction(FeedAction.Noticed(uiState.value.deleting.single().notice.id, NrNoticeResult.Dismissed))
    }
}
