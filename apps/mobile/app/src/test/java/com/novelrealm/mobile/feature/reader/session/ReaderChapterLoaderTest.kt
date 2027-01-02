package com.novelrealm.mobile.feature.reader.session

import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.networkChapter
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.database.novel
import com.novelrealm.mobile.feature.reader.chapter.READER_FAMILY
import com.novelrealm.mobile.feature.reader.chapter.ReaderTestbed
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderChapterLoaderTest {

    @Test
    fun theOnlyChapterOnThePhoneIsNotLastWhenTheListFindsAnotherAfterIt() = runTest {
        val bed = ReaderTestbed.open(this, UnconfinedTestDispatcher(testScheduler))
        val loader = ReaderChapterLoader(bed.readerRepository, backgroundScope)
        val novel = bed.database.novel()
        val opened = checkNotNull(loader.chapter(bed.database.chapters(novel.id, 1).single().id))
        val next = networkChapter(novel.id, 2).copy(sourceOrder = 0)
        bed.completeList = { _, _ ->
            ChapterListRepository(bed.database.handler).updateFromRemote(ChapterListChange(added = listOf(next)))
        }

        assertFalse(loader.viewerChapters(opened).isLast)

        val listed = checkNotNull(loader.completedChapters(opened))
        val following = checkNotNull(listed.nextChapter)

        assertEquals(next.url, following.url)
        assertFalse(listed.isLast)
        assertTrue(loader.viewerChapters(opened.copy(chapter = following)).isLast)
    }

    @Test
    fun aTranslationUsesTheListingLanguageAndSharesTheFamilyDownload() = runTest {
        val bed = ReaderTestbed.open(this, UnconfinedTestDispatcher(testScheduler))
        val handler = bed.database.handler
        val loader = ReaderChapterLoader(bed.readerRepository, backgroundScope)

        handler.write { database.sourceQueries.upsert(2, "french", READER_FAMILY, "Translation", "fr", true) }

        val novel = NovelRepository(handler).insertNetworkNovel(listOf(networkNovel().copy(variant = 2))).single()
        val chapter = checkNotNull(loader.chapter(bed.database.chapters(novel.id, 1).single().id))

        assertEquals("fr", chapter.language)
        assertEquals(READER_FAMILY, loader.request(chapter).chapter.familyKey)
    }

    @Test
    fun aChapterTheSiteRemovedLeadsToTheOnesAroundItAndTheyLeadBackToIt() = runTest {
        val bed = ReaderTestbed.open(this, UnconfinedTestDispatcher(testScheduler))
        // In the reader's order: the site lists the newest first
        val ids = bed.database.chapters(bed.database.novel().id, 3).sortedByDescending { it.sourceOrder }.map { it.id }
        val loader = ReaderChapterLoader(bed.readerRepository, backgroundScope)

        ChapterListRepository(bed.database.handler)
            .updateFromRemote(ChapterListChange(removedIds = listOf(ids[1]), removedAt = SEED_TIME))

        val removed = loader.viewerChapters(checkNotNull(loader.chapter(ids[1])))
        val next = loader.viewerChapters(checkNotNull(loader.chapter(ids[2])))

        assertEquals(listOf(ids[0], ids[1], ids[2]),
            listOf(removed.prevChapter?.id, removed.currChapter.id, removed.nextChapter?.id))
        assertEquals(ids[1], next.prevChapter?.id)
    }

    @Test
    fun theReaderGoesThroughARemovedChapterWhileItIsDownloadedAndTheSiteHasNoOtherOfItsNumber() = runTest {
        val bed = ReaderTestbed.open(this, UnconfinedTestDispatcher(testScheduler))
        val novel = bed.database.novel()
        val rows = bed.database.chapters(novel.id, 4).sortedByDescending { it.sourceOrder }
        val twin = networkChapter(novel.id, 2).copy(url = "/moved/2")

        ChapterListRepository(bed.database.handler).updateFromRemote(ChapterListChange(added = listOf(twin),
            removedIds = rows.drop(1).map { it.id }, removedAt = SEED_TIME))
        // Two of the removed ones are downloaded, and the site lists another of the number of the second
        listOf(rows[1], rows[2]).forEach { bed.download(novel.url, it.url, "A text") }

        val loader = ReaderChapterLoader(bed.readerRepository, backgroundScope)

        loader.viewerChapters(checkNotNull(loader.chapter(rows[0].id)))

        assertEquals(listOf(rows[0].url, rows[1].url, "/moved/2"), loader.chapters.map { it.url })
    }

    @Test
    fun theNextChapterPreparedAheadIsUnattendedAndTheOneOpenedIsNot() = runTest {
        val bed = ReaderTestbed.open(this, UnconfinedTestDispatcher(testScheduler))
        val loader = ReaderChapterLoader(bed.readerRepository, backgroundScope)
        val novel = bed.database.novel()
        val (read, next) = bed.database.chapters(novel.id, 2)

        loader.load(loader.request(checkNotNull(loader.chapter(read.id))))
        loader.preload(novel, next)
        runCurrent()

        assertEquals(listOf(read.url, next.url), bed.source.read)
        assertEquals(listOf(next.url), bed.source.unattended)
    }
}
