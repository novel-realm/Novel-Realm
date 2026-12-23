package com.novelrealm.mobile.feature.reader.passage.social

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.client.model.CommentReactionsResponse
import com.novelrealm.client.model.CommentVotesResponse
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.account.FakeMentionApis
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.blockActivity
import com.novelrealm.mobile.core.data.passage.chapterActivity
import com.novelrealm.mobile.core.data.passage.emojiTally
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L
private const val BLOCK = 3
private const val FIRE = "🔥"
private const val MENTION_SEARCH_PAUSE_MILLIS = 250L
private val OFFLINE_MESSAGE = UiText.Resource(R.string.error_network_unreachable_message)

@OptIn(ExperimentalCoroutinesApi::class)
class PassageSocialViewModelThreadTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var activity = chapterActivity()
    private var thread: List<PassageCommentResponse> = emptyList()
    private var commentReactions =
        CommentReactionsResponse(commentId = 0, myReactions = emptyList(), reactions = emptyList())
    private var votes = CommentVotesResponse(commentId = 0, dislikes = 0, likes = 0, myVote = 0)
    private var failure: Exception? = null

    private val threadRequests = mutableListOf<Int>()
    private val posted = mutableListOf<CreatePassageCommentRequest>()
    private val deleted = mutableListOf<Long>()

    private val passageActivityApi = FakePassageActivityApi().apply { onActivity = { answer(activity) } }

    private val passageCommentApi = FakePassageCommentApi().apply {
        onThread = { blockIndex ->
            threadRequests += blockIndex
            answer(thread)
        }

        onComment = { body ->
            posted += body
            answer(passageComment(id = posted.size.toLong(), body = body.body.orEmpty()))
        }

        onReactToComment = { _, _ -> answer(commentReactions) }
        onVoteOnComment = { _, _ -> answer(votes) }
        onDelete = { annotationId ->
            deleted += annotationId
            answer(Unit)
        }
    }

    private val searches = mutableListOf<String>()
    private val profileApi = FakeProfileApi().apply { onMe = { throw IOException("offline") } }
    private val mentionApis = FakeMentionApis().apply {
        onSuggest = { (_, query) ->
            searches += query.orEmpty()
            listOf(mentionSuggestion(id = 10, pseudo = "Bob"))
        }
    }

    private val gifApi = FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(true) } }

    private fun viewModel(chapterId: Long = CHAPTER_ID): PassageSocialViewModel {
        val composer = DiscussionComposerStore(
            userRepository(profileApi, mentionApis = mentionApis),
            GifRepository(gifApi),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

        return PassageSocialViewModel(chapterId, PassageRepository(passageActivityApi, passageCommentApi),
            updates, composer, AnchorRepository(FakeAnnotationAnchorApi()))
    }

    private fun <T> answer(value: T): T = failure?.let { throw it } ?: value

    @Test
    fun openingAThreadShowsTheCommentsOfItsBlock() = runTest {
        thread = listOf(comment(1))

        val viewModel = viewModel()

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))

        val state = viewModel.uiState.value
        assertEquals(BLOCK, state.threadBlock)
        assertEquals(listOf(comment(1)), state.thread)
        assertEquals(false, state.threadLoading)
        assertEquals(listOf(BLOCK), threadRequests)
    }

    @Test
    fun aThreadOpenedForACommentTheMemberCannotReadSaysItUntilTheCommentIsBack() = runTest {
        thread = listOf(comment(1))

        val viewModel = viewModel()

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK, highlight = 1))
        assertEquals(false, viewModel.uiState.value.commentMissing)

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK, highlight = 2))
        assertEquals(true, viewModel.uiState.value.commentMissing)

        val readable = viewModel.uiState.value.afterLoad(ApiResult.Success(listOf(comment(1), comment(2))))
        assertEquals(false, readable.commentMissing)
    }

    @Test
    fun aThreadThatFailsToLoadShowsTheError() = runTest {
        failure = IOException()

        val viewModel = viewModel()

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))

        assertEquals(OFFLINE_MESSAGE, viewModel.uiState.value.error)
        assertEquals(false, viewModel.uiState.value.threadLoading)
    }

    @Test
    fun sendingPlacesTheConfirmedCommentInTheThreadWithoutRefetching() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.onAction(PassageSocialAction.ChangeDraft("  Superbe passage \n"))
        viewModel.onAction(PassageSocialAction.ToggleSpoiler)

        viewModel.onAction(PassageSocialAction.Send)

        val request = CreatePassageCommentRequest(
            blockIndex = BLOCK,
            body = "Superbe passage",
            mentionedUserIds = emptyList(),
            spoiler = true,
        )

        assertEquals(listOf(request), posted)

        val state = viewModel.uiState.value
        assertEquals("", state.draft)
        assertEquals(false, state.spoiler)
        assertEquals(false, state.isSending)
        assertEquals(mapOf(BLOCK to blockActivity(BLOCK, commentCount = 1)), state.activity)
        assertEquals(listOf(BLOCK), threadRequests)
        assertEquals("Superbe passage", state.thread.single().body)
    }

    @Test
    fun theSentCommentIsHighlightedUntilTheThreadHasShownIt() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.onAction(PassageSocialAction.ChangeDraft("Superbe"))

        viewModel.onAction(PassageSocialAction.Send)
        assertEquals(1L, viewModel.uiState.value.highlightedCommentId)

        viewModel.onAction(PassageSocialAction.HighlightShown)
        assertNull(viewModel.uiState.value.highlightedCommentId)
    }

    @Test
    fun aReplyCarriesItsParentAndTheMentionOfItsAuthor() = runTest {
        val reply = commentBy(2, userId = 10, pseudo = "Alice")
        thread = listOf(comment(1, replies = listOf(reply)))

        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))

        viewModel.onAction(PassageSocialAction.StartReply(reply))
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Alice tout à fait"))
        viewModel.onAction(PassageSocialAction.Send)

        val request = posted.single()
        assertEquals(2L, request.parentId)
        assertEquals(listOf(10L), request.mentionedUserIds)
    }

    @Test
    fun nothingIsSentWithoutAnOpenThreadOrContent() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.ChangeDraft("Superbe"))

        viewModel.onAction(PassageSocialAction.Send)
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.onAction(PassageSocialAction.ChangeDraft(" "))
        viewModel.onAction(PassageSocialAction.Send)

        assertEquals(emptyList<CreatePassageCommentRequest>(), posted)
    }

    @Test
    fun anEditedPassageDraftGetsANewKeyAndRetriesKeepIt() = runTest {
        val model = viewModel()
        model.onAction(PassageSocialAction.OpenThread(BLOCK))
        model.onAction(PassageSocialAction.ChangeDraft("First"))
        failure = IOException()
        model.onAction(PassageSocialAction.Send)
        model.onAction(PassageSocialAction.ChangeDraft("Changed"))
        model.onAction(PassageSocialAction.Send)
        failure = null
        activity = chapterActivity(blocks = listOf(blockActivity(BLOCK, commentCount = 3)))
        model.onAction(PassageSocialAction.Send)

        assertEquals(3L, model.uiState.value.activity[BLOCK]?.commentCount)

        val keys = passageCommentApi.submissionKeys
        assertEquals(3, keys.size)
        assertNotEquals(keys[0], keys[1])
        assertEquals(requireNotNull(keys[1]), keys[2])
    }

    @Test
    fun aFailedSendKeepsTheDraftAndShowsTheError() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.onAction(PassageSocialAction.ChangeDraft("Superbe"))
        failure = IOException()

        viewModel.onAction(PassageSocialAction.Send)

        val state = viewModel.uiState.value
        assertEquals("Superbe", state.draft)
        assertEquals(false, state.isSending)
        assertEquals(OFFLINE_MESSAGE, state.error)
    }

    @Test
    fun deletingAPassageRootKeepsItsSpoilerMarkAndUndoRestoresTheRoot() = runTest {
        activity = chapterActivity(blocks = listOf(blockActivity(BLOCK, commentCount = 2)))

        val reply = comment(2)
        val root = comment(1, replies = listOf(reply)).copy(mine = true, spoiler = true, pseudo = "Ada")
        thread = listOf(root)

        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))

        viewModel.onAction(PassageSocialAction.Delete(root))

        val preview = viewModel.uiState.value.withPendingRemovals()
        val marker = preview.thread.single()
        assertEquals(true, marker.deleted)
        assertEquals(false, marker.mine)
        assertEquals(0L, marker.userId)
        assertNull(marker.pseudo)
        assertEquals("", marker.body)
        assertEquals(true, marker.spoiler)
        assertEquals(listOf(reply), marker.replies)
        assertEquals(1L, preview.threadCommentCount)

        viewModel.onAction(PassageSocialAction.FinishRemoval(preview.removals.single().notice.id, undo = true))
        assertEquals(listOf(root), viewModel.uiState.value.thread)
        assertEquals(2L, viewModel.uiState.value.threadCommentCount)
        assertEquals(emptyList<Long>(), deleted)

        viewModel.onAction(PassageSocialAction.Delete(root))
        thread = listOf(marker)
        viewModel.onAction(PassageSocialAction.FinishRemoval(viewModel.uiState.value.removals.single().notice.id,
            undo = false))

        assertEquals(listOf(1L), deleted)
        assertEquals(preview.thread, viewModel.uiState.value.thread)
        assertEquals(1L, viewModel.uiState.value.threadCommentCount)

        val empty = viewModel.uiState.value.withDeleted(BLOCK, reply.id)
        assertEquals(emptyList<PassageCommentResponse>(), empty.thread)
        assertEquals(0L, empty.threadCommentCount)
    }

    @Test
    fun aFailedPassageDeletionRestoresBothTheCommentAndItsCount() = runTest {
        activity = chapterActivity(blocks = listOf(blockActivity(BLOCK, commentCount = 2)))

        val root = comment(1, replies = listOf(comment(2)))
        thread = listOf(root)

        val model = viewModel()
        model.onAction(PassageSocialAction.OpenThread(BLOCK))
        model.onAction(PassageSocialAction.Delete(root))

        failure = IOException()

        val notice = model.uiState.value.removals.single().notice
        model.onAction(PassageSocialAction.FinishRemoval(notice.id, undo = false))

        val restored = model.uiState.value.withPendingRemovals()
        assertEquals(listOf(root), restored.thread)
        assertEquals(2L, restored.threadCommentCount)
        assertEquals(OFFLINE_MESSAGE, restored.error)
    }

    @Test
    fun replyingBelowADeletedPassageRootAddressesTheSurvivingReply() = runTest {
        val reply = commentBy(12, userId = 11, pseudo = "Bob")
        thread = listOf(comment(10, replies = listOf(reply)).tombstone())

        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))

        viewModel.onAction(PassageSocialAction.StartReply(reply))
        viewModel.onAction(PassageSocialAction.ChangeDraft("@Bob oui"))
        viewModel.onAction(PassageSocialAction.Send)

        assertEquals(12L, posted.single().parentId)

        val root = viewModel.uiState.value.thread.single()
        assertEquals(true, root.deleted)
        assertEquals(listOf(12L, 1L), root.replies.map { it.id })
    }

    @Test
    fun closingTheThreadDropsItsCommentsAndKeepsItsDraftForTheNextOpening() = runTest {
        thread = listOf(comment(1))

        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.onAction(PassageSocialAction.ChangeDraft("Brouillon"))

        viewModel.onAction(PassageSocialAction.CloseThread)

        val state = viewModel.uiState.value
        assertNull(state.threadBlock)
        assertEquals(emptyList<PassageCommentResponse>(), state.thread)
        assertEquals("Brouillon", state.draft)

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))

        assertEquals("Brouillon", viewModel.uiState.value.draft)
    }

    @Test
    fun reactionsAndVotesOnACommentApplyTheServerAnswer() = runTest {
        thread = listOf(comment(1, replies = listOf(comment(2))))

        val tallies = listOf(emojiTally(FIRE, 2))
        commentReactions = CommentReactionsResponse(2, reactions = tallies, myReactions = listOf(FIRE))
        votes = CommentVotesResponse(commentId = 1, dislikes = 0, likes = 5, myVote = 1)

        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))

        viewModel.onAction(PassageSocialAction.ReactToComment(2, FIRE))
        viewModel.onAction(PassageSocialAction.VoteComment(1, 1))

        val reply = comment(2).copy(reactions = tallies, myReactions = listOf(FIRE))
        val expected = listOf(comment(1, replies = listOf(reply)).copy(likes = 5, myVote = 1))
        assertEquals(expected, viewModel.uiState.value.thread)
    }

    @Test
    fun aSentCommentDropsTheMentionSearchStillWaiting() = runTest {
        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))

        viewModel.onAction(PassageSocialAction.ChangeDraft("Merci @Bo"))
        viewModel.onAction(PassageSocialAction.Send)
        advanceTimeBy(MENTION_SEARCH_PAUSE_MILLIS * 2)

        assertEquals(emptyList<String>(), searches)
        assertEquals(MentionSuggestionsUiState.Closed, viewModel.uiState.value.mentions)
    }
}
