package com.novelrealm.mobile.core.data.communitypick

import com.novelrealm.mobile.core.data.link.LinkFailure
import com.novelrealm.mobile.core.data.link.LinkJobRepository
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.link.LinkStanding
import com.novelrealm.mobile.core.database.DatabaseFixture
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AwaitNovelLinkTest {

    /** What the community action asked of the sync and of the link lane, in order. */
    private val steps = mutableListOf<String>()

    private fun links(fixture: DatabaseFixture, onLink: suspend (Long) -> Unit = {}) =
        AwaitNovelLink(CommunityPickRepository(fixture.handler), { novelId ->
            steps += "link"
            onLink(novelId)
        }, { steps += "flush" }, budget = 1.seconds)

    @Test
    fun aLinkedNovelAndChapterGiveTheirIdsOnceTheSyncWasFlushed() = runTest {
        val fixture = DatabaseFixture.open()
        val tides = fixture.readNovel("Les Marées", 3, read = 2)
        fixture.linkNovel(tides.novel.id, 7, 70)
        fixture.linkChapter(tides.chapter(2).id, 702)

        val link = links(fixture).await(tides.novel.id, tides.chapter(2).id)

        assertEquals(LinkAnswer(LinkedBook(7, 70, 702)), link)
        assertEquals(listOf("flush"), steps)
    }

    @Test
    fun aNovelTheServerDoesNotKnowIsLinkedAtOnceAfterTheFlush() = runTest {
        val fixture = DatabaseFixture.open()
        val tides = fixture.readNovel("Les Marées", 3, read = 2)

        val link = links(fixture) { novelId ->
            fixture.linkNovel(novelId, 7, 70)
            fixture.linkChapter(tides.chapter(2).id, 702)
        }.await(tides.novel.id, tides.chapter(2).id)

        assertEquals(LinkAnswer(LinkedBook(7, 70, 702)), link)
        assertEquals(listOf("flush", "link"), steps)
    }

    @Test
    fun aChapterTheLinkHasNotNamedYetKeepsTheActionWaitingUntilTheBudgetRunsOut() = runTest {
        val fixture = DatabaseFixture.open()
        val tides = fixture.readNovel("Les Marées", 3, read = 2)
        fixture.linkNovel(tides.novel.id, 7, 70)

        val chapter = links(fixture).await(tides.novel.id, tides.chapter(2).id)
        val novel = links(fixture).await(tides.novel.id)

        assertEquals(LinkAnswer(null, LinkStanding.DELAYED), chapter)
        assertEquals(LinkAnswer(LinkedBook(7, 70)), novel)
    }

    @Test
    fun aReportThatFailsOrIsRefusedEndsTheWaitAndSaysWhich() = runTest {
        val fixture = DatabaseFixture.open()
        val tides = fixture.readNovel("Les Marées", 3, read = 2)
        val jobs = LinkJobRepository(fixture.handler)
        val later = Clock.System.now() + 1.hours

        suspend fun answer(refusedAt: Instant?) = links(fixture) { novelId ->
            jobs.enqueue(novelId, LinkReason.COMMUNITY, Clock.System.now())
            jobs.recordFailure(novelId, LinkFailure(later, "answered", refusedAt))
        }.await(tides.novel.id)

        assertEquals(LinkAnswer(null, LinkStanding.DELAYED), answer(refusedAt = null))
        assertEquals(LinkAnswer(null, LinkStanding.REFUSED), answer(refusedAt = later))
        assertEquals(0L, testScheduler.currentTime)
    }
}
