package com.novelrealm.mobile.feature.reader.passage.composer

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.comments.draft.CommentDraft
import com.novelrealm.mobile.core.data.comments.draft.commentDrafts
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.data.discussion.DiscussionComposerStore
import com.novelrealm.mobile.core.data.discussion.DiscussionUpdatesRepository
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.data.discussion.signedInGifFavorites
import com.novelrealm.mobile.core.data.live.chapterLiveRepository
import com.novelrealm.mobile.core.data.notification.notificationRepository
import com.novelrealm.mobile.core.data.passage.FakePassageActivityApi
import com.novelrealm.mobile.core.data.passage.FakePassageCommentApi
import com.novelrealm.mobile.core.data.passage.PassageRepository
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.replySnippet
import com.novelrealm.mobile.feature.reader.passage.social.PassageThreadStore
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialViewModel
import com.novelrealm.mobile.feature.reader.passage.social.dispatch
import com.novelrealm.mobile.feature.reader.passage.social.passageSlot
import com.novelrealm.mobile.feature.reader.passage.social.replyTo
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
private const val BLOCK = 3

/** The comments left unsent on the passages, found again by a reader opened after the app was closed. */
@OptIn(ExperimentalCoroutinesApi::class)
class PassageDraftStoreTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private var thread = emptyList<PassageCommentResponse>()
    private val posted = mutableListOf<CreatePassageCommentRequest>()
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

    private fun passage(drafts: DraftFolder?, saved: SavedStateHandle = SavedStateHandle()) =
        PassageSocialViewModel(CHAPTER_ID, PassageRepository(FakePassageActivityApi(), passageApi),
            updates(), composer(), AnchorRepository(FakeAnnotationAnchorApi()), PassageThreadStore(drafts, saved))

    @Test
    fun theReopenedParagraphRecoversTheReplyAndItsText() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val saved = SavedStateHandle()
        val paul = passageComment(id = 33L, body = "Paul")
        thread = listOf(paul)

        val before = passage(drafts.open(), saved)
        before.onAction(PassageSocialAction.OpenThread(BLOCK))
        before.replyTo(paul)
        before.dispatch(DiscussionAction.ChangeDraft("One more thing"))
        runCurrent()

        val after = passage(drafts.open(), saved)
        runCurrent()

        assertEquals(BLOCK, after.uiState.value.threadBlock)
        assertEquals(paul.id, after.uiState.value.discussion.reply?.toCommentId)
        assertEquals("One more thing", after.uiState.value.discussion.draft)
    }

    @Test
    fun eachPersonAnsweredOnAPassageKeepsTheirOwnTextAfterARestart() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val (paul, lea) = passageComment(id = 33L, body = "Paul") to passageComment(id = 34L, body = "Lea")
        thread = listOf(paul, lea)

        val before = passage(drafts.open())
        before.onAction(PassageSocialAction.OpenThread(BLOCK))
        before.replyTo(paul)
        before.dispatch(DiscussionAction.ChangeDraft("I do not agree"))
        before.replyTo(lea)
        runCurrent()
        assertEquals("", before.uiState.value.discussion.draft)
        before.dispatch(DiscussionAction.ChangeDraft("Well said"))
        runCurrent()

        val after = passage(drafts.open())
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals("Well said" to lea.id, after.uiState.value.discussion.run { draft to reply?.toCommentId })
        after.replyTo(paul)
        runCurrent()
        assertEquals("I do not agree" to paul.id, after.uiState.value.discussion.run { draft to reply?.toCommentId })
        after.dispatch(DiscussionAction.CancelComposer)
        runCurrent()
        assertEquals("" to null, after.uiState.value.discussion.run { draft to reply?.toCommentId })
        assertFalse(after.uiState.value.discussion.composerOpen)
    }

    @Test
    fun aThreadShownAgainDropsTheReplyAnotherScreenSentAndFollowsTheOneItWentOnWith() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val parent = passageComment(id = 33L, body = "Original")
        thread = listOf(parent)

        val (covered, front) = passage(drafts.open()) to passage(drafts.open())
        val shown = launch { covered.uiState.collect {} }
        runCurrent()
        covered.onAction(PassageSocialAction.OpenThread(BLOCK))
        covered.replyTo(parent)
        covered.dispatch(DiscussionAction.ChangeDraft("My reply"))
        shown.cancel()
        runCurrent()
        front.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()

        for (longer in listOf("Longer", null)) {
            front.dispatch(longer?.let { DiscussionAction.ChangeDraft(it) } ?: DiscussionAction.Send)
            runCurrent()

            val again = launch { covered.uiState.collect {} }
            runCurrent()
            assertEquals(longer.orEmpty(), covered.uiState.value.discussion.draft)
            again.cancel()
            runCurrent()
        }
    }

    @Test
    fun aThreadShownAgainTakesTheSpoilerMarkAndTheGifAnotherScreenChangedAndKeepsTheCaret() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val (covered, front) = passage(drafts.open()) to passage(drafts.open())
        val shown = launch { covered.uiState.collect {} }
        covered.onAction(PassageSocialAction.OpenThread(BLOCK))
        covered.dispatch(DiscussionAction.ChangeDraft("The ending", caret = 3))
        runCurrent()
        shown.cancel()
        runCurrent()
        front.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()

        for ((change, marked) in listOf(DiscussionAction.ToggleSpoiler to (true to null),
            DiscussionAction.AttachGif(gif("cat")) to (true to "cat"),
            DiscussionAction.RemoveGif to (true to null),
            DiscussionAction.ToggleSpoiler to (false to null))) {
            front.dispatch(change)
            runCurrent()

            val again = launch { covered.uiState.collect {} }
            runCurrent()
            assertEquals(marked, covered.uiState.value.discussion.run { spoiler to attachedGif?.id })
            assertEquals("The ending" to 3, covered.uiState.value.discussion.run { draft to caret })
            again.cancel()
            runCurrent()
        }
    }

    @Test
    fun aReplyOfTheVersionWithOneDraftAPassageMovesUnderTheCommentItAnswers() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val (paul, lea) = passageComment(id = 33L, body = "Paul") to passageComment(id = 34L, body = "Lea")
        thread = listOf(paul, lea)
        commentDrafts(drafts.open(), "chapter-$CHAPTER_ID", backgroundScope, CreatePassageCommentRequest.serializer())
            .keep(passageSlot(BLOCK, hash = null), CommentDraft("I do not agree", emptyMap(), null, reply = paul))

        repeat(2) {
            val model = passage(drafts.open())
            model.onAction(PassageSocialAction.OpenThread(BLOCK))
            runCurrent()
            assertEquals("I do not agree" to paul.id,
                model.uiState.value.discussion.run { draft to reply?.toCommentId })

            model.replyTo(lea)
            model.dispatch(DiscussionAction.CancelComposer)
            runCurrent()
            assertEquals("" to null, model.uiState.value.discussion.run { draft to reply?.toCommentId })
            model.replyTo(paul)
            runCurrent()
        }
    }

    @Test
    fun reopeningAfterTheParentWasRemovedNeverPostsAnAccidentalNewThread() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val parent = passageComment(id = 33L, body = "Original")
        thread = listOf(parent)

        val before = passage(drafts.open())
        before.onAction(PassageSocialAction.OpenThread(BLOCK))
        before.replyTo(parent)
        before.dispatch(DiscussionAction.ChangeDraft("My reply"))
        runCurrent()

        thread = emptyList()

        val after = passage(drafts.open())
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        after.dispatch(DiscussionAction.Send)
        runCurrent()

        assertEquals("My reply", after.uiState.value.discussion.draft)
        assertEquals(true, after.uiState.value.discussion.targetDeleted)
        assertEquals(0, posted.size)
    }

    @Test
    fun reopeningThePassageRestoresTheSpoilerAndResolvesTheReplyAgainstTheFreshThread() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val root = passageComment(id = 33L, body = "Original")
        thread = listOf(root)

        val before = passage(drafts.open())
        before.onAction(PassageSocialAction.OpenThread(BLOCK))
        before.replyTo(root)
        before.dispatch(DiscussionAction.ChangeDraft("The ending"))
        before.dispatch(DiscussionAction.ToggleSpoiler)
        runCurrent()

        thread = listOf(root.copy(body = "Updated"))

        val after = passage(drafts.open())
        after.onAction(PassageSocialAction.OpenThread(BLOCK + 1))
        runCurrent()
        assertEquals("", after.uiState.value.discussion.draft)
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals("The ending", after.uiState.value.discussion.draft)
        assertEquals(true, after.uiState.value.discussion.spoiler)
        assertEquals(UiText.Raw("Updated"), after.uiState.value.discussion.replySnippet())
        after.dispatch(DiscussionAction.Send)
        runCurrent()
        assertEquals(root.id, posted.single().parentId)

        val sent = passage(drafts.open())
        sent.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals("", sent.uiState.value.discussion.draft)
    }

    @Test
    fun aCommentTheServerTakesAfterTheReaderCameBackLeavesTheFieldButNotWhatWasWrittenSince() = runTest {
        val sent = passageApi.onComment

        for (since in listOf("My comment, and more", null)) {
            val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
            val taken = CompletableDeferred<Unit>()
            passageApi.onComment = { request -> taken.await().let { sent(request) } }

            val before = passage(drafts.open())
            before.onAction(PassageSocialAction.OpenThread(BLOCK))
            before.dispatch(DiscussionAction.ChangeDraft("My comment"))
            before.dispatch(DiscussionAction.Send)
            runCurrent()

            val back = passage(drafts.open())
            val shown = launch { back.uiState.collect {} }
            back.onAction(PassageSocialAction.OpenThread(BLOCK))
            runCurrent()
            assertEquals("My comment", back.uiState.value.discussion.draft)

            since?.let { back.dispatch(DiscussionAction.ChangeDraft(it)) }
            taken.complete(Unit)
            runCurrent()
            assertEquals(since.orEmpty(), back.uiState.value.discussion.draft)

            shown.cancel()
            runCurrent()

            val shownAgain = launch { back.uiState.collect {} }
            runCurrent()
            shownAgain.cancel()
            assertEquals(since.orEmpty(), back.uiState.value.discussion.draft)
        }
    }

    @Test
    fun aReplyWhoseThreadCannotBeReadSaysWhomItAnswersAndNotThatTheCommentIsGone() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val parent = passageComment(id = 33L, body = "Original").copy(pseudo = "Lea")
        thread = listOf(parent)

        val before = passage(drafts.open())
        before.onAction(PassageSocialAction.OpenThread(BLOCK))
        before.replyTo(parent)
        before.dispatch(DiscussionAction.ChangeDraft("My reply"))
        runCurrent()

        passageApi.onThread = { throw IOException() }

        val after = passage(drafts.open())
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals("Lea" to false, after.uiState.value.discussion.run { replyName to targetDeleted })

        passageApi.onThread = { emptyList() }
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals(null to true, after.uiState.value.discussion.run { replyName to targetDeleted })
        assertFalse(after.uiState.value.discussion.canSend)
    }
}
