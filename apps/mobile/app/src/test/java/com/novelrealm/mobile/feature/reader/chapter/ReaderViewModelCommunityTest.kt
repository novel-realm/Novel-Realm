package com.novelrealm.mobile.feature.reader.chapter

import androidx.lifecycle.SavedStateHandle
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.client.model.AnnotationAnchorResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.anchor.ChapterAnchors
import com.novelrealm.mobile.core.data.anchor.StoredAnchor
import com.novelrealm.mobile.core.data.anchor.annotationAnchor
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapter.PositionRepository
import com.novelrealm.mobile.core.data.communitypick.COMMUNITY_LINK_BUDGET
import com.novelrealm.mobile.core.data.link.ChapterLink
import com.novelrealm.mobile.core.data.link.LinkFailure
import com.novelrealm.mobile.core.data.link.LinkJobRepository
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.feature.reader.page.Community
import com.novelrealm.mobile.feature.reader.page.NO_CHAPTER_ID
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import java.io.IOException
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val SERVER_NOVEL = 50L
private const val SERVER_EDITION = 70L
private const val SERVER_CHAPTER = 500L
private const val COMMENT = 7L
private const val READ_ABOVE = 5
private val MIDDLE = ChapterPosition(1, 4_000)

/** The community of a chapter follows its link, and the passage a route names is placed once it is ready. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class ReaderViewModelCommunityTest {

    @get:Rule val main = MainDispatcherRule()

    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })

    private lateinit var bed: ReaderTestbed
    private lateinit var novel: Novel
    private lateinit var chapters: List<Chapter>

    private suspend fun TestScope.seed(count: Int = 3) {
        bed = ReaderTestbed.open(this, main.dispatcher)
        novel = bed.database.novel()
        // In the reader's order: the site lists the newest first.
        chapters = bed.database.chapters(novel.id, count).sortedByDescending { it.sourceOrder }
    }

    private fun open(chapter: Chapter) = bed.viewModel(chapter.id, session)

    /** The member signed in, and [chapter] known to the server. */
    private suspend fun linked(chapter: Chapter) {
        session.onAuthenticated("token", "reader", 1L)
        LinkRepository(bed.database.handler).setNovelIds(novel.id, SERVER_NOVEL, null)
        LinkRepository(bed.database.handler).setChapterLinks(listOf(ChapterLink(chapter.id, SERVER_CHAPTER, 1)))
    }

    /** The arguments of a notification that opens [chapter] on the comment [COMMENT] of the paragraph [block]. */
    private fun atComment(chapter: Chapter, block: Int) =
        SavedStateHandle(mapOf("chapterId" to chapter.id, "block" to block, "commentId" to COMMENT))

    private fun secondParagraph(chapter: Chapter): StoredAnchor {
        val (textHash, previousHash, nextHash) = ChapterAnchors(siteText(chapter.url)).anchorAt(1)

        return StoredAnchor(0, textHash, previousHash, nextHash)
    }

    @Test
    fun theCommunityWaitsForTheLinkAsksForItFirstThenSwitchesOn() = runTest(main.dispatcher) {
        seed()
        session.onAuthenticated("token", "reader", 1L)

        val viewModel = open(chapters[0])
        val waiting = viewModel.uiState.value
        val job = bed.database.handler.await { link_jobQueries.getJob(novel.id).awaitAsOneOrNull() }

        assertEquals(Community.CONNECTING, waiting.community.community)
        assertEquals(NO_CHAPTER_ID, waiting.socialChapterId)
        assertEquals(LinkReason.COMMUNITY.priority, job?.reason)
        assertEquals(1, bed.linkRequests)

        LinkRepository(bed.database.handler).setNovelIds(novel.id, SERVER_NOVEL, null)
        LinkRepository(bed.database.handler).setChapterLinks(listOf(ChapterLink(chapters[0].id, SERVER_CHAPTER, 1)))

        val linked = viewModel.uiState.value

        assertEquals(Community.READY, linked.community.community)
        assertEquals(SERVER_CHAPTER, linked.socialChapterId)
        assertEquals(SERVER_NOVEL, linked.cardPassage("Quote")?.novelId)
        assertNotNull(linked.anchors)
    }

    @Test
    fun theCommunityOfAChapterTheServerLeftOutOfItsNovelTurnsOffOnceTheReportIsDone() = runTest(main.dispatcher) {
        seed()
        session.onAuthenticated("token", "reader", 1L)

        val viewModel = open(chapters[0])

        LinkRepository(bed.database.handler).setNovelIds(novel.id, SERVER_NOVEL, SERVER_EDITION)
        LinkRepository(bed.database.handler).setChapterLinks(listOf(ChapterLink(chapters[1].id, SERVER_CHAPTER, 1)))

        assertEquals(Community.CONNECTING, viewModel.uiState.value.community.community)

        LinkJobRepository(bed.database.handler).remove(novel.id)

        assertEquals(Community.OFF, viewModel.uiState.value.community.community)
    }

    @Test
    fun theCommunityIsReadyWithTheHashesOfTheTextWhileThePassageOfTheRouteIsLocated() = runTest(main.dispatcher) {
        seed()
        linked(chapters[0])

        val answer = CompletableDeferred<AnnotationAnchorResponse>()

        bed.anchors.onAnchor = { answer.await() }

        val viewModel = bed.viewModel(atComment(chapters[0], block = 0), session)
        val waiting = viewModel.uiState.value

        assertEquals(Community.READY, waiting.community.community)
        assertNotNull(waiting.anchors)
        assertNull(waiting.thread)

        val passage = secondParagraph(chapters[0])

        answer.complete(annotationAnchor(COMMENT, SERVER_CHAPTER, passage))

        assertEquals(PassageSocialAction.OpenThread(1, COMMENT, landed = passage), viewModel.uiState.value.thread)
        assertEquals(1, viewModel.uiState.value.requestedBlock)
    }

    @Test
    fun theThreadOfTheRouteOpensOnceEvenAfterTheDeathOfTheProcess() = runTest(main.dispatcher) {
        seed()
        linked(chapters[0])
        bed.anchors.onAnchor = { annotationAnchor(COMMENT, SERVER_CHAPTER, secondParagraph(chapters[0])) }

        val saved = atComment(chapters[0], block = 0)
        val viewModel = bed.viewModel(saved, session)

        assertNotNull(viewModel.uiState.value.thread)

        viewModel.onAction(ReaderAction.ThreadOpened)

        assertNull(viewModel.uiState.value.thread)
        assertNull(bed.viewModel(saved, session).uiState.value.thread)
    }

    @Test
    fun aCommentPastTheReadingOfTheMemberOpensItsThreadWhereItsPassageStands() = runTest(main.dispatcher) {
        seed()
        linked(chapters[0])

        val passage = secondParagraph(chapters[0])
        bed.anchors.onAnchor = { id ->
            if (id !in bed.anchors.revealed) throw refusal(HTTP_FORBIDDEN, "ANNOTATION_SPOILER_HIDDEN")

            annotationAnchor(id, SERVER_CHAPTER, passage)
        }

        val viewModel = bed.viewModel(atComment(chapters[0], block = 0), session)

        assertEquals(PassageSocialAction.OpenThread(1, COMMENT, landed = passage), viewModel.uiState.value.thread)
    }

    @Test
    fun aCommentTheServerDoesNotPlaceOpensItsThreadAtTheIndexOfTheRoute() = runTest(main.dispatcher) {
        seed()
        linked(chapters[0])
        bed.anchors.onAnchor = { throw refusal(HTTP_FORBIDDEN, "ANNOTATION_SPOILER_HIDDEN") }

        val viewModel = bed.viewModel(atComment(chapters[0], block = 1), session)

        assertEquals(PassageSocialAction.OpenThread(1, COMMENT), viewModel.uiState.value.thread)
        assertEquals(listOf(COMMENT), bed.anchors.requested)
    }

    @Test
    fun aLostAnswerIsAskedAgainBeforeTheThreadOpensAtTheWrongParagraph() = runTest(main.dispatcher) {
        seed()
        linked(chapters[0])

        val viewModel = bed.viewModel(atComment(chapters[0], block = 0), session)

        assertNull(viewModel.uiState.value.thread)

        val passage = secondParagraph(chapters[0])

        bed.anchors.onAnchor = { annotationAnchor(COMMENT, SERVER_CHAPTER, passage) }
        advanceUntilIdle()

        assertEquals(PassageSocialAction.OpenThread(1, COMMENT, landed = passage), viewModel.uiState.value.thread)
    }

    @Test
    fun aCommentTheServerNeverAnswersForStillOpensItsThreadAtTheIndexOfTheRoute() = runTest(main.dispatcher) {
        seed()
        linked(chapters[0])

        val viewModel = bed.viewModel(atComment(chapters[0], block = 1), session)

        advanceUntilIdle()

        assertEquals(PassageSocialAction.OpenThread(1, COMMENT), viewModel.uiState.value.thread)
    }

    @Test
    fun aQuoteWhosePassageIsGoneOpensItsChapterWithANoticeAndNoThread() = runTest(main.dispatcher) {
        seed()
        linked(chapters[0])

        val gone = StoredAnchor(1, "a1", "b2", "c3").encode()
        val state = bed.viewModel(SavedStateHandle(mapOf("chapterId" to chapters[0].id, "block" to 1,
            "anchor" to gone)), session).uiState.value

        assertEquals(UiText.Resource(R.string.reader_quote_moved_notice), state.notices.single().message)
        assertNull(state.thread)
    }

    @Test
    fun theReaderHoldsTheHashesOfItsChapterWhileAnotherReadsAboveIt() = runTest(main.dispatcher) {
        seed()
        linked(chapters[0])

        val viewModel = open(chapters[0])

        repeat(READ_ABOVE) { bed.anchorRepository.anchorsOf(SERVER_CHAPTER + 1 + it, "Another text $it.") }
        System.gc()

        val kept = bed.anchorRepository.cached(SERVER_CHAPTER)

        assertNotNull(kept)
        assertSame(viewModel.uiState.value.anchors, kept)
    }

    @Test
    fun signedOutTheCommunityIsOffAndTheServerIsNotAsked() = runTest(main.dispatcher) {
        seed()

        val state = open(chapters[0]).uiState.value

        assertEquals(Community.OFF, state.community.community)
        assertEquals(0, bed.linkRequests)
        assertEquals(siteText(chapters[0].url), state.chapter?.content)
    }

    @Test
    fun aNovelTheServerRefusedSaysSoAndIsAskedAgainOnlyByTheMember() = runTest(main.dispatcher) {
        seed()
        session.onAuthenticated("token", "reader", 1L)
        bed.database.handler.write {
            database.link_jobQueries.enqueue(novel.id, 0, 0)
            database.link_jobQueries.recordRefusal(nextAt = 1, refusedAt = 1, error = null, novelId = novel.id)
        }

        val viewModel = open(chapters[0])
        val refused = viewModel.uiState.value

        assertEquals(Community.REFUSED, refused.community.community)
        assertEquals(siteText(chapters[0].url), refused.chapter?.content)
        assertEquals(0, bed.linkRequests)

        viewModel.onAction(ReaderAction.RetryCommunity)

        assertEquals(Community.CONNECTING, viewModel.uiState.value.community.community)
        assertEquals(1, bed.linkRequests)
    }

    @Test
    fun aReportThatFailsEndsTheWaitWithARetryAndTheIdsStillSwitchTheCommunityOn() = runTest(main.dispatcher) {
        seed()
        session.onAuthenticated("token", "reader", 1L)

        val viewModel = open(chapters[0])

        LinkJobRepository(bed.database.handler)
            .recordFailure(novel.id, LinkFailure(Clock.System.now() + 1.hours, "503"))

        assertEquals(Community.DELAYED, viewModel.uiState.value.community.community)

        linked(chapters[0])

        assertEquals(Community.READY, viewModel.uiState.value.community.community)
    }

    @Test
    fun aServerNobodyReachesEndsTheWaitOnceACommunityActionWouldHaveGivenUp() = runTest(main.dispatcher) {
        seed()
        session.onAuthenticated("token", "reader", 1L)

        val viewModel = open(chapters[0])

        advanceTimeBy(COMMUNITY_LINK_BUDGET + 1.milliseconds)

        assertEquals(Community.DELAYED, viewModel.uiState.value.community.community)

        viewModel.onAction(ReaderAction.RetryCommunity)

        assertEquals(Community.CONNECTING, viewModel.uiState.value.community.community)
        assertEquals(2, bed.linkRequests)
    }

    @Test
    fun aNewChapterOfANovelTheServerKnowsIsNotToldAsANovelItDoesNotKnow() = runTest(main.dispatcher) {
        seed()
        session.onAuthenticated("token", "reader", 1L)
        LinkRepository(bed.database.handler).setNovelIds(novel.id, SERVER_NOVEL, SERVER_EDITION)

        val viewModel = open(chapters[0])

        advanceTimeBy(COMMUNITY_LINK_BUDGET + 1.milliseconds)

        val waited = viewModel.uiState.value

        viewModel.onAction(ReaderAction.CommunityPending)

        assertEquals(Community.CHAPTER_DELAYED, waited.community.community)
        assertEquals(UiText.Resource(R.string.reader_community_off_message),
            viewModel.uiState.value.notices.single().message)
    }

    @Test
    fun aNeighbourThatFailsLeavesTheChapterReadFollowed() = runTest(main.dispatcher) {
        seed()
        session.onAuthenticated("token", "reader", 1L)

        val viewModel = open(chapters[0])

        bed.source.failure = IOException("unreachable")
        viewModel.onAction(ReaderAction.OpenNext)

        PositionRepository(bed.database.handler).setPosition(chapters[0].id, MIDDLE)
        linked(chapters[0])

        assertEquals(MIDDLE, viewModel.uiState.value.pulled?.position)
        assertEquals(Community.READY, viewModel.uiState.value.community.community)
    }
}
