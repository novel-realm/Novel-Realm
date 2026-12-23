package com.novelrealm.mobile.feature.socialfeed.hidden

import com.novelrealm.client.api.PostModerationApi
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.publication.PostChange
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.unusedApi
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HiddenPostsViewModelTest {
    @get:Rule
    val dispatcher = MainDispatcherRule()

    private val post = socialPost(7, text = "A chapter")
    private val returned = mutableListOf<Long>()
    private var offline = false
    private val moderation = object : PostModerationApi by unusedApi<PostModerationApi>() {
        override suspend fun unhide(id: Long) {
            if (offline) throw IOException("offline")

            returned += id
        }
    }

    private val posts = SocialPublicationRepository(unusedApi(), unusedApi(), unusedApi(), unusedApi(), moderation)
    private val model by lazy { HiddenPostsViewModel(posts) }

    @Test
    fun aPostHiddenFromItsPageComesBackToTheListsWithItsUndo() = runTest(dispatcher.dispatcher) {
        posts.hiddenFromPage.offer(post)

        val notice = model.uiState.value.notices.single()
        var change: PostChange? = null
        backgroundScope.launch { change = posts.changes.first() }
        end(NrNoticeResult.Performed)

        assertEquals(UiText.Resource(R.string.feed_post_hidden_message), notice.message)
        assertEquals(UiText.Resource(R.string.common_undo), notice.actionLabel)
        assertEquals(listOf(post.id), returned)
        assertEquals(PostChange.Visibility(post, false), change)
        assertTrue(model.uiState.value.notices.isEmpty())
    }

    @Test
    fun aNoticeThatEndsAloneLeavesThePostHidden() {
        posts.hiddenFromPage.offer(post)
        end(NrNoticeResult.Dismissed)

        assertTrue(returned.isEmpty())
        assertTrue(model.uiState.value.notices.isEmpty())
    }

    @Test
    fun aPostThatCannotComeBackSaysSoAndOffersAnotherTry() {
        offline = true
        posts.hiddenFromPage.offer(post)
        end(NrNoticeResult.Performed)

        val failure = model.uiState.value.notices.single()
        offline = false
        end(NrNoticeResult.Performed)

        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), failure.message)
        assertEquals(UiText.Resource(R.string.common_retry), failure.actionLabel)
        assertEquals(listOf(post.id), returned)
        assertTrue(model.uiState.value.notices.isEmpty())
    }

    @Test
    fun anotherTryThatFailsTooIsSaidAgainRatherThanTakenForTheNoticeAlreadyShown() {
        offline = true
        posts.hiddenFromPage.offer(post)
        end(NrNoticeResult.Performed)

        val first = model.uiState.value.notices.single()
        end(NrNoticeResult.Performed)

        val second = model.uiState.value.notices.single()
        assertEquals(first.message, second.message)
        assertNotEquals(first.id, second.id)
    }

    @Test
    fun theNextAccountSeesNothingOfThePostsHiddenBefore() {
        posts.hiddenFromPage.offer(post)
        posts.hiddenFromPage.onSessionEnded()

        assertTrue(model.uiState.value.notices.isEmpty())
    }

    private fun end(result: NrNoticeResult) =
        model.onAction(HiddenPostsAction.NoticeEnded(model.uiState.value.notices.single().id, result))
}
