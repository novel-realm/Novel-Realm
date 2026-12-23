package com.novelrealm.mobile.core.database

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.link.ChapterLink
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.data.sync.SyncedPreferenceRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The queries no repository calls yet, which the sync, the link lane and the downloads build on: what each returns
 * and changes, on the schema the app opens.
 */
class DatabaseQueriesGateTest {

    @Test
    fun theDownloadQueueKeepsItsOrderAndSkipsAChapterAlreadyQueued() = runTest {
        val fixture = DatabaseFixture.open()
        val chapters = fixture.chapters(fixture.novel().id, 3)
        val queue = fixture.database.download_queueQueries

        chapters.forEach { queue.enqueue(it.id) }
        queue.enqueue(chapters[0].id)
        queue.setPosition(-1, chapters[2].id)

        val order = queue.getQueue().awaitAsList().map { it.chapter_id }

        assertEquals(listOf(chapters[2].id, chapters[0].id, chapters[1].id), order)

        queue.remove(listOf(chapters[0].id))

        assertEquals(2, queue.getQueue().awaitAsList().size)

        queue.clear()

        assertTrue(queue.getQueue().awaitAsList().isEmpty())
    }

    @Test
    fun aLinkJobKeepsItsStrongestReasonAndEarliestTime() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val jobs = fixture.database.link_jobQueries

        jobs.enqueue(novel.id, reason = 1, nextAt = 500)
        jobs.enqueue(novel.id, reason = 3, nextAt = 900)
        jobs.recordFailure(nextAt = 400, error = "timeout", novelId = novel.id)

        val job = jobs.getJob(novel.id).awaitAsOne()

        assertEquals(3L, job.reason)
        assertEquals(400L, job.next_at)
        assertEquals(1L, job.attempts)
        assertEquals(listOf(novel.id), jobs.getDueJobs(now = 450, limit = 10).awaitAsList().map { it.novel_id })
        assertTrue(jobs.getDueJobs(now = 300, limit = 10).awaitAsList().isEmpty())

        jobs.recordRefusal(nextAt = 9_000, refusedAt = 450, error = "unknown site", novelId = novel.id)

        assertEquals(450L, jobs.getJob(novel.id).awaitAsOne().refused_at)

        jobs.remove(novel.id)

        assertNull(jobs.getJob(novel.id).awaitAsOneOrNull())
    }

    @Test
    fun aRejectionIsReplacedByTheNewestForItsRow() = runTest {
        val rejections = DatabaseFixture.open().database.sync_rejectionQueries

        val chapter = "royalroad|/f/1|/c/2"

        rejections.upsert("chapter", chapter, "too_long", retryable = false, syncVersion = 3, at = 10)
        rejections.upsert("chapter", chapter, "unknown_source", retryable = true, syncVersion = 4, at = 20)
        rejections.upsert("novel", "royalroad|/f/1", "too_long", retryable = false, syncVersion = 1, at = 15)

        assertEquals(listOf("unknown_source", "too_long"), rejections.getRejections().awaitAsList().map { it.reason })

        rejections.remove("novel", "royalroad|/f/1")

        assertEquals(listOf(chapter), rejections.getRejections().awaitAsList().map { it.entity_key })
    }

    @Test
    fun theMetaTableHoldsOneValuePerKey() = runTest {
        val meta = DatabaseFixture.open().database.metaQueries

        meta.setValue("sync_cursor", "10")
        meta.setValue("sync_cursor", "11")

        assertEquals("11", meta.getValue("sync_cursor").awaitAsOne())

        meta.removeValue("sync_cursor")

        assertNull(meta.getValue("sync_cursor").awaitAsOneOrNull())
    }

    @Test
    fun theDirtyRowsOfEachTableAreCollectedAndClearedAtTheirVersion() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val chapter = fixture.chapters(novel.id, 1).single()
        val database = fixture.database

        ChapterRepository(fixture.handler).update(ChapterUpdate(chapter.id) { read = true })
        SyncedPreferenceRepository(fixture.handler).set("library_sort", "title")

        val dirtyChapter = database.chapterQueries.getDirtyChaptersByNovelId(novel.id).awaitAsOne()
        val dirtyPreference = database.synced_preferenceQueries.getDirtyPreferences().awaitAsOne()

        database.chapterQueries.clearDirty(chapter.id, dirtyChapter.sync_version)
        database.synced_preferenceQueries.clearDirty("library_sort", dirtyPreference.sync_version)
        database.novelQueries.clearDirty(novel.id, database.novelQueries.getDirtyNovels().awaitAsOne().sync_version)

        assertTrue(database.chapterQueries.getNovelIdsWithDirtyChapters().awaitAsList().isEmpty())
        assertTrue(database.synced_preferenceQueries.getDirtyPreferences().awaitAsList().isEmpty())
        assertTrue(database.novelQueries.getDirtyNovels().awaitAsList().isEmpty())
        assertEquals("title", SyncedPreferenceRepository(fixture.handler).get("library_sort"))
        assertEquals(mapOf("library_sort" to "title"), SyncedPreferenceRepository(fixture.handler).getAll())
    }

    @Test
    fun aMembershipRemovedLongAgoIsPurgedOnceSent() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val categories = CategoryRepository(fixture.handler)
        val memberships = NovelCategoryRepository(fixture.handler)
        val queries = fixture.database.novel_categoryQueries

        categories.insert(NewCategory("Summer", 0))

        val summer = categories.getAll().last()

        memberships.setNovelCategories(novel.id, listOf(summer.id))
        memberships.setNovelCategories(novel.id, emptyList())

        val removed = queries.getDirtyMemberships().awaitAsOne()

        assertEquals(summer.uuid, removed.uuid)
        assertFalse(removed.member)

        queries.purgeTombstones(Long.MAX_VALUE)

        assertEquals(1, queries.getMembershipsByNovelId(novel.id).awaitAsList().size)

        queries.clearDirty(novel.id, summer.id, removed.sync_version)
        queries.purgeTombstones(Long.MAX_VALUE)

        assertTrue(queries.getMembershipsByNovelId(novel.id).awaitAsList().isEmpty())
    }

    @Test
    fun theLookupsOfTheLinksAndCategoriesFindTheirRows() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val chapters = fixture.chapters(novel.id, 2)
        val database = fixture.database

        LinkRepository(fixture.handler).setNovelIds(novel.id, serverNovelId = 7, serverEditionId = 70)
        LinkRepository(fixture.handler).setChapterLinks(chapters.map { ChapterLink(it.id, 500 + it.id, null) })
        CategoryRepository(fixture.handler).insert(NewCategory("Summer", 0))

        val summer = CategoryRepository(fixture.handler).getAll().last()

        database.categoryQueries.setServerId(31, summer.uuid)

        val chapterLinks = database.chapter_linkQueries
        val highest = chapterLinks.getHighestServerChapterId(novel.id).awaitAsOne().server_chapter_id
        val byServer = chapterLinks.getLinkByServerId(500 + chapters[1].id).awaitAsOne()
        val novelLinks = database.novel_linkQueries.getLinksByServerNovel(7).awaitAsList()

        assertEquals(listOf(novel.id), novelLinks.map { it.novel_id })
        assertEquals(chapters[1].id, byServer.chapter_id)
        assertEquals(500 + chapters[1].id, highest)
        assertEquals(31L, database.categoryQueries.getCategoryByUuid(summer.uuid).awaitAsOne().server_category_id)
        assertEquals(2, database.chapterQueries.getAllChaptersByNovelId(novel.id).awaitAsList().size)
    }
}
