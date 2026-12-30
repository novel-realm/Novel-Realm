package com.novelrealm.mobile.feature.reader.passage.social

import androidx.lifecycle.SavedStateHandle
import com.novelrealm.client.model.ChapterActivityResponse
import com.novelrealm.client.model.CreatePassageCommentRequest
import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.client.model.ReactToPassageRequest
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.anchor.AnchorRepository
import com.novelrealm.mobile.core.data.anchor.AnchorTrio
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.anchor.FakeAnnotationAnchorApi
import com.novelrealm.mobile.core.data.anchor.PASSAGE_HASH_MISMATCH
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.anchor.refusal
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
import com.novelrealm.mobile.core.data.passage.blockActivity
import com.novelrealm.mobile.core.data.passage.chapterActivity
import com.novelrealm.mobile.core.data.passage.emojiTally
import com.novelrealm.mobile.core.data.passage.passageActivity
import com.novelrealm.mobile.core.data.passage.passageComment
import com.novelrealm.mobile.core.data.passage.passageReaction
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.comment.discussion.DiscussionAction
import com.novelrealm.mobile.feature.reader.passage.text.NO_BLOCK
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
private const val READ_ABOVE = 5
private const val FIRE = "🔥"
private const val UNPROCESSABLE = 422
private val WRITTEN = listOf("Alpha.", "Bravo.", "Charlie.", "Delta.", "Echo.").joinToString("\n")
private val TEXT = listOf("Alpha.", "Bravo.", "Charlie.", "Delta, now longer.", "Echo.").joinToString("\n")

/** What the passages of a chapter send and ask by the anchors of the paragraphs the reader hashed. */
class PassageSocialViewModelAnchorTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val anchors = AnchorRepository(FakeAnnotationAnchorApi())
    private var activity = chapterActivity()
    private val reactions = mutableListOf<ReactToPassageRequest>()
    private val posted = mutableListOf<CreatePassageCommentRequest>()
    private val mismatches = mutableListOf<String>()

    private val passageActivityApi = FakePassageActivityApi().apply {
        onActivity = { activity }
        onReact = { body ->
            reactions += body
            passageReaction(BLOCK)
        }
    }

    private val passageCommentApi = FakePassageCommentApi().apply {
        onComment = { body ->
            posted += body
            passageComment(id = 1, body = body.body.orEmpty())
        }
    }

    @Test
    fun aReactionSendsTheAnchorOfItsParagraphAsTheReaderHashedIt() = runTest {
        val current = anchors.anchorsOf(CHAPTER_ID, TEXT).anchorAt(BLOCK)

        viewModel().onAction(PassageSocialAction.ReactToBlock(BLOCK, FIRE))

        val expected = ReactToPassageRequest(BLOCK, FIRE, active = true, nextHash = current.nextHash,
            prevHash = current.previousHash, textHash = current.textHash)
        assertEquals(listOf(expected), reactions)
    }

    @Test
    fun aParagraphHashedAfterTheMarksArrivedStillGivesItsAnchorToWhatIsWritten() = runTest {
        val viewModel = viewModel()
        val current = anchors.anchorsOf(CHAPTER_ID, TEXT).anchorAt(BLOCK)

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.dispatch(DiscussionAction.ChangeDraft("Superbe"))
        viewModel.dispatch(DiscussionAction.Send)
        viewModel.onAction(PassageSocialAction.ReactToBlock(BLOCK, FIRE))

        assertEquals(listOf(current), passageCommentApi.threadAnchors)
        assertEquals(current.textHash, posted.single().textHash)
        assertEquals(current.textHash, reactions.single().textHash)
    }

    @Test
    fun aChapterShownUnderAnotherReaderStillGivesItsAnchorToWhatIsWritten() = runTest {
        val shown = anchors.anchorsOf(CHAPTER_ID, TEXT)
        val viewModel = viewModel()

        repeat(READ_ABOVE) { anchors.anchorsOf(CHAPTER_ID + 1 + it, "Another text $it.") }

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.dispatch(DiscussionAction.ChangeDraft("Superbe"))
        viewModel.dispatch(DiscussionAction.Send)

        assertEquals(listOf(shown.anchorAt(BLOCK)), passageCommentApi.threadAnchors)
        assertEquals(shown.anchorAt(BLOCK).textHash, posted.single().textHash)
    }

    @Test
    fun aCommentSendsTheAnchorAndTheExcerptOfItsParagraph() = runTest {
        val current = anchors.anchorsOf(CHAPTER_ID, TEXT).anchorAt(BLOCK)
        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))
        viewModel.dispatch(DiscussionAction.ChangeDraft("Superbe"))

        viewModel.dispatch(DiscussionAction.Send)

        val sent = posted.single()
        assertEquals(AnchorTrio(sent.textHash.orEmpty(), sent.prevHash, sent.nextHash), current)
        assertEquals("Delta, now longer.", sent.excerpt)
    }

    @Test
    fun theThreadOfAParagraphGathersTheCommentsOfItsFormerText() = runTest {
        val former = ChapterAnchors(WRITTEN).anchorAt(BLOCK)
        val current = anchors.anchorsOf(CHAPTER_ID, TEXT).anchorAt(BLOCK)
        activity = chapterActivity(passages = listOf(passageActivity(BLOCK, former, commentCount = 2)))

        val viewModel = viewModel()

        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK))

        assertEquals(listOf(current, former), passageCommentApi.threadAnchors)
        assertEquals(listOf(BLOCK, BLOCK), passageCommentApi.threadBlocks)
        assertEquals(true, viewModel.uiState.value.threadChanged)
        assertEquals(2L, viewModel.uiState.value.activity[BLOCK]?.commentCount)
    }

    @Test
    fun theThreadOfAPassageGoneAsksItsOwnAnchorAndTakesNoComment() = runTest {
        anchors.anchorsOf(CHAPTER_ID, TEXT)

        val gone = StoredAnchor(6, "a1", "b2", "c3")
        val viewModel = viewModel()

        viewModel.onAction(PassageSocialAction.OpenThread(NO_BLOCK, highlight = 9, MovedPassage(listOf(gone), "Gone.")))
        viewModel.dispatch(DiscussionAction.ChangeDraft("Superbe"))

        val state = viewModel.uiState.value
        assertEquals(listOf(gone.trio), passageCommentApi.threadAnchors)
        assertEquals(listOf(6), passageCommentApi.threadBlocks)
        assertEquals(MovedPassage(listOf(gone), "Gone."), state.moved)
        assertEquals(9L, state.discussion.highlightedCommentId)
        assertEquals("", state.discussion.draft)
    }

    @Test
    fun theReactionOfTheMemberOnAFormerTextOfTheParagraphIsRemovedByTheAnchorItWasStoredWith() = runTest {
        val former = ChapterAnchors(WRITTEN).anchorAt(BLOCK)
        val current = anchors.anchorsOf(CHAPTER_ID, TEXT).anchorAt(BLOCK)
        activity = chapterActivity(passages = listOf(
            passageActivity(BLOCK, former, reactions = listOf(emojiTally(FIRE, 2))).copy(myReactions = listOf(FIRE)),
            passageActivity(BLOCK, current, reactions = listOf(emojiTally(FIRE, 1))),
        ))

        passageActivityApi.onReact = { body ->
            reactions += body
            passageReaction(BLOCK, reactions = listOf(emojiTally(FIRE, 1)))
                .copy(textHash = former.textHash, prevHash = former.previousHash, nextHash = former.nextHash)
        }

        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.ReactToBlock(BLOCK, FIRE))

        val expected = ReactToPassageRequest(BLOCK, FIRE, active = false, nextHash = former.nextHash,
            prevHash = former.previousHash, textHash = former.textHash)
        val mark = blockActivity(BLOCK, reactions = listOf(emojiTally(FIRE, 2)))
        assertEquals(listOf(expected), reactions)
        assertEquals(mark, viewModel.uiState.value.activity[BLOCK])
    }

    @Test
    fun aLinkOpensTheThreadWithItsPassageAndReadsItAgainOnceTheMarksPlaceOthersThere() = runTest {
        val former = ChapterAnchors(WRITTEN).anchorAt(BLOCK)
        val current = anchors.anchorsOf(CHAPTER_ID, TEXT).anchorAt(BLOCK)
        val marks = CompletableDeferred<ChapterActivityResponse>()
        val landed = StoredAnchor(BLOCK, former.textHash, former.previousHash, former.nextHash, excerpt = "Delta.")
        passageActivityApi.onActivity = { marks.await() }

        val viewModel = viewModel()
        viewModel.onAction(PassageSocialAction.OpenThread(BLOCK, highlight = 5, landed = landed))
        marks.complete(chapterActivity(passages = listOf(passageActivity(BLOCK + 1, current, commentCount = 1))))

        assertEquals(listOf(current, former, current, current, former), passageCommentApi.threadAnchors)
        assertEquals(listOf(BLOCK, BLOCK, BLOCK, BLOCK + 1, BLOCK), passageCommentApi.threadBlocks)
        assertEquals(landed, viewModel.uiState.value.landed)
    }

    @Test
    fun aHashTheServerRefusesShowsItsOwnErrorWithoutSendingAgain() = runTest {
        anchors.anchorsOf(CHAPTER_ID, TEXT)
        passageActivityApi.onReact = { body ->
            reactions += body

            throw refusal(UNPROCESSABLE, PASSAGE_HASH_MISMATCH)
        }

        val viewModel = viewModel()

        viewModel.onAction(PassageSocialAction.ReactToBlock(BLOCK, FIRE))

        assertEquals(UiText.Resource(R.string.error_api_passage_hash_mismatch), viewModel.uiState.value.reactionError)
        assertEquals(1, reactions.size)
        assertEquals(1, mismatches.size)
    }

    @Test
    fun theSameChapterReopensTheLinkedThreadUntilTheReaderClosesIt() = runTest {
        val saved = SavedStateHandle()
        val linked = StoredAnchor(BLOCK, "former")
        val current = anchors.anchorsOf(CHAPTER_ID, TEXT).anchorAt(BLOCK)
        viewModel(saved).onAction(PassageSocialAction.OpenThread(BLOCK, landed = linked))

        val restored = viewModel(saved)

        assertEquals(BLOCK, restored.uiState.value.threadBlock)
        assertEquals(linked, restored.uiState.value.landed)
        assertEquals(listOf(current, linked.trio, current, linked.trio), passageCommentApi.threadAnchors)

        restored.onAction(PassageSocialAction.CloseThread)
        assertNull(viewModel(saved).uiState.value.threadBlock)
    }

    @Test
    fun theThreadOfAMissingPassageKeepsItsExcerptAndStaysWithItsChapter() = runTest {
        val saved = SavedStateHandle()
        val moved = MovedPassage(listOf(StoredAnchor(BLOCK, "gone")), "Delta.")
        viewModel(saved).onAction(PassageSocialAction.OpenThread(NO_BLOCK, moved = moved))

        val restored = viewModel(saved).uiState.value

        assertEquals(NO_BLOCK, restored.threadBlock)
        assertEquals(moved, restored.moved)
        assertNull(restored.discussion.input)
        assertNull(viewModel(saved, CHAPTER_ID + 1).uiState.value.threadBlock)
    }

    private fun viewModel(saved: SavedStateHandle = SavedStateHandle(), chapterId: Long = CHAPTER_ID):
        PassageSocialViewModel {
        val composer = DiscussionComposerStore(
            userRepository(FakeProfileApi().apply { onMe = { throw IOException("offline") } }),
            GifRepository(FakeGifApi().apply { onAvailability = { GifAvailabilityResponse(true) } }),
            CoroutineScope(mainDispatcherRule.dispatcher),
            signedInGifFavorites(),
        )

        val updates = DiscussionUpdatesRepository(chapterLiveRepository(), notificationRepository())

        val passages = PassageRepository(passageActivityApi, passageCommentApi, mismatchLog = mismatches::add)

        val store = PassageThreadStore(null, saved)

        return PassageSocialViewModel(chapterId, passages, updates, composer, anchors, store)
    }
}
