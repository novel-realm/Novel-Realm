package com.novelrealm.mobile.core.data.link

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.novel
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private val NOW = Instant.fromEpochMilliseconds(1_800_000_000_000)

/** What the member who waits on [novelId] reads of its job at [now]. */
internal suspend fun DatabaseFixture.standing(novelId: Long, now: Instant = NOW): LinkStanding =
    LinkStanding.of(handler.await { link_jobQueries.getJob(novelId).awaitAsOneOrNull() }, now)

/** What a member who waits on a novel reads of its job in the link lane. */
class LinkJobRepositoryTest {

    @Test
    fun aFailedReportIsDelayedUntilTheMemberAsksAgain() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val jobs = LinkJobRepository(fixture.handler)
        val before = fixture.standing(novel.id)

        jobs.enqueue(novel.id, LinkReason.COMMUNITY, NOW)

        val asked = fixture.standing(novel.id)

        jobs.recordFailure(novel.id, LinkFailure(NOW + 1.hours, "timeout"))

        val failed = fixture.standing(novel.id)

        jobs.enqueue(novel.id, LinkReason.COMMUNITY, NOW)

        assertEquals(listOf(LinkStanding.NONE, LinkStanding.WAITING, LinkStanding.DELAYED, LinkStanding.WAITING),
            listOf(before, asked, failed, fixture.standing(novel.id)))
    }

    @Test
    fun aNovelTheServerRefusedIsReportedAgainWhenTheMemberAsks() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val jobs = LinkJobRepository(fixture.handler)

        jobs.enqueue(novel.id, LinkReason.COMMUNITY, NOW)
        jobs.recordFailure(novel.id, LinkFailure(NOW + 1.hours, "VALIDATION_FAILED", refusedAt = NOW))

        val refused = fixture.standing(novel.id)

        jobs.enqueue(novel.id, LinkReason.COMMUNITY, NOW)

        assertEquals(LinkStanding.REFUSED, refused)
        assertEquals(LinkStanding.WAITING, fixture.standing(novel.id))
        assertEquals(listOf(novel.id), jobs.dueJobs(NOW, 5).map { it.novelId })
    }
}
