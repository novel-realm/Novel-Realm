package com.novelrealm.mobile.feature.reader.passage.social

import androidx.lifecycle.ViewModelStore
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.chapterActivity
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L
private const val BLOCK = 3
private const val FIRE = "🔥"
private val OFFLINE_MESSAGE = UiText.Resource(R.string.error_network_unreachable_message)

class PassageSocialViewModelVoteTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var thread: List<PassageCommentResponse> = emptyList()
    private val passageActivityApi = FakePassageActivityApi().apply { onActivity = { chapterActivity() } }
    private val passageCommentApi = FakePassageCommentApi().apply { onThread = { thread } }

    private fun viewModel(): PassageSocialViewModel {
        val composer = DiscussionComposerStore(
            userRepository(FakeProfileApi().apply { onMe = { throw IOException("offline") } }),
            GifRepository(FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(true) } }),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

        return PassageSocialViewModel(CHAPTER_ID, PassageRepository(passageActivityApi, passageCommentApi),
            updates, composer, AnchorRepository(FakeAnnotationAnchorApi()))
    }

    @Test
    fun aSecondTapWaitsForTheVoteOnItsWayAndTheNextVoteClearsTheFailure() = runTest {
        val refused = CompletableDeferred<Unit>()
        val sent = mutableListOf<Pair<Long, Int>>()
        thread = listOf(comment(1))
        passageCommentApi.onVoteOnComment = { id, body ->
            sent += id to body.value
            refused.await()

            throw IOException("offline")
        }

        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        repeat(2) { viewModel.dispatch(DiscussionAction.Vote(1, 1, active = true)) }
        assertEquals(1, viewModel.uiState.value.discussion.threads.single().myVote)
        assertEquals(listOf(1L to 1), sent)

        refused.complete(Unit)

        assertEquals(listOf(1L to 1, 1L to 1), sent)
        assertEquals(listOf(comment(1)).map { it.toThreadComment() }, viewModel.uiState.value.discussion.threads)
        assertEquals(OFFLINE_MESSAGE, viewModel.uiState.value.discussion.actionError)

        passageCommentApi.onVoteOnComment = { id, body -> CommentVotesResponse(id, 0, 1, body.value) }
        viewModel.dispatch(DiscussionAction.Vote(1, 1, active = true))

        assertEquals(1, viewModel.uiState.value.discussion.threads.single().myVote)
        assertNull(viewModel.uiState.value.discussion.actionError)
    }

    @Test
    fun aVoteThatGoesThroughKeepsTheFailureOfAnotherVote() = runTest {
        val accepted = CompletableDeferred<Unit>()
        thread = listOf(comment(1), comment(2))
        passageCommentApi.onVoteOnComment = { id, body ->
            if (id == 2L) throw IOException("offline")

            accepted.await()
            CommentVotesResponse(id, 0, 1, body.value)
        }

        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.dispatch(DiscussionAction.Vote(1, 1, active = true))
        viewModel.dispatch(DiscussionAction.Vote(2, 1, active = true))
        accepted.complete(Unit)

        assertEquals(listOf(1, 0), viewModel.uiState.value.discussion.threads.map { it.myVote })
        assertEquals(OFFLINE_MESSAGE, viewModel.uiState.value.discussion.actionError)
    }

    @Test
    fun aReactionAndAnEditStillWaitingForTheNetworkAreSentOnceTheNextChapterHasOpened() = runTest {
        val connected = CompletableDeferred<Unit>()
        val chapter = ViewModelStore()
        val mine = commentBy(1, userId = 7, pseudo = "Margaux", mine = true)
        val sent = mutableListOf<String>()

        thread = listOf(mine)
        passageCommentApi.onReactToComment = { id, body ->
            connected.await()
            sent += body.emoji
            CommentReactionsResponse(id, listOf(body.emoji), emptyList())
        }

        passageCommentApi.onUpdate = { _, body ->
            connected.await()
            sent += body.body
            mine.copy(body = body.body)
        }

        val viewModel = viewModel()

        chapter.put("passages", viewModel)
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.dispatch(DiscussionAction.React(1, FIRE))
        viewModel.dispatch(DiscussionAction.StartEdit(mine.toThreadComment(), rootId = 1))
        viewModel.dispatch(DiscussionAction.ChangeDraft("Corrected"))
        viewModel.dispatch(DiscussionAction.Send)
        chapter.clear()
        connected.complete(Unit)

        assertEquals(listOf(FIRE, "Corrected"), sent)
    }
}
