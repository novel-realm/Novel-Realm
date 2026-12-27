package com.novelrealm.mobile.feature.reader.comment.composer

import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.comments.draft.CommentDraft
import com.novelrealm.mobile.core.data.comments.draft.NEW_COMMENT
import com.novelrealm.mobile.core.data.comments.draft.commentDrafts
import com.novelrealm.mobile.core.data.comments.draft.slot
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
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
import com.novelrealm.mobile.core.ui.comment.discussion.ComposerTarget
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.ui.comment.thread.toThreadComment
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsViewModel
import com.novelrealm.mobile.feature.reader.comment.discussion.dispatch
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHAPTER_ID = 7L
private val MyRoot = chapterComment(id = 1, body = "Original").copy(userId = 10, mine = true)
private val Reply = chapterComment(id = 21, body = "Reply").copy(userId = 30, pseudo = "Carole")
private val AnsweredRoot = chapterComment(id = 2, body = "Root").copy(replies = listOf(Reply))
private val ReplyToCarole = DiscussionAction.StartReply(rootId = 2, toUserId = 30, toPseudo = "Carole",
    mention = true, toCommentId = Reply.id)

@OptIn(ExperimentalCoroutinesApi::class)
class CommentDraftRecoveryTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val createRequests = mutableListOf<CreateChapterCommentRequest>()
    private var failure: IOException? = null

    private val commentApi = FakeChapterCommentApi().apply {
        onList = { _, _ -> chapterCommentPage(listOf(AnsweredRoot, MyRoot)) }
        onCreate = { request ->
            failure?.let { throw it }
            createRequests += request
            chapterComment(id = 100, body = request.body).copy(mine = true)
        }
    }

    private fun composer() = DiscussionComposerStore(userRepository(), GifRepository(FakeGifApi()),
        CoroutineScope(mainDispatcherRule.dispatcher), signedInGifFavorites())

    private fun updates() = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

    private fun chapter(drafts: DraftFolder? = null) = ChapterCommentsViewModel(CHAPTER_ID,
        CommentRepository(commentApi, FakeChapterCommentFeedbackApi()), updates(), composer(), drafts)

    @Test
    fun aLostAcknowledgementKeepsTheSameSubmissionAfterRestart() = runTest {
        val before = chapter(LocalDraftStore(backgroundScope, { folder.root }) { 10L }.open())
        before.dispatch(DiscussionAction.StartNewThread)
        before.dispatch(DiscussionAction.ChangeDraft("My comment"))
        failure = IOException()
        before.dispatch(DiscussionAction.Send)
        runCurrent()

        val after = chapter(LocalDraftStore(backgroundScope, { folder.root }) { 10L }.open())
        after.dispatch(DiscussionAction.StartNewThread)
        runCurrent()
        failure = null
        after.dispatch(DiscussionAction.Send)
        runCurrent()

        assertEquals(2, commentApi.submissionKeys.size)
        assertEquals(requireNotNull(commentApi.submissionKeys.first()), commentApi.submissionKeys.last())
        assertEquals("My comment", createRequests.single().body)
    }

    @Test
    fun anEditSendsOnlyTheSelectedMentionsStillInItsText() = runTest {

        var received: List<Long>? = null
        commentApi.onUpdate = { _, request ->
            received = request.mentionedUserIds
            MyRoot.copy(body = request.body, edited = true)
        }

        val model = chapter()

        model.dispatch(DiscussionAction.StartEdit(MyRoot.toThreadComment(), null))
        model.dispatch(DiscussionAction.ChangeDraft("@"))
        model.dispatch(DiscussionAction.PickMention(mentionSuggestion(20, "Bob")))
        model.dispatch(DiscussionAction.ChangeDraft("Thanks @"))
        model.dispatch(DiscussionAction.PickMention(mentionSuggestion(30, "Carole")))
        model.dispatch(DiscussionAction.Send)

        assertEquals(listOf(30L), received)
    }

    @Test
    fun anEditClosedByMistakeComesBackUnlessItChangedNothing() = runTest {
        val model = chapter(LocalDraftStore(backgroundScope, { folder.root }) { 10L }.open())

        for ((written, kept) in listOf("Original, longer" to "Original, longer", "Original" to "Original")) {
            model.dispatch(DiscussionAction.StartEdit(MyRoot.toThreadComment(), null))
            model.dispatch(DiscussionAction.ChangeDraft(written))
            model.dispatch(DiscussionAction.CloseComposer)
            model.dispatch(DiscussionAction.StartEdit(MyRoot.toThreadComment(), null))
            runCurrent()

            assertEquals(kept, model.uiState.value.draft)
        }

        assertEquals(emptyList<String>(), folder.root.resolve("10").list()?.toList())
    }

    @Test
    fun anEditGivenUpWithAnnulerDoesNotComeBackAndAReplyDoes() = runTest {
        val model = chapter(LocalDraftStore(backgroundScope, { folder.root }) { 10L }.open())

        for ((open, kept) in listOf(DiscussionAction.StartEdit(MyRoot.toThreadComment(), null) to "Original",
            ReplyToCarole to "Written")) {
            model.dispatch(open)
            model.dispatch(DiscussionAction.ChangeDraft("Written"))
            model.dispatch(DiscussionAction.CancelComposer)
            assertFalse(model.uiState.value.composerOpen)

            model.dispatch(open)
            runCurrent()
            assertEquals(kept, model.uiState.value.draft)
        }
    }

    @Test
    fun aReopenedReplyRestoresOnlyItsOwnTextAndMentionsUntilSent() = runTest {

        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val before = chapter(drafts.open())
        before.dispatch(ReplyToCarole)
        before.dispatch(DiscussionAction.ChangeDraft("@Carole thanks"))
        runCurrent()

        val after = chapter(drafts.open())
        after.dispatch(DiscussionAction.StartNewThread)
        runCurrent()
        assertEquals("", after.uiState.value.draft)
        after.dispatch(ReplyToCarole)
        runCurrent()
        assertEquals("@Carole thanks", after.uiState.value.draft)
        after.dispatch(DiscussionAction.Send)
        runCurrent()
        assertEquals(listOf(30L), createRequests.single().mentionedUserIds)

        val sent = chapter(drafts.open())
        sent.dispatch(ReplyToCarole)
        runCurrent()
        assertEquals("@Carole ", sent.uiState.value.draft)
    }

    @Test
    fun aCommentLeftUnsentIsInTheFieldAsTheChapterOpensForItsAccountOnly() = runTest {
        var account = 10L
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { account }
        val before = chapter(drafts.open())
        before.dispatch(DiscussionAction.StartNewThread)
        before.dispatch(DiscussionAction.ChangeDraft("My comment"))
        runCurrent()

        val after = chapter(drafts.open())
        runCurrent()
        assertEquals("My comment", after.uiState.value.draft)
        assertEquals(ComposerTarget.NewThread, after.uiState.value.target)
        assertFalse(after.uiState.value.composerOpen)

        account = 11L

        val other = chapter(drafts.open())
        runCurrent()
        assertEquals("", other.uiState.value.draft)
    }

    @Test
    fun aReplyLeftUnsentIsInTheFieldWithThePersonItAnswersUntilTheCross() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val before = chapter(drafts.open())
        before.dispatch(DiscussionAction.StartNewThread)
        before.dispatch(DiscussionAction.ChangeDraft("For everyone"))
        before.dispatch(ReplyToCarole)
        before.dispatch(DiscussionAction.ChangeDraft("@Carole thanks"))
        runCurrent()

        val after = chapter(drafts.open())
        runCurrent()
        assertEquals("@Carole thanks", after.uiState.value.draft)
        assertEquals(ComposerTarget.Reply(2, "Carole", Reply.id), after.uiState.value.target)

        after.dispatch(ReplyToCarole)
        after.dispatch(DiscussionAction.CancelComposer)
        runCurrent()
        assertEquals("For everyone", after.uiState.value.draft)
        assertEquals(ComposerTarget.NewThread, after.uiState.value.target)
        after.dispatch(ReplyToCarole)
        runCurrent()
        assertEquals("@Carole thanks", after.uiState.value.draft)
    }

    @Test
    fun aCommentSentOrErasedStaysAwayFromTheField() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }

        for (end in listOf(DiscussionAction.Send, DiscussionAction.ChangeDraft(""))) {
            val before = chapter(drafts.open())
            before.dispatch(ReplyToCarole)
            before.dispatch(DiscussionAction.ChangeDraft("@Carole thanks"))
            before.dispatch(end)
            runCurrent()

            val after = chapter(drafts.open())
            runCurrent()
            assertEquals("", after.uiState.value.draft)
            assertEquals(ComposerTarget.NewThread, after.uiState.value.target)
        }
    }

    @Test
    fun aReplyWhoseCommentIsOnAPageNotReadYetIsNotSaidDeleted() = runTest {
        var pages = 2
        commentApi.onList = { _, page -> chapterCommentPage(listOf(MyRoot), page = page, totalPages = pages) }

        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val before = chapter(drafts.open())
        before.dispatch(ReplyToCarole)
        before.dispatch(DiscussionAction.ChangeDraft("@Carole thanks"))
        runCurrent()

        for ((read, deleted) in listOf(2 to false, 1 to true)) {
            pages = read

            val after = chapter(drafts.open())
            runCurrent()
            assertEquals(deleted, after.uiState.value.targetDeleted)
            assertEquals(!deleted, after.uiState.value.canSend)
        }
    }

    @Test
    fun aScreenShownAgainDropsTheCommentAnotherOneSentAndFollowsTheOneItWentOnWith() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val (covered, front) = chapter(drafts.open()) to chapter(drafts.open())
        val shown = launch { covered.uiState.collect {} }
        runCurrent()
        covered.dispatch(ReplyToCarole)
        covered.dispatch(DiscussionAction.ChangeDraft("@Carole thanks"))
        shown.cancel()
        runCurrent()
        front.dispatch(ReplyToCarole)
        runCurrent()

        for (longer in listOf("Longer", null)) {
            front.dispatch(longer?.let { DiscussionAction.ChangeDraft(it) } ?: DiscussionAction.Send)
            runCurrent()

            val again = launch { covered.uiState.collect {} }
            runCurrent()
            assertEquals(longer.orEmpty(), covered.uiState.value.draft)
            assertEquals(longer != null, covered.uiState.value.composerOpen)
            again.cancel()
            runCurrent()
        }
    }

    @Test
    fun aScreenShownAgainTakesTheGifAnotherOneChangedAndKeepsTheCaret() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val (covered, front) = chapter(drafts.open()) to chapter(drafts.open())
        val shown = launch { covered.uiState.collect {} }
        runCurrent()
        covered.dispatch(ReplyToCarole)
        covered.dispatch(DiscussionAction.ChangeDraft("@Carole thanks", caret = 3))
        runCurrent()
        shown.cancel()
        runCurrent()
        front.dispatch(ReplyToCarole)
        runCurrent()

        for (change in listOf(DiscussionAction.AttachGif(gif("cat")), DiscussionAction.AttachGif(gif("dog")),
            DiscussionAction.RemoveGif)) {
            front.dispatch(change)
            runCurrent()

            val again = launch { covered.uiState.collect {} }
            runCurrent()
            assertEquals(front.uiState.value.attachedGif, covered.uiState.value.attachedGif)
            assertEquals("@Carole thanks" to 3, covered.uiState.value.run { draft to caret })
            again.cancel()
            runCurrent()
        }
    }

    @Test
    fun aReplySavedWithoutItsPersonNeverComesBackAsANewComment() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val saved = commentDrafts(drafts.open(), "chapter-$CHAPTER_ID", backgroundScope,
            CreateChapterCommentRequest.serializer())
        val slot = ComposerTarget.Reply(2, "Carole", Reply.id).slot
        saved.keep(slot, CommentDraft("@Carole thanks", emptyMap(), null))
        saved.lastWritten.set(NEW_COMMENT, slot)

        val untouched = chapter(drafts.open())
        runCurrent()
        assertEquals("" to ComposerTarget.NewThread, untouched.uiState.value.run { draft to target })
        untouched.dispatch(ReplyToCarole)
        runCurrent()

        val after = chapter(drafts.open())
        runCurrent()
        assertEquals("@Carole thanks" to ComposerTarget.Reply(2, "Carole", Reply.id),
            after.uiState.value.run { draft to target })
    }

    @Test
    fun aCommentTheServerTakesAfterTheChapterOpenedAgainLeavesTheField() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val taken = CompletableDeferred<Unit>()
        commentApi.onCreate = { request -> taken.await().let { chapterComment(id = 100, body = request.body) } }

        val before = chapter(drafts.open())
        before.dispatch(ReplyToCarole)
        before.dispatch(DiscussionAction.ChangeDraft("@Carole thanks"))
        before.dispatch(DiscussionAction.Send)
        runCurrent()

        val back = chapter(drafts.open())
        runCurrent()
        assertEquals("@Carole thanks", back.uiState.value.draft)

        taken.complete(Unit)
        runCurrent()
        assertEquals("" to ComposerTarget.NewThread, back.uiState.value.run { draft to target })
    }
}
