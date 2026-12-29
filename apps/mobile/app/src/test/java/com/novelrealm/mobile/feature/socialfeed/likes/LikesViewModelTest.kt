package com.novelrealm.mobile.feature.socialfeed.likes

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.mobile.core.data.likes.FakeLikeApi
import com.novelrealm.mobile.core.data.likes.LikesRepository
import com.novelrealm.mobile.core.data.likes.LikesTarget
import com.novelrealm.mobile.core.data.likes.liker
import com.novelrealm.mobile.core.database.write.KeyedLocks
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class LikesViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val post = PressedHeart(LikesTarget.Post(7), count = 3, revealed = false)
    private val server = FakeLikeApi((1L..5L).map { liker(it) }, pageSize = 2)
    private val hearts = KeyedLocks<LikesTarget>()

    private fun opened(heart: PressedHeart = post) =
        LikesViewModel(heart.savedIn(SavedStateHandle()), LikesRepository(server, hearts))

    private val LikesViewModel.ids get() = uiState.value.members?.map { it.userId }

    @Test
    fun theTitleHasTheCountOfTheHeartUntilTheServerGivesItsOwn() = runTest {
        val model = hearts.withLock(post.target) {
            opened().also {
                assertEquals(3L, it.uiState.value.total)
                assertNull(it.ids)
            }
        }

        assertEquals(5L, model.uiState.value.total)
        assertEquals(listOf(1L, 2L), model.ids)
    }

    @Test
    fun thePagesFollowOneAnotherUntilTheLast() {
        val model = opened()

        repeat(4) { model.onAction(LikesAction.More) }

        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), model.ids)
        assertEquals(listOf(0, 1, 2), server.reads.map { it.page })
    }

    @Test
    fun aListThatCouldNotBeReadLoadsOnRetry() {
        server.offline = true

        val model = opened()

        assertTrue(model.uiState.value.failed)

        server.offline = false
        model.onAction(LikesAction.Retry)

        assertFalse(model.uiState.value.failed)
        assertEquals(listOf(1L, 2L), model.ids)
    }

    @Test
    fun aLaterPageThatFailsKeepsTheMembersShownAndWaitsForARetry() {
        val model = opened()
        server.offline = true
        repeat(2) { model.onAction(LikesAction.More) }

        assertFalse(model.uiState.value.failed)
        assertEquals(listOf(1L, 2L), model.ids)
        assertEquals(listOf(0, 1), server.reads.map { it.page })

        server.offline = false
        model.onAction(LikesAction.Retry)

        assertEquals(listOf(1L, 2L, 3L, 4L), model.ids)
    }

    @Test
    fun aHeartPutBetweenTwoPagesShowsNoMemberTwice() {
        val model = opened()
        server.likers = listOf(liker(9)) + server.likers

        model.onAction(LikesAction.More)

        assertEquals(listOf(1L, 2L, 3L), model.ids)
        assertEquals(6L, model.uiState.value.total)
    }

    @Test
    fun aPollReadsThePagesShownAgainAndLosesTheHeartTakenBack() {
        val model = opened()
        model.onAction(LikesAction.More)
        server.likers = server.likers.filter { it.userId != 2L }

        model.onAction(LikesAction.Poll)

        assertEquals(listOf(1L, 3L, 4L, 5L), model.ids)
        assertEquals(4L, model.uiState.value.total)
        assertEquals(listOf(0, 1, 0, 1), server.reads.map { it.page })
        assertFalse(model.uiState.value.next.canStart())
    }

    @Test
    fun aPollWithoutConnectionKeepsTheMembersShown() {
        val model = opened()
        server.offline = true

        model.onAction(LikesAction.Poll)

        assertEquals(LikesUiState(5, server.likers.take(2), NextPage("1")), model.uiState.value)
    }

    @Test
    fun aPollFindsThatThePostIsGone() {
        val model = opened()
        server.removed = true

        model.onAction(LikesAction.Poll)

        assertTrue(model.uiState.value.gone)
    }

    @Test
    fun theNextPageAskedDuringAPollIsShown() = runTest {
        val model = opened()

        hearts.withLock(post.target) {
            model.onAction(LikesAction.Poll)
            model.onAction(LikesAction.More)
        }

        assertEquals(listOf(1L, 2L, 3L, 4L), model.ids)
        assertEquals(listOf(0, 1), server.reads.map { it.page })
    }

    @Test
    fun theHeartOfAReplyUnderAMarkedPostIsReadAsTheReaderOpenedIt() {
        opened(PressedHeart(LikesTarget.Reply(15), count = 2, revealed = true))

        assertEquals(listOf(FakeLikeApi.Read(LikesTarget.Reply(15), page = 0, reveal = true)), server.reads)
    }
}
