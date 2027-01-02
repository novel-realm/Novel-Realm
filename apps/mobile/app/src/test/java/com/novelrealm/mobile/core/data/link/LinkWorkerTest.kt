package com.novelrealm.mobile.core.data.link

import androidx.work.ExistingWorkPolicy
import com.novelrealm.client.api.SheetApi
import com.novelrealm.client.model.ReportedChapterResponse
import com.novelrealm.client.model.SheetLookupRequest
import com.novelrealm.client.model.SheetLookupResponse
import com.novelrealm.client.model.SheetReportRequest
import com.novelrealm.client.model.SheetReportResponse
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncHarness
import com.novelrealm.mobile.core.data.chaptersync.FLOW_START
import com.novelrealm.mobile.core.data.linkreport.LaneSite
import com.novelrealm.mobile.core.data.linkreport.LinkLane
import com.novelrealm.mobile.core.data.linkreport.LinkLaneParts
import com.novelrealm.mobile.core.data.novel.NovelMove
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.sheetreport.chaptersToReport
import com.novelrealm.mobile.core.data.source.PagedSource
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.rows
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.syncschedule.profileJobTag
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

private const val SERVER_NOVEL = 7L
private const val SERVER_EDITION = 70L
private const val SERVER_CHAPTER_BASE = 1_000L
private const val UNPROCESSABLE = 422
private const val TOO_MANY_REQUESTS = 429
private val JSON = "application/json".toMediaType()

/** The server's answers to the reports, each chapter's id derived from its address, or the [failure] it answers. */
private class FakeSheets(private val failure: Int? = null, private val retryAfter: Duration? = null) : SheetApi {
    val reports = mutableListOf<SheetReportRequest>()

    /** What happens while the server answers a report. */
    var whileReporting: suspend () -> Unit = {}

    override suspend fun report(sheetReportRequest: SheetReportRequest): SheetReportResponse {
        reports += sheetReportRequest
        whileReporting()
        failure?.let { throw HttpException(Response.error<Any>("{}".toResponseBody(JSON), rawAnswer(it))) }

        val chapters = sheetReportRequest.chapters.mapIndexed { index, chapter ->
            ReportedChapterResponse(chapter.address, index + 1, idOf(chapter.address), null)
        }

        return SheetReportResponse(chapters.size, chapters, reports.size == 1, SERVER_EDITION, SERVER_NOVEL)
    }

    override suspend fun lookup(sheetLookupRequest: SheetLookupRequest): List<SheetLookupResponse> =
        error("The lane never looks a novel up")

    private fun rawAnswer(code: Int) = okhttp3.Response.Builder().code(code).message("Refused")
        .protocol(Protocol.HTTP_1_1).request(Request.Builder().url("https://api.example.org").build())
        .apply { retryAfter?.let { header("Retry-After", it.inWholeSeconds.toString()) } }.build()

    companion object {
        fun idOf(address: String) = SERVER_CHAPTER_BASE + address.substringAfterLast('/').toLong()
    }
}

private class LaneFixture(val harness: ChapterSyncHarness, val api: FakeSheets, source: PagedSource,
    site: LaneSite = LaneSite("paged", "en", source)) {

    val jobs = LinkJobRepository(harness.fixture.handler)
    val links = LinkRepository(harness.fixture.handler)
    val parts = LinkLaneParts(jobs, harness.novels, harness.chapters, links, { site },
        harness.sync, LinkLookups(harness.fixture.handler)::getMovedFromWork)
    val lane = LinkLane(parts, api, NovelWriteLocks(), harness.clock)

    suspend fun report(novelId: Long) {
        jobs.enqueue(novelId, LinkReason.LIBRARY, FLOW_START)
        lane.drain()
    }

    suspend fun job(novelId: Long): LinkJob? =
        jobs.dueJobs(FLOW_START + 2.days, limit = 10).firstOrNull { it.novelId == novelId }
}

private class Lane(fixture: DatabaseFixture, signedIn: Boolean) {
    val signedIn = MutableStateFlow(signedIn)
    val runs = mutableListOf<Pair<String, Boolean>>()
    val requests = LinkRequests(LinkJobRepository(fixture.handler), LinkSession(fixture.handler, this.signedIn),
        { profile, expedited -> runs += profile to expedited })
    val profile = checkNotNull(fixture.profiles.session.value).key.name
}

private fun row(id: Long, order: Long, provisional: Boolean = false): Chapter =
    networkChapter(novelId = 1, index = id.toInt()).copy(id = id, sourceOrder = order, provisional = provisional)

private fun page(vararg numbers: Int) = numbers.map { SChapter("/chapter/$it", "Chapter $it", it.toFloat()) }

@OptIn(ExperimentalCoroutinesApi::class)
class LinkWorkerTest {

    @Test
    fun theIdsOfTheServerAreWrittenByTheAddressOfEachChapter() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())
        val chapters = harness.fixture.chapters(novel.id, 3)
        val lane = LaneFixture(harness, FakeSheets(), PagedSource(emptyList()))

        lane.report(novel.id)

        val linked = lane.links.getChapterLinks(novel.id).associate { it.chapterId to it.serverChapterId }

        assertEquals(chapters.associate { it.id to FakeSheets.idOf(it.url) }, linked)
        assertEquals(SERVER_EDITION, lane.links.getNovelLink(novel.id)?.serverEditionId)
        assertNull(lane.job(novel.id))
    }

    @Test
    fun aNovelOfALanguageVariantIsReportedInItsLanguageAndJoinsTheWorkItWasMovedFrom() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val target = harness.listedBefore(harness.fixture.novel())
        val moved = harness.fixture.novel("Moved")
        val source = PagedSource(emptyList())
        val lane = LaneFixture(harness, FakeSheets(), source, LaneSite("paged-fr", "fr", source, family = "paged"))

        harness.novels.update(NovelUpdate(moved.id) { movedTo = NovelMove("paged", target.url) })
        lane.links.setNovelIds(moved.id, SERVER_NOVEL, SERVER_EDITION)
        lane.report(target.id)

        val report = lane.api.reports.single()

        assertEquals("paged-fr" to "fr", report.source to report.language)
        assertEquals(SERVER_NOVEL, report.joinWorkId)
    }

    @Test
    fun aNovelOfAnExtensionIsReportedAndNamedAtTheAddressesItsExtensionGives() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.fixture.novel()
        val source = PagedSource(listOf(listOf(SChapter("https://alpha.example.org/c/2", "Two", 2f),
            SChapter("https://alpha.example.org/c/1", "One", 1f))))
        val unattended = mutableListOf<Boolean>()

        source.beforePage = { unattended += currentCoroutineContext()[Unattended.Key] != null }

        val lane = LaneFixture(harness, FakeSheets(), source, LaneSite("lnreader:alpha", "all", source))

        lane.report(novel.id)

        val report = lane.api.reports.single()
        val linked = lane.links.getChapterLinks(novel.id).map { it.serverChapterId }

        assertEquals("lnreader:alpha" to "all", report.source to report.language)
        assertEquals(listOf("https://alpha.example.org/c/1", "https://alpha.example.org/c/2"),
            report.chapters.map { it.address })
        assertEquals(setOf(FakeSheets.idOf("/1"), FakeSheets.idOf("/2")), linked.toSet())
        assertEquals(listOf(true), unattended)
    }

    @Test
    fun aNovelOnAServerOfTheReaderStaysPrivateWithNoReportAndNeverWakesTheLane() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())
        val source = PagedSource(emptyList())
        val lane = LaneFixture(harness, FakeSheets(), source, LaneSite("lnreader:home", "en", source, personal = true))

        // Asked again as the member opens its reviews, it stays as it is
        repeat(2) { lane.report(novel.id) }

        assertEquals(LinkStanding.PERSONAL, harness.fixture.standing(novel.id, FLOW_START + 9_999.days))
        assertNull(lane.jobs.nextAt())
        assertEquals(0, lane.api.reports.size)
    }

    @Test
    fun aDeltaCarriesOnlyTheChaptersNewerThanTheLastLinkedOne() {
        val rows = listOf(row(4, 0), row(3, 1), row(2, 2), row(1, 3))

        assertEquals(listOf(4L), chaptersToReport("paged", rows, linked = setOf(3, 2, 1)).map { it.id })
    }

    @Test
    fun aChapterInsertedMidListSendsTheCompleteListAgain() {
        val rows = listOf(row(3, 0), row(5, 1), row(2, 2), row(1, 3), row(9, 4, provisional = true))

        assertEquals(listOf(3L, 5L, 2L, 1L), chaptersToReport("paged", rows, linked = setOf(3, 2, 1)).map { it.id })
    }

    @Test
    fun aChapterWhoseAddressIsLongerThanTheServerKeepsIsLeftOutForGood() {
        val tooLong = row(2, 2).copy(url = "/" + "c".repeat(512))
        val rows = listOf(row(4, 0), row(3, 1), tooLong, row(1, 3))

        assertEquals(listOf(4L, 3L, 1L), chaptersToReport("paged", rows, linked = emptySet()).map { it.id })
        assertEquals(listOf(4L), chaptersToReport("paged", rows, linked = setOf(3, 1)).map { it.id })
    }

    @Test
    fun aRefusalWaitsADayAndAThrottleBacksOffAMinute() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val refused = harness.listedBefore(harness.fixture.novel("Refused"))
        val throttled = harness.listedBefore(harness.fixture.novel("Throttled"))

        harness.fixture.chapters(refused.id, 1)
        harness.fixture.chapters(throttled.id, 1)
        LaneFixture(harness, FakeSheets(UNPROCESSABLE), PagedSource(emptyList())).report(refused.id)

        val lane = LaneFixture(harness, FakeSheets(TOO_MANY_REQUESTS), PagedSource(emptyList()))

        lane.report(throttled.id)

        val refusal = checkNotNull(lane.job(refused.id))
        val throttle = checkNotNull(lane.job(throttled.id))

        assertEquals(FLOW_START + 1.days to FLOW_START, refusal.nextAt to refusal.refusedAt)
        assertEquals(FLOW_START + 1.minutes to null, throttle.nextAt to throttle.refusedAt)
        assertNull(lane.links.getNovelLink(throttled.id)?.serverEditionId)
    }

    @Test
    fun aThrottleThatSaysHowLongWaitsThatLongAndCountsNoFailure() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.listedBefore(harness.fixture.novel())
        val sheets = FakeSheets(TOO_MANY_REQUESTS, retryAfter = 50.minutes)
        val lane = LaneFixture(harness, sheets, PagedSource(emptyList()))

        harness.fixture.chapters(novel.id, 1)
        lane.report(novel.id)

        val job = checkNotNull(lane.job(novel.id))

        assertEquals(FLOW_START + 50.minutes to 0L, job.nextAt to job.attempts)
    }

    @Test
    fun aNovelAMemberWaitsOnGoesRightAfterTheOneUnderWay() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val added = List(3) { harness.listedBefore(harness.fixture.novel("Added $it")) }
        val opened = harness.listedBefore(harness.fixture.novel("Opened"))
        val lane = LaneFixture(harness, FakeSheets(), PagedSource(emptyList()))

        (added + opened).forEach { harness.fixture.chapters(it.id, 1) }
        added.forEach { lane.jobs.enqueue(it.id, LinkReason.LIBRARY, FLOW_START) }
        lane.api.whileReporting = {
            if (lane.api.reports.size == 1) lane.jobs.enqueue(opened.id, LinkReason.READER, FLOW_START)
        }

        lane.lane.drain()

        assertEquals(added.size + 1 to "Opened", lane.api.reports.size to lane.api.reports[1].title)
    }

    @Test
    fun aFirstReportWaitsForTheWholePagedListOfTheSite() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.fixture.novel()
        val lane = LaneFixture(harness, FakeSheets(), PagedSource(listOf(page(6, 5), page(4, 3), page(2, 1))))

        lane.report(novel.id)

        val sent = lane.api.reports.single().chapters.map { it.address }

        assertEquals((1..6).map { "/chapter/$it" }, sent)
        assertNotNull(harness.novels.getNovelById(novel.id).chapterListCompleteAt)
    }

    @Test
    fun aSiteThatFailsMidListSendsNothingAndTriesAgainLater() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val novel = harness.fixture.novel()
        val source = PagedSource(listOf(page(4, 3), page(2, 1))).apply { failAt = 1 }
        val lane = LaneFixture(harness, FakeSheets(), source)

        lane.report(novel.id)

        assertEquals(0, lane.api.reports.size)
        assertEquals(FLOW_START + 1.minutes, lane.job(novel.id)?.nextAt)
    }

    @Test
    fun aReasonTheMemberWaitsOnWakesTheLaneExpeditedAndTheOthersDoNot() = runTest {
        val fixture = DatabaseFixture.open()
        val lane = Lane(fixture, signedIn = true)

        lane.requests.request(fixture.novel("Opened").id, LinkReason.COMMUNITY)
        lane.requests.request(fixture.novel("Kept").id, LinkReason.LIBRARY)

        assertEquals(listOf(lane.profile to true, lane.profile to false), lane.runs)
    }

    @Test
    fun aSignInWakesTheLaneForTheNovelsQueuedWhileSignedOut() = runTest {
        val fixture = DatabaseFixture.open()
        val lane = Lane(fixture, signedIn = false)

        lane.requests.request(fixture.novel().id, LinkReason.LIBRARY)
        lane.requests.followSignIn(backgroundScope)
        runCurrent()

        val asleep = lane.runs.toList()

        lane.signedIn.value = true
        runCurrent()

        assertEquals(emptyList<Pair<String, Boolean>>() to listOf(lane.profile to false), asleep to lane.runs)
    }

    @Test
    fun anAccountThatOpensAsksForTheLibraryNovelsTheServerHasNotNamed() = runTest {
        val fixture = DatabaseFixture.open()
        val site = SiteDefinition(schema = 1, revision = 1, minAppEngine = 1, key = "paged", name = "Paged",
            language = "en", baseUrl = "https://paged.example.org", kotlin = "Paged")
        val installed = HttpSource.generateId("paged")

        SourceRepository(fixture.handler).store(ExtensionCatalog.EMPTY.copy(revision = 1, sites = listOf(site)).rows())

        val forgotten = fixture.novel("Forgotten", sourceId = installed)
        val waiting = fixture.novel("Waiting", sourceId = installed)
        val linked = fixture.novel("Linked", sourceId = installed)
        val jobs = LinkJobRepository(fixture.handler)
        val soon = Clock.System.now() + 1.days

        fixture.novel("Outside", favorite = false, sourceId = installed)
        fixture.novel("Site gone", sourceId = installed + 1)
        LinkRepository(fixture.handler).setNovelIds(linked.id, SERVER_NOVEL, SERVER_EDITION)
        jobs.enqueue(waiting.id, LinkReason.LIBRARY, soon)

        val lane = Lane(fixture, signedIn = true)

        lane.requests.followSignIn(backgroundScope)
        runCurrent()

        val due = jobs.dueJobs(soon - 1.minutes, limit = 10)

        assertEquals(listOf(forgotten.id to LinkReason.LIBRARY), due.map { it.novelId to it.reason })
        assertEquals(setOf(forgotten.id, waiting.id), jobs.dueJobs(soon, limit = 10).map { it.novelId }.toSet())
        assertEquals(listOf(lane.profile to false), lane.runs)
    }

    @Test
    fun aSignInWithNoNovelWaitingLeavesTheLaneAsleep() = runTest {
        val fixture = DatabaseFixture.open()
        val lane = Lane(fixture, signedIn = false)

        lane.requests.followSignIn(backgroundScope)
        lane.signedIn.value = true
        runCurrent()

        assertEquals(emptyList<Pair<String, Boolean>>(), lane.runs)
    }

    @Test
    fun anExpeditedRunIsAskedAtOnceAndADelayedOneNever() {
        val now = LinkWorker.request(LaneRun("1", Duration.ZERO, ExistingWorkPolicy.KEEP, expedited = true))
        val later = LinkWorker.request(LaneRun("1", 1.minutes, ExistingWorkPolicy.REPLACE, expedited = true))
        val plain = LinkWorker.request(LaneRun("1", Duration.ZERO, ExistingWorkPolicy.KEEP))

        assertEquals(listOf(true, false, false), listOf(now, later, plain).map { it.workSpec.expedited })
    }

    @Test
    fun theWorkOfTheLaneGoesWithTheOtherJobsOfItsProfile() {
        val run = LinkWorker.request(LaneRun("4", 1.minutes, ExistingWorkPolicy.REPLACE))

        assertTrue(profileJobTag("4") in run.tags)
    }

    @Test
    fun aSiteWhoseListCannotBeReadWaitsAndLetsTheNovelsBehindItGo() = runTest {
        val harness = ChapterSyncHarness(DatabaseFixture.open())
        val unreadable = harness.fixture.novel("Unreadable")
        val listed = harness.listedBefore(harness.fixture.novel("Listed"))
        val source = PagedSource(listOf(page(1))).apply { beforePage = { throw IllegalArgumentException("No JSON") } }
        val lane = LaneFixture(harness, FakeSheets(), source)

        harness.fixture.chapters(listed.id, 1)
        lane.jobs.enqueue(unreadable.id, LinkReason.LIBRARY, FLOW_START - 1.minutes)
        lane.report(listed.id)

        assertEquals(SERVER_EDITION, lane.links.getNovelLink(listed.id)?.serverEditionId)
        assertEquals(FLOW_START + 1.minutes, lane.job(unreadable.id)?.nextAt)
    }
}
