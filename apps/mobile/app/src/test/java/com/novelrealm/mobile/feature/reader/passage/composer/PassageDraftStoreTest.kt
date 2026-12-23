package com.novelrealm.mobile.feature.reader.passage.composer

import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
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
import com.novelrealm.mobile.feature.reader.comment.composer.CommentDraft
import com.novelrealm.mobile.feature.reader.comment.composer.commentDrafts
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialViewModel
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

    private fun passage(drafts: DraftFolder?) = PassageSocialViewModel(CHAPTER_ID,
        PassageRepository(FakePassageActivityApi(), passageApi), updates(), composer(),
        AnchorRepository(FakeAnnotationAnchorApi()), drafts)

    @Test
    fun eachPersonAnsweredOnAPassageKeepsTheirOwnTextAfterARestart() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val (paul, lea) = passageComment(id = 33L, body = "Paul") to passageComment(id = 34L, body = "Lea")
        thread = listOf(paul, lea)

        val before = passage(drafts.open())
        before.onAction(PassageSocialAction.OpenThread(BLOCK))
        before.onAction(PassageSocialAction.StartReply(paul))
        before.onAction(PassageSocialAction.ChangeDraft("I do not agree"))
        before.onAction(PassageSocialAction.StartReply(lea))
        runCurrent()
        assertEquals("", before.uiState.value.draft)
        before.onAction(PassageSocialAction.ChangeDraft("Well said"))
        runCurrent()

        val after = passage(drafts.open())
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals("Well said" to lea.id, after.uiState.value.run { draft to replyTo?.id })
        after.onAction(PassageSocialAction.StartReply(paul))
        runCurrent()
        assertEquals("I do not agree" to paul.id, after.uiState.value.run { draft to replyTo?.id })
        after.onAction(PassageSocialAction.CancelReply)
        runCurrent()
        assertEquals("" to null, after.uiState.value.run { draft to replyTo?.id })
        assertFalse(after.uiState.value.editing)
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
        covered.onAction(PassageSocialAction.StartReply(parent))
        covered.onAction(PassageSocialAction.ChangeDraft("My reply"))
        shown.cancel()
        runCurrent()
        front.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()

        for (longer in listOf("Longer", null)) {
            front.onAction(longer?.let { PassageSocialAction.ChangeDraft(it) } ?: PassageSocialAction.Send)
            runCurrent()

            val again = launch { covered.uiState.collect {} }
            runCurrent()
            assertEquals(longer.orEmpty(), covered.uiState.value.draft)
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
        covered.onAction(PassageSocialAction.ChangeDraft("The ending", caret = 3))
        runCurrent()
        shown.cancel()
        runCurrent()
        front.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()

        for ((change, marked) in listOf(PassageSocialAction.ToggleSpoiler to (true to null),
            PassageSocialAction.AttachGif(gif("cat")) to (true to "cat"),
            PassageSocialAction.RemoveGif to (true to null),
            PassageSocialAction.ToggleSpoiler to (false to null))) {
            front.onAction(change)
            runCurrent()

            val again = launch { covered.uiState.collect {} }
            runCurrent()
            assertEquals(marked, covered.uiState.value.run { spoiler to attachedGif?.id })
            assertEquals("The ending" to 3, covered.uiState.value.run { draft to caret })
            again.cancel()
            runCurrent()
        }
    }

    @Test
    fun aReplyOfTheVersionWithOneDraftAPassageMovesUnderTheCommentItAnswers() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val (paul, lea) = passageComment(id = 33L, body = "Paul") to passageComment(id = 34L, body = "Lea")
        thread = listOf(paul, lea)
        commentDrafts(drafts.open(), CHAPTER_ID, backgroundScope, CreatePassageCommentRequest.serializer())
            .keep(passageSlot(BLOCK, hash = null), CommentDraft("I do not agree", emptyMap(), null, reply = paul))

        repeat(2) {
            val model = passage(drafts.open())
            model.onAction(PassageSocialAction.OpenThread(BLOCK))
            runCurrent()
            assertEquals("I do not agree" to paul.id, model.uiState.value.run { draft to replyTo?.id })

            model.onAction(PassageSocialAction.StartReply(lea))
            model.onAction(PassageSocialAction.CancelReply)
            runCurrent()
            assertEquals("" to null, model.uiState.value.run { draft to replyTo?.id })
            model.onAction(PassageSocialAction.StartReply(paul))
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

    @Test
    fun aCommentTheServerTakesAfterTheReaderCameBackLeavesTheFieldButNotWhatWasWrittenSince() = runTest {
        val sent = passageApi.onComment

        for (since in listOf("My comment, and more", null)) {
            val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
            val taken = CompletableDeferred<Unit>()
            passageApi.onComment = { request -> taken.await().let { sent(request) } }

            val before = passage(drafts.open())
            before.onAction(PassageSocialAction.OpenThread(BLOCK))
            before.onAction(PassageSocialAction.ChangeDraft("My comment"))
            before.onAction(PassageSocialAction.Send)
            runCurrent()

            val back = passage(drafts.open())
            val shown = launch { back.uiState.collect {} }
            back.onAction(PassageSocialAction.OpenThread(BLOCK))
            runCurrent()
            assertEquals("My comment", back.uiState.value.draft)

            since?.let { back.onAction(PassageSocialAction.ChangeDraft(it)) }
            taken.complete(Unit)
            runCurrent()
            assertEquals(since.orEmpty(), back.uiState.value.draft)

            shown.cancel()
            runCurrent()

            val shownAgain = launch { back.uiState.collect {} }
            runCurrent()
            shownAgain.cancel()
            assertEquals(since.orEmpty(), back.uiState.value.draft)
        }
    }

    @Test
    fun aReplyWhoseThreadCannotBeReadSaysWhomItAnswersAndNotThatTheCommentIsGone() = runTest {
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { 10L }
        val parent = passageComment(id = 33L, body = "Original").copy(pseudo = "Lea")
        thread = listOf(parent)

        val before = passage(drafts.open())
        before.onAction(PassageSocialAction.OpenThread(BLOCK))
        before.onAction(PassageSocialAction.StartReply(parent))
        before.onAction(PassageSocialAction.ChangeDraft("My reply"))
        runCurrent()

        passageApi.onThread = { throw IOException() }

        val after = passage(drafts.open())
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals("Lea" to false, after.uiState.value.run { replyTo?.pseudo to answeredGone })

        passageApi.onThread = { emptyList() }
        after.onAction(PassageSocialAction.OpenThread(BLOCK))
        runCurrent()
        assertEquals(null to true, after.uiState.value.run { replyTo?.pseudo to answeredGone })
        assertFalse(after.uiState.value.canSend)
    }
}
