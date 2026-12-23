package com.novelrealm.mobile.core.data.migration.migrate

import com.novelrealm.client.api.SheetApi
import com.novelrealm.client.model.SheetLookupRequest
import com.novelrealm.client.model.SheetLookupResponse
import com.novelrealm.client.model.SheetReportRequest
import com.novelrealm.client.model.SheetReportResponse
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.category.SetNovelCategories
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptermark.UpdateChapter
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncHarness
import com.novelrealm.mobile.core.data.chaptersync.ChapterSyncInput
import com.novelrealm.mobile.core.data.chaptersync.FLOW_START
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.library.schedule.FetchInterval
import com.novelrealm.mobile.core.data.link.LinkJobRepository
import com.novelrealm.mobile.core.data.link.LinkLookups
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.linkreport.LaneSite
import com.novelrealm.mobile.core.data.linkreport.LinkLane
import com.novelrealm.mobile.core.data.linkreport.LinkLaneParts
import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelMove
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.novelchange.RemoteFetch
import com.novelrealm.mobile.core.data.novelchange.RemoteNovelUpdate
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.novelsource.NovelSite
import com.novelrealm.mobile.core.data.source.ListingSource
import com.novelrealm.mobile.core.data.source.SourceCalls
import com.novelrealm.mobile.core.data.source.novel.SChapter
import com.novelrealm.mobile.core.data.sourcedb.StoredSource
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

private const val TARGET_KEY = "beta"
private const val NOTES = "The keeper lies from the harbour on"
private const val COVER = "sha256 of a cover"
private const val OLD_WORK = 77L

/** The server of the link lane: it keeps the reports it hears and answers each with new ids. */
private class RecordingSheets : SheetApi {
    val reports = mutableListOf<SheetReportRequest>()

    override suspend fun report(sheetReportRequest: SheetReportRequest): SheetReportResponse {
        reports += sheetReportRequest

        return SheetReportResponse(0, emptyList(), true, 700, 70)
    }

    override suspend fun lookup(sheetLookupRequest: SheetLookupRequest): List<SheetLookupResponse> =
        error("The lane never looks a novel up")
}

/**
 * A migration on the database of the tests: the target's site lists three chapters, and its list comes back
 * incomplete when [incomplete]; the link jobs are queued as the app queues them.
 */
private class MigrationBed(val harness: ChapterSyncHarness) {
    val handler = harness.fixture.handler
    val target = ListingSource("Beta", (1..3).map { SChapter("/chapter/$it", "Chapter $it", it.toFloat()) },
        SourceCalls())
    val jobs = LinkJobRepository(handler)
    val links = LinkRepository(handler)
    val requested = mutableListOf<Pair<Long, LinkReason>>()
    val novelCategories = NovelCategoryRepository(handler)
    var incomplete = false

    private val chapterLookup = GetChaptersByNovelId(harness.chapters)
    private val parts = MigrationParts(
        siteOf = { NovelSite(StoredSource(2, TARGET_KEY, TARGET_KEY, "Beta", "en", installed = true), target) },
        fetch = ::fetch,
        getChaptersByNovelId = chapterLookup,
        updateChapter = UpdateChapter(harness.chapters),
        getCategories = GetCategories(CategoryRepository(handler), novelCategories),
        setNovelCategories = SetNovelCategories(novelCategories),
        updateNovel = UpdateNovel(harness.novels, FetchInterval(chapterLookup), harness.clock),
        requestLink = { id, reason ->
            requested += id to reason
            jobs.enqueue(id, reason, FLOW_START)
        },
    )

    var flags = MigrationFlag.entries.toSet()
    val migrate = MigrateNovelUseCase(parts, { flags }, harness.clock)

    suspend fun novel(id: Long): Novel = harness.novels.getNovelById(id)

    /** A novel of the library with notes and a cover the member chose. */
    suspend fun annotated(title: String = "Old", sourceId: Long = 1, notes: String = NOTES,
        cover: String = COVER): Novel {
        val id = harness.fixture.novel(title, sourceId).id

        harness.novels.update(NovelUpdate(id) {
            this.notes = notes
            customCover = cover
        })

        return novel(id)
    }

    /** Runs the link lane once, as its worker does, with the target's site. */
    suspend fun reportLinks(api: SheetApi) {
        val parts = LinkLaneParts(jobs, harness.novels, harness.chapters, links, { LaneSite(TARGET_KEY, "en", target) },
            harness.sync, LinkLookups(harness.fixture.handler)::getMovedFromWork)

        LinkLane(parts, api, NovelWriteLocks(), harness.clock).drain()
    }

    private suspend fun fetch(request: RemoteFetch): RemoteNovelUpdate {
        if (!incomplete) harness.sync.await(ChapterSyncInput(request.novel, request.source))

        return RemoteNovelUpdate(novel(request.novel.id), emptyList())
    }
}

class MigrateNovelUseCaseTest {

    @Test
    fun anIncompleteTargetListLeavesBothNovelsAsTheyWere() = runTest {
        val bed = MigrationBed(ChapterSyncHarness(DatabaseFixture.open())).apply { incomplete = true }
        val old = bed.harness.fixture.novel("Old")
        val target = bed.harness.fixture.novel("New", sourceId = 2, favorite = false)

        assertEquals(MigrationResult.IncompleteTarget, bed.migrate(old, target, replace = true))
        assertEquals(old, bed.novel(old.id))
        assertNull(bed.novel(target.id).favoriteAt)
        assertEquals(emptyList<Pair<Long, LinkReason>>(), bed.requested)
    }

    @Test
    fun aReplaceWritesWhereTheNovelWentAndCarriesItsMarks() = runTest {
        val bed = MigrationBed(ChapterSyncHarness(DatabaseFixture.open()))
        val old = bed.harness.fixture.novel("Old")
        val target = bed.harness.fixture.novel("New", sourceId = 2, favorite = false)
        val read = bed.harness.fixture.chapters(old.id, 3)[1]

        bed.harness.chapters.update(ChapterUpdate(read.id) { this.read = true })

        assertEquals(MigrationResult.Migrated, bed.migrate(old, target, replace = true))

        val moved = bed.novel(old.id)
        val joined = bed.novel(target.id)
        val marks = bed.harness.chapters.getChaptersByNovelId(target.id).associate { it.chapterNumber to it.read }

        assertNull(moved.favoriteAt)
        assertEquals(NovelMove(TARGET_KEY, target.url), moved.movedTo)
        assertEquals(old.favoriteAt, joined.favoriteAt)
        assertEquals(mapOf(1.0 to true, 2.0 to true, 3.0 to false), marks)
        assertEquals(listOf(target.id to LinkReason.LIBRARY), bed.requested)
    }

    @Test
    fun aCopyLeavesTheOldNovelInTheLibrary() = runTest {
        val bed = MigrationBed(ChapterSyncHarness(DatabaseFixture.open()))
        val old = bed.harness.fixture.novel("Old")
        val target = bed.harness.fixture.novel("New", sourceId = 2, favorite = false)

        assertEquals(MigrationResult.Migrated, bed.migrate(old, target, replace = false))
        assertEquals(old.favoriteAt, bed.novel(old.id).favoriteAt)
        assertNull(bed.novel(old.id).movedTo)
        assertNotNull(bed.novel(target.id).favoriteAt)
    }

    @Test
    fun theNotesAndTheCustomCoverFollowTheNovelAndStayOnTheOldOne() = runTest {
        val bed = MigrationBed(ChapterSyncHarness(DatabaseFixture.open()))
        val old = bed.annotated()
        val target = bed.harness.fixture.novel("New", sourceId = 2, favorite = false)

        bed.migrate(old, target, replace = true)

        val both = listOf(target.id, old.id).map { bed.novel(it) }

        assertEquals(listOf(NOTES, NOTES), both.map { it.notes })
        assertEquals(listOf(COVER, COVER), both.map { it.customCover })
    }

    @Test
    fun theNotesAndTheCustomCoverOfTheTargetStayWhenTheirBoxesAreUntickedOrTheOldNovelHasNone() = runTest {
        val bed = MigrationBed(ChapterSyncHarness(DatabaseFixture.open()))
        val target = bed.annotated("New", sourceId = 2)
        val bare = bed.harness.fixture.novel("Bare")

        bed.migrate(bare, target, replace = false)

        val afterBare = bed.novel(target.id)
        val old = bed.annotated("Old", notes = "Other", cover = "other")

        bed.flags = setOf(MigrationFlag.Chapters)
        bed.migrate(old, afterBare, replace = false)

        assertEquals(NOTES to COVER, afterBare.notes to afterBare.customCover)
        assertEquals(NOTES to COVER, bed.novel(target.id).run { notes to customCover })
    }

    @Test
    fun theFirstReportOfTheTargetJoinsTheWorkOfTheOldNovel() = runTest {
        val bed = MigrationBed(ChapterSyncHarness(DatabaseFixture.open()))
        val old = bed.harness.fixture.novel("Old")
        val target = bed.harness.fixture.novel("New", sourceId = 2, favorite = false)
        val sheets = RecordingSheets()

        bed.links.setNovelIds(old.id, OLD_WORK, serverEditionId = 7)
        bed.migrate(old, target, replace = true)
        bed.reportLinks(sheets)

        assertEquals(OLD_WORK, sheets.reports.single().joinWorkId)
    }
}
