package com.novelrealm.mobile.feature.reader.comment.discussion

import app.cash.turbine.test
import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.CommentCountResponse
import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.FakeMentionApis
import com.novelrealm.mobile.core.data.account.MentionQuery
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.discussion.CommentRepository
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentApi
import com.novelrealm.mobile.core.data.discussion.FakeChapterCommentFeedbackApi
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.chapterComment
import com.novelrealm.mobile.core.data.discussion.chapterCommentPage
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.core.ui.mentionpicker.MENTION_SEARCH_DEBOUNCE_MILLIS
import com.novelrealm.mobile.core.ui.mentionpicker.MentionSuggestionsUiState
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import java.net.HttpURLConnection.HTTP_GONE
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

private const val CHAPTER_ID = 7L
private const val CREATED_ID = 100L
private val OFFLINE_MESSAGE = UiText.Resource(R.string.error_network_unreachable_message)

private val Reply = chapterComment(id = 21, body = "Réponse").copy(userId = 30, pseudo = "Carole")
private val MyRoot = chapterComment(id = 1, body = "Le mien").copy(userId = 10, pseudo = "Moi", mine = true)
private val AnsweredRoot =
    chapterComment(id = 2, body = "Racine").copy(userId = 20, pseudo = "Bob", replies = listOf(Reply))

private val ReplyToCarole = DiscussionAction.StartReply(rootId = 2, toUserId = 30,
    toPseudo = "Carole", mention = true, toCommentId = Reply.id)

@OptIn(ExperimentalCoroutinesApi::class)
class ChapterCommentsViewModelSendingTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var pages: List<List<ChapterCommentResponse>> = emptyList()
    private var count = 0L
    private var failure: Exception? = null
    private val createRequests = mutableListOf<CreateChapterCommentRequest>()
    private val updates = mutableListOf<Pair<Long, String>>()

    /** The comments of one chapter, held in memory, written and edited as the server does. */
    private val commentApi = FakeChapterCommentApi().apply {
        onList = { _, page ->
            chapterCommentPage(pages.getOrElse(page) { emptyList() }, page = page, totalPages = pages.size)
        }

        onCount = { CommentCountResponse(count) }
        onCreate = { body ->
            failure?.let { throw it }
            createRequests += body
            chapterComment(id = CREATED_ID + createRequests.size - 1, body = body.body).copy(
                mine = true, spoiler = body.spoiler == true)
        }

        onUpdate = { commentId, body ->
            failure?.let { throw it }
            updates += commentId to body.body
            chapterComment(id = commentId, body = body.body).copy(edited = true, mine = true)
        }
    }

    private val mentionApis = FakeMentionApis().apply { onSuggest = { listOf(mentionSuggestion(30, "Carole")) } }

    @Test
    fun aSlowFailedReplyKeepsItsTargetDraftGifAndCaretForRetry() = runTest {
        pages = listOf(listOf(AnsweredRoot))

        val finish = CompletableDeferred<Unit>()
        commentApi.onCreate = { finish.await(); throw IOException() }

        val model = viewModel()
        model.dispatch(ReplyToCarole)
        model.dispatch(DiscussionAction.ChangeDraft("Merci @Carole", 6))

        val attachment = gif(id = "wave", url = "https://example.test/wave.gif")
        model.dispatch(DiscussionAction.AttachGif(attachment))
        model.dispatch(DiscussionAction.Send)
        assertEquals(true, model.uiState.value.isSending)
        model.dispatch(DiscussionAction.Send)
        finish.complete(Unit)
        runCurrent()

        val state = model.uiState.value
        assertFalse(state.isSending)
        assertTrue(state.composerOpen)
        assertEquals(ReplyToCarole.rootId, (state.target as ComposerTarget.Reply).rootId)
        assertEquals("Merci @Carole", state.draft)
        assertEquals(6, state.caret)
        assertEquals(attachment, state.attachedGif)
        assertEquals(OFFLINE_MESSAGE, state.sendError)
    }

    @Test
    fun aRetryKeepsItsKeyButAnotherMessageWithTheSameWordsGetsANewOne() = runTest {
        val model = viewModel()
        model.dispatch(DiscussionAction.StartNewThread)
        model.dispatch(DiscussionAction.ChangeDraft("Hello"))
        failure = IOException()
        model.dispatch(DiscussionAction.Send)
        failure = null
        model.dispatch(DiscussionAction.Send)
        model.dispatch(DiscussionAction.StartNewThread)
        model.dispatch(DiscussionAction.ChangeDraft("Hello"))
        model.dispatch(DiscussionAction.Send)

        val keys = commentApi.submissionKeys
        assertEquals(3, keys.size)
        assertEquals(requireNotNull(keys[0]), keys[1])
        assertNotEquals(keys[1], keys[2])
    }

    @Test
    fun aReplyKeepsItsKeyWhileAnotherDraftIsSent() = runTest {
        pages = listOf(listOf(AnsweredRoot))

        val model = viewModel()
        model.dispatch(ReplyToCarole)
        model.dispatch(DiscussionAction.ChangeDraft("Hello"))
        failure = IOException()
        model.dispatch(DiscussionAction.Send)
        failure = null
        model.dispatch(DiscussionAction.StartNewThread)
        model.dispatch(DiscussionAction.ChangeDraft("Another"))
        model.dispatch(DiscussionAction.Send)
        model.dispatch(ReplyToCarole)
        model.dispatch(DiscussionAction.Send)

        val keys = commentApi.submissionKeys
        assertEquals(3, keys.size)
        assertNotEquals(keys[0], keys[1])
        assertEquals(requireNotNull(keys[0]), keys[2])
    }

    @Test
    fun aDeletedMessageRequiresANewTapAndDoesNotReuseItsSpentKey() = runTest {
        val model = viewModel()
        model.dispatch(DiscussionAction.StartNewThread)
        model.dispatch(DiscussionAction.ChangeDraft("Hello"))
        failure = refusal(HTTP_GONE, "RESOURCE_GONE")
        model.dispatch(DiscussionAction.Send)
        assertEquals("Hello", model.uiState.value.draft)
        assertEquals(1, commentApi.submissionKeys.size)

        failure = null
        model.dispatch(DiscussionAction.Send)

        val keys = commentApi.submissionKeys
        assertNotEquals(keys.first(), keys.last())
        assertEquals("", model.uiState.value.draft)
    }

    @Test
    fun aNewThreadGoesFirstAndClosesTheComposer() = runTest {
        pages = listOf(listOf(MyRoot))
        count = 1

        val viewModel = viewModel()

        viewModel.uiState.test {
            viewModel.dispatch(DiscussionAction.StartNewThread)
            viewModel.dispatch(DiscussionAction.ChangeDraft("  Bravo  "))
            viewModel.dispatch(DiscussionAction.Send)

            val state = expectMostRecentItem()
            val expected = CreateChapterCommentRequest(body = "Bravo", mentionedUserIds = emptyList())
            assertEquals(expected, createRequests.single())
            assertEquals(listOf(CREATED_ID, MyRoot.id), state.threads.map { it.id })
            assertEquals(2L, state.total)
            assertFalse(state.composerOpen)
            assertEquals("", state.draft)
        }
    }

    @Test
    fun replyingToAReplyMentionsItsAuthorUntilTheMentionIsErased() = runTest {
        pages = listOf(listOf(AnsweredRoot))

        val viewModel = viewModel()

        viewModel.uiState.test {
            viewModel.dispatch(ReplyToCarole)
            viewModel.dispatch(DiscussionAction.ChangeDraft("@Carole merci"))
            viewModel.dispatch(DiscussionAction.Send)
            viewModel.dispatch(ReplyToCarole)
            viewModel.dispatch(DiscussionAction.ChangeDraft("merci"))
            viewModel.dispatch(DiscussionAction.Send)

            val requests = createRequests
            assertEquals(listOf(30L), requests[0].mentionedUserIds)
            assertEquals(Reply.id, requests[0].parentId)
            assertEquals(emptyList<Long>(), requests[1].mentionedUserIds)
            assertEquals(3, expectMostRecentItem().threads.single().replies.size)
        }
    }

    @Test
    fun replyingBelowADeletedRootAddressesTheLiveReplyAndKeepsTheThread() = runTest {
        pages = listOf(listOf(AnsweredRoot.copy(deleted = true)))
        count = 1

        val model = viewModel()
        model.dispatch(ReplyToCarole)
        model.dispatch(DiscussionAction.ChangeDraft("Thanks"))
        model.dispatch(DiscussionAction.Send)

        val root = model.uiState.value.threads.single()
        assertEquals(Reply.id, createRequests.single().parentId)
        assertTrue(root.deleted)
        assertEquals(listOf(Reply.id, CREATED_ID), root.replies.map { it.id })
        assertEquals(2L, model.uiState.value.total)
    }

    @Test
    fun aChapterSpoilerCanBeKeptAndRemovedWhileEditing() = runTest {
        val marks = mutableListOf<Boolean?>()
        commentApi.onUpdate = { id, request ->
            marks += request.spoiler
            MyRoot.copy(id = id, body = request.body, spoiler = request.spoiler == true, edited = true)
        }

        val model = viewModel()
        model.dispatch(DiscussionAction.ChangeDraft("The reveal"))
        model.dispatch(DiscussionAction.ToggleSpoiler)
        model.dispatch(DiscussionAction.Send)
        assertEquals(true, createRequests.single().spoiler)

        val marked = model.uiState.value.threads.single()
        model.dispatch(DiscussionAction.StartEdit(marked, null))
        assertTrue(model.uiState.value.spoiler)
        model.dispatch(DiscussionAction.ChangeDraft("The ending"))
        model.dispatch(DiscussionAction.Send)

        model.dispatch(DiscussionAction.StartEdit(model.uiState.value.threads.single(), null))
        model.dispatch(DiscussionAction.ToggleSpoiler)
        model.dispatch(DiscussionAction.Send)
        assertEquals(listOf(true, false), marks)
        assertFalse(model.uiState.value.threads.single().spoiler)
    }

    @Test
    fun anEditReplacesTheMessageInItsThread() = runTest {
        val mine = Reply.copy(userId = 10, pseudo = "Moi", mine = true)
        pages = listOf(listOf(AnsweredRoot.copy(replies = listOf(mine))))

        val viewModel = viewModel()

        viewModel.uiState.test {
            viewModel.dispatch(DiscussionAction.StartEdit(mine.toThreadComment(), rootId = 2))
            viewModel.dispatch(DiscussionAction.ChangeDraft("Réponse corrigée"))
            viewModel.dispatch(DiscussionAction.Send)

            val state = expectMostRecentItem()
            assertEquals(listOf(21L to "Réponse corrigée"), updates)
            assertEquals("Réponse corrigée", state.threads.single().replies.single().body)
            assertFalse(state.composerOpen)
        }
    }

    @Test
    fun aFailedSendKeepsTheComposerOpenWithItsText() = runTest {
        val viewModel = viewModel()

        viewModel.uiState.test {
            viewModel.dispatch(DiscussionAction.StartNewThread)
            viewModel.dispatch(DiscussionAction.ChangeDraft("Bravo"))
            failure = IOException("offline")
            viewModel.dispatch(DiscussionAction.Send)

            val state = expectMostRecentItem()
            assertTrue(state.composerOpen)
            assertFalse(state.isSending)
            assertEquals("Bravo", state.draft)
            assertEquals(OFFLINE_MESSAGE, state.sendError)
        }
    }

    @Test
    fun aSentMessageDropsTheMentionSearchStillWaiting() = runTest {
        val viewModel = viewModel()
        viewModel.dispatch(DiscussionAction.StartNewThread)

        viewModel.dispatch(DiscussionAction.ChangeDraft("Merci @Car"))
        viewModel.dispatch(DiscussionAction.Send)
        advanceTimeBy(MENTION_SEARCH_DEBOUNCE_MILLIS * 2)

        assertEquals(emptyList<MentionQuery>(), mentionApis.queries)
        assertEquals(MentionSuggestionsUiState.Closed, viewModel.uiState.value.mentions)
    }

    @Test
    fun aPublishedMessageIsHighlightedUntilTheThreadHasShownIt() = runTest {
        val viewModel = viewModel()
        viewModel.dispatch(DiscussionAction.StartNewThread)
        viewModel.dispatch(DiscussionAction.ChangeDraft("Bravo"))

        viewModel.dispatch(DiscussionAction.Send)
        assertEquals(CREATED_ID, viewModel.uiState.value.highlightedCommentId)

        viewModel.dispatch(DiscussionAction.HighlightShown)
        assertEquals(null, viewModel.uiState.value.highlightedCommentId)
    }

    @Test
    fun aReplyClosedBeforeSendingKeepsItsMentionWhenResumed() = runTest {
        pages = listOf(listOf(AnsweredRoot))

        val viewModel = viewModel()
        viewModel.dispatch(ReplyToCarole)
        viewModel.dispatch(DiscussionAction.ChangeDraft("@Carole merci"))
        viewModel.dispatch(DiscussionAction.CloseComposer)

        viewModel.dispatch(ReplyToCarole)
        assertEquals("@Carole merci", viewModel.uiState.value.draft)
        viewModel.dispatch(DiscussionAction.Send)

        assertEquals(listOf(30L), createRequests.single().mentionedUserIds)
    }

    private fun viewModel(): ChapterCommentsViewModel {
        val composer = DiscussionComposerStore(
            userRepository(mentionApis = mentionApis),
            GifRepository(FakeGifApi()),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

        return ChapterCommentsViewModel(CHAPTER_ID, CommentRepository(commentApi, FakeChapterCommentFeedbackApi()),
            updates, composer)
    }
}
