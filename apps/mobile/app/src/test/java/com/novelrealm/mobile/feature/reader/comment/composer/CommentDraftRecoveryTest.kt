package com.novelrealm.mobile.feature.reader.comment.composer

import com.novelrealm.client.model.CreateChapterCommentRequest
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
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
import com.novelrealm.mobile.core.data.discussion.mentionSuggestion
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsAction
import com.novelrealm.mobile.feature.reader.comment.discussion.ChapterCommentsViewModel
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialViewModel
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHAPTER_ID = 7L
private const val BLOCK = 3
private val MyRoot = chapterComment(id = 1, body = "Original").copy(userId = 10, mine = true)
private val Reply = chapterComment(id = 21, body = "Reply").copy(userId = 30, pseudo = "Carole")
private val AnsweredRoot = chapterComment(id = 2, body = "Root").copy(replies = listOf(Reply))
private val ReplyToCarole = ChapterCommentsAction.StartReply(rootId = 2, toUserId = 30, toPseudo = "Carole",
    mention = true, toCommentId = Reply.id)

@OptIn(ExperimentalCoroutinesApi::class)
class CommentDraftRecoveryTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private var thread = emptyList<PassageCommentResponse>()
    private val posted = mutableListOf<CreatePassageCommentRequest>()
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

    private val passageApi = FakePassageCommentApi().apply {
        onThread = { thread }
        onComment = { request ->
            posted += request
            passageComment(id = 100, body = request.body.orEmpty())
        }
    }

    private fun composer() = DiscussionComposerStore(userRepository(), GifRepository(FakeGifApi()),
        CoroutineScope(mainDispatcherRule.dispatcher), signedInGifFavorites())

    private fun updates() = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

    private fun chapter(drafts: DraftFolder? = null) = ChapterCommentsViewModel(CHAPTER_ID,
        CommentRepository(commentApi, FakeChapterCommentFeedbackApi()), updates(), composer(), drafts)

    private fun passage(drafts: DraftFolder?) = PassageSocialViewModel(CHAPTER_ID,
        PassageRepository(FakePassageActivityApi(), passageApi), updates(), composer(),
        AnchorRepository(FakeAnnotationAnchorApi()), drafts)

    @Test
    fun aLostAcknowledgementKeepsTheSameSubmissionAfterRestart() = runTest {
        val before = chapter(LocalDraftStore(backgroundScope, { folder.root }) { 10L }.open())
        before.onAction(ChapterCommentsAction.StartNewThread)
        before.onAction(ChapterCommentsAction.ChangeDraft("My comment"))
        failure = IOException()
        before.onAction(ChapterCommentsAction.Send)
        runCurrent()

        val after = chapter(LocalDraftStore(backgroundScope, { folder.root }) { 10L }.open())
        after.onAction(ChapterCommentsAction.StartNewThread)
        runCurrent()
        failure = null
        after.onAction(ChapterCommentsAction.Send)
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

        model.onAction(ChapterCommentsAction.StartEdit(MyRoot, null))
        model.onAction(ChapterCommentsAction.ChangeDraft("@"))
        model.onAction(ChapterCommentsAction.PickMention(mentionSuggestion(20, "Bob")))
        model.onAction(ChapterCommentsAction.ChangeDraft("Thanks @"))
        model.onAction(ChapterCommentsAction.PickMention(mentionSuggestion(30, "Carole")))
        model.onAction(ChapterCommentsAction.Send)

        assertEquals(listOf(30L), received)
    }

    @Test
    fun anEditClosedByMistakeComesBackUnlessItChangedNothing() = runTest {
        val model = chapter(LocalDraftStore(backgroundScope, { folder.root }) { 10L }.open())

        for ((written, kept) in listOf("Original, longer" to "Original, longer", "Original" to "Original")) {
            model.onAction(ChapterCommentsAction.StartEdit(MyRoot, null))
            model.onAction(ChapterCommentsAction.ChangeDraft(written))
            model.onAction(ChapterCommentsAction.CloseComposer)
            model.onAction(ChapterCommentsAction.StartEdit(MyRoot, null))
            runCurrent()

            assertEquals(kept, model.uiState.value.draft)
        }

        assertEquals(emptyList<String>(), folder.root.resolve("10").list()?.toList())
    }

    @Test
    fun anEditGivenUpWithAnnulerDoesNotComeBackAndAReplyDoes() = runTest {
        val model = chapter(LocalDraftStore(backgroundScope, { folder.root }) { 10L }.open())

        for ((open, kept) in listOf(ChapterCommentsAction.StartEdit(MyRoot, null) to "Original",
            ReplyToCarole to "Written")) {
            model.onAction(open)
            model.onAction(ChapterCommentsAction.ChangeDraft("Written"))
            model.onAction(ChapterCommentsAction.CancelComposer)
            assertFalse(model.uiState.value.composerOpen)

            model.onAction(open)
            runCurrent()
            assertEquals(kept, model.uiState.value.draft)
        }
    }

    @Test
    fun aReopenedReplyRestoresOnlyItsOwnTextAndMentionsUntilSent() = runTest {

        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val before = chapter(drafts.open())
        before.onAction(ReplyToCarole)
        before.onAction(ChapterCommentsAction.ChangeDraft("@Carole thanks"))
        runCurrent()

        val after = chapter(drafts.open())
        after.onAction(ChapterCommentsAction.StartNewThread)
        runCurrent()
        assertEquals("", after.uiState.value.draft)
        after.onAction(ReplyToCarole)
        runCurrent()
        assertEquals("@Carole thanks", after.uiState.value.draft)
        after.onAction(ChapterCommentsAction.Send)
        runCurrent()
        assertEquals(listOf(30L), createRequests.single().mentionedUserIds)

        val sent = chapter(drafts.open())
        sent.onAction(ReplyToCarole)
        runCurrent()
        assertEquals("@Carole ", sent.uiState.value.draft)
    }

    @Test
    fun reopeningAfterTheParentWasRemovedNeverPostsAnAccidentalNewThread() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val parent = passageComment(id = 33L, body = "Original")
        thread = listOf(parent)

        val before = passage(drafts.open())
        before.onAction(PassageSocialAction.OpenThread(BLOCK))
        before.onAction(PassageSocialAction.StartReply(parent))
        before.onAction(PassageSocialAction.ChangeDraft("My reply"))
        runCurrent()

        thread = emptyList()

        val after = passage(drafts.open())
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        after.onAction(PassageSocialAction.Send)
        runCurrent()

        assertEquals("My reply", after.uiState.value.draft)
        assertEquals(true, after.uiState.value.replyTo?.deleted)
        assertEquals(0, posted.size)
    }

    @Test
    fun reopeningThePassageRestoresTheSpoilerAndResolvesTheReplyAgainstTheFreshThread() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val root = passageComment(id = 33L, body = "Original")
        thread = listOf(root)

        val before = passage(drafts.open())
        before.onAction(PassageSocialAction.OpenThread(BLOCK))
        before.onAction(PassageSocialAction.StartReply(root))
        before.onAction(PassageSocialAction.ChangeDraft("The ending"))
        before.onAction(PassageSocialAction.ToggleSpoiler)
        runCurrent()

        thread = listOf(root.copy(body = "Updated"))

        val after = passage(drafts.open())
        after.onAction(PassageSocialAction.OpenThread(BLOCK + 1))
        runCurrent()
        assertEquals("", after.uiState.value.draft)
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals("The ending", after.uiState.value.draft)
        assertEquals(true, after.uiState.value.spoiler)
        assertEquals("Updated", after.uiState.value.replyTo?.body)
        after.onAction(PassageSocialAction.Send)
        runCurrent()
        assertEquals(root.id, posted.single().parentId)

        val sent = passage(drafts.open())
        sent.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals("", sent.uiState.value.draft)
    }
}
