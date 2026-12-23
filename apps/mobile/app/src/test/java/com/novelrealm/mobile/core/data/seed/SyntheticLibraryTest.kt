package com.novelrealm.mobile.core.data.seed

import app.cash.sqldelight.async.coroutines.awaitAsOne
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import com.novelrealm.mobile.core.data.syncbatch.BatchHeader
import com.novelrealm.mobile.core.data.syncbatch.SyncCollector
import com.novelrealm.mobile.core.database.DatabaseFixture
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okio.ByteString.Companion.encodeUtf8
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DEVICE_ID = "00000000-0000-4000-8000-000000000001"

@OptIn(ExperimentalCoroutinesApi::class)
class SyntheticLibraryTest {

    private val downloads: File = Files.createTempDirectory("downloads").toFile()

    private fun DatabaseFixture.library(): SyntheticLibrary {
        val shelves = SeedShelves(SourceRepository(handler), CategoryRepository(handler), NovelRepository(handler),
            NovelCategoryRepository(handler))
        val reading = SeedReading(ChapterListRepository(handler), ChapterRepository(handler),
            HistoryRepository(handler))

        return SyntheticLibrary(SeedStores(shelves, reading, downloads), log = {}, io = UnconfinedTestDispatcher())
    }

    @Test
    fun theLibraryHoldsEveryNovelInFiveShelvesWithPartReadAndItsHistory() = runTest {
        val fixture = DatabaseFixture.open()

        assertEquals(6, fixture.library().run(SeedSize(novels = 6, chapters = 40)))

        val favorites = LibraryRepository(fixture.handler).getFavorites()
        val history = HistoryRepository(fixture.handler).getHistory("").first()
        val second = favorites.single { it.title == "Seed novel 1" }
        val read = ChapterRepository(fixture.handler).getChaptersByNovelId(second.id).count { it.read }

        assertEquals(6, favorites.size)
        assertEquals(5, CategoryRepository(fixture.handler).getAll().count { it.name.startsWith("Seed ") })
        assertEquals(37, read)
        assertEquals(5, history.size)
    }

    @Test
    fun eachNovelHasTheTextsOfItsLastChapterReadAndOfTheNextOne() = runTest {
        val fixture = DatabaseFixture.open()

        fixture.library().run(SeedSize(novels = 2, chapters = 40))

        val folder = File(File(downloads, SEED_SOURCE), "/seed/1".encodeUtf8().sha1().hex())
        val texts = listOf(37, 38).map { File(folder, "/seed/1/$it".encodeUtf8().sha1().hex() + ".txt") }

        assertTrue(texts.all(File::isFile))
        assertTrue(texts.first().readText().startsWith("Chapter 37\n"))
    }

    @Test
    fun aLibraryMadeUpBeforeIsLeftAsItIs() = runTest {
        val fixture = DatabaseFixture.open()

        fixture.library().run(SeedSize(novels = 2, chapters = 10))

        assertEquals(0, fixture.library().run(SeedSize(novels = 2, chapters = 10)))
        assertEquals(2, LibraryRepository(fixture.handler).getFavorites().size)
    }

    @Test
    fun theMadeUpLibraryNeverLeavesForTheAccount() = runTest {
        val fixture = DatabaseFixture.open()

        fixture.library().run(SeedSize(novels = 2, chapters = 10))

        val header = BatchHeader(1, DEVICE_ID, null, null)
        val batch = fixture.handler.await { SyncCollector().collect(this, header) }

        assertEquals(listOf(0, 0, 0), listOf(batch.request.novels.size, batch.request.novels.sumOf { it.chapters.size },
            batch.request.categories.size))
        assertEquals(0L, fixture.handler.await { sync_statusQueries.countUnsent().awaitAsOne() }.pending)
    }

    @Test
    fun aShelfOfTheMemberStillLeavesBesideTheSeedsShelves() = runTest {
        val fixture = DatabaseFixture.open()

        fixture.library().run(SeedSize(novels = 2, chapters = 10))
        CategoryRepository(fixture.handler).insert(NewCategory("Seed 1", 0))

        val header = BatchHeader(1, DEVICE_ID, null, null)
        val batch = fixture.handler.await { SyncCollector().collect(this, header) }

        assertEquals(listOf<String?>("Seed 1"), batch.request.categories.map { it.name?.value })
    }
}

