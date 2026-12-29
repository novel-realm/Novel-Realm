package com.novelrealm.mobile.feature.reader.comment.discussion

import com.novelrealm.client.model.CommentCountResponse
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentApi
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentFeedbackApi
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.testing.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L

private val Reply = chapterComment(id = 21, body = "Réponse").copy(userId = 30, pseudo = "Carole")
private val Root = chapterComment(id = 2, body = "Racine").copy(userId = 20, pseudo = "Bob", replies = listOf(Reply))

class ChapterCommentsViewModelFeedbackTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val commentApi = FakeChapterCommentApi().apply {
        onList = { _, page -> chapterCommentPage(listOf(Root), page = page, totalPages = 1) }
        onCount = { CommentCountResponse(2) }
    }

    private val feedbackApi = FakeChapterCommentFeedbackApi()

    @Test
    fun aTapSaysWhetherItPutsTheEmojiOrTheVoteOrTakesItBack() = runTest {
        val emojis = mutableListOf<Boolean?>()
        val votes = mutableListOf<Boolean?>()
        feedbackApi.onReact = { id, body ->
            emojis += body.active
            CommentReactionsResponse(id, listOf(body.emoji).filter { body.active == true }, emptyList())
        }

        feedbackApi.onVote = { id, body ->
            votes += body.active
            CommentVotesResponse(id, 0, 0, if (body.active == true) body.value else 0)
        }

        val viewModel = viewModel()
        repeat(2) {
            viewModel.dispatch(DiscussionAction.React(commentId = 21, emoji = "🔥"))
            viewModel.dispatch(DiscussionAction.Vote(commentId = 2, value = 1, active = it == 0))
        }

        assertEquals(listOf(true, false), emojis)
        assertEquals(listOf(true, false), votes)
    }

    private fun viewModel(): ChapterCommentsViewModel {
        val composer = DiscussionComposerStore(userRepository(), GifRepository(FakeGifApi()),
            CoroutineScope(mainDispatcherRule.dispatcher), signedInGifFavorites())
        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

        return ChapterCommentsViewModel(CHAPTER_ID, CommentRepository(commentApi, feedbackApi), updates, composer)
    }
}
