package com.novelrealm.mobile.core.data.novel

import com.novelrealm.mobile.core.data.category.CategoryFilter
import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.chapter.ChapterListChange
import com.novelrealm.mobile.core.data.chapter.ChapterListRepository
import com.novelrealm.mobile.core.data.chapter.ChapterPosition
import com.novelrealm.mobile.core.data.chapter.ChapterRepository
import com.novelrealm.mobile.core.data.chapter.ChapterUpdate
import com.novelrealm.mobile.core.data.chapter.PositionRepository
import com.novelrealm.mobile.core.data.history.HistoryRepository
import com.novelrealm.mobile.core.data.history.HistoryUpdate
import com.novelrealm.mobile.core.data.link.ChapterLink
import com.novelrealm.mobile.core.data.link.LinkRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import kotlin.time.Instant
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val LIBRARY_QUERY = "FROM libraryView"

class LibraryRepositoryTest {

    @Test
    fun theLibraryCountsTheListedChaptersTheReadAndTheBookmarked() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel()
        val chapters = fixture.chapters(novel.id, 5)
        val chapterRepository = ChapterRepository(fixture.handler)
        val readAt = Instant.fromEpochMilliseconds(SEED_TIME.toEpochMilliseconds() + 60_000)

        chapterRepository.setRead(chapters.take(2).map { it.id }, read = true)
        chapterRepository.update(ChapterUpdate(chapters[4].id) { bookmark = true })
        HistoryRepository(fixture.handler).upsertHistory(HistoryUpdate(chapters[1].id, readAt, 1_000))
        ChapterListRepository(fixture.handler).updateFromRemote(
            ChapterListChange(removedIds = listOf(chapters[0].id), removedAt = SEED_TIME),
        )

        val entry = LibraryRepository(fixture.handler).getLibraryNovel().single()

        assertEquals(4L, entry.totalChapters)
        assertEquals(1L, entry.readCount)
        assertEquals(3L, entry.unreadCount)
        assertEquals(1L, entry.bookmarkCount)
        assertEquals(readAt, entry.lastRead)
        assertEquals(SEED_TIME, entry.chapterFetchedAt)
        assertEquals(listOf(0L), entry.categories)
    }

    @Test
    fun theLibraryHoldsTheFavoritesOnlyWithTheirCategories() = runTest {
        val fixture = DatabaseFixture.open()
        val kept = fixture.novel("Kept")
        val categories = CategoryRepository(fixture.handler)

        fixture.novel("Browsed", favorite = false)
        categories.insertAll(listOf(NewCategory("Summer", 0), NewCategory("Winter", 0)))

        val ids = categories.getAll().filterNot { it.isSystemCategory }.map { it.id }

        NovelCategoryRepository(fixture.handler).setNovelCategories(kept.id, ids)

        val library = LibraryRepository(fixture.handler)

        assertEquals(listOf(kept.id), library.getLibraryNovel().map { it.id })
        assertEquals(ids.toSet(), library.getLibraryNovel().single().categories.toSet())
        assertEquals(listOf(kept.id), library.getFavorites().map { it.id })
        assertEquals(mapOf(kept.source to 1L), library.getSourceIdWithFavoriteCount())
    }

    @Test
    fun positionAndLinkWritesNeverRunTheLibraryAgain() = runTest {
        val fixture = DatabaseFixture.open()
        val chapters = fixture.chapters(fixture.novel().id, 30)
        val positions = PositionRepository(fixture.handler)
        val links = LinkRepository(fixture.handler)

        LibraryRepository(fixture.handler).getLibraryNovelAsFlow().launchIn(backgroundScope)
        runCurrent()

        val before = fixture.driver.queriesOf(LIBRARY_QUERY)

        chapters.forEachIndexed { index, chapter ->
            positions.setPosition(chapter.id, ChapterPosition(index.toLong(), 0))
            links.setChapterLinks(listOf(ChapterLink(chapter.id, 1_000L + index, index.toLong())))
            runCurrent()
        }

        assertEquals(before, fixture.driver.queriesOf(LIBRARY_QUERY))

        ChapterRepository(fixture.handler).update(ChapterUpdate(chapters[0].id) { read = true })
        runCurrent()

        assertEquals(before + 1, fixture.driver.queriesOf(LIBRARY_QUERY))
    }

    @Test
    fun aDuplicateIsALibraryNovelWhoseTitleContainsTheOther() = runTest {
        val fixture = DatabaseFixture.open()
        val browsed = fixture.novel("River", favorite = false)
        val kept = fixture.novel("The River Song")

        fixture.chapters(kept.id, 3)
        fixture.novel("Mountain")

        val duplicates = LibraryRepository(fixture.handler).getDuplicateLibraryNovel(browsed.id, "river")

        assertEquals(listOf(kept.id to 3L), duplicates.map { it.novel.id to it.chapterCount })
    }

    @Test
    fun theUpcomingNovelsAreTheFavoritesDueAfterTheDayStarted() = runTest {
        val fixture = DatabaseFixture.open()
        val due = fixture.novel("Due")
        val novels = NovelRepository(fixture.handler)
        val tomorrow = Instant.fromEpochMilliseconds(SEED_TIME.toEpochMilliseconds() + 86_400_000)

        fixture.novel("Idle")
        novels.update(NovelUpdate(due.id) { nextUpdate = tomorrow })

        val upcoming = LibraryRepository(fixture.handler).getUpcomingNovel(SEED_TIME, setOf(0L), CategoryFilter())

        assertEquals(listOf(due.id), upcoming.map { it.id })
    }

    @Test
    fun anUpcomingNovelWhoseOnlyCategoryWasDeletedIsInTheDefaultOne() = runTest {
        val fixture = DatabaseFixture.open()
        val due = fixture.novel("Due")
        val categories = CategoryRepository(fixture.handler)

        NovelRepository(fixture.handler).update(NovelUpdate(due.id) { nextUpdate = SEED_TIME })
        categories.insert(NewCategory("Marsh", 0))

        val marsh = categories.getAll().last().id

        NovelCategoryRepository(fixture.handler).setNovelCategories(due.id, listOf(marsh))
        categories.delete(marsh)

        val library = LibraryRepository(fixture.handler)
        val inDefault = library.getUpcomingNovel(SEED_TIME, setOf(0L), CategoryFilter(included = setOf(0L)))
        val outOfDefault = library.getUpcomingNovel(SEED_TIME, setOf(0L), CategoryFilter(excluded = setOf(0L)))

        assertEquals(listOf(due.id), inDefault.map { it.id })
        assertEquals(emptyList<Long>(), outOfDefault.map { it.id })
    }

    @Test
    fun theCleanUpKeepsTheNovelsTheMemberStartedWhenAsked() = runTest {
        val fixture = DatabaseFixture.open()
        val started = fixture.novel("Started", favorite = false)
        val library = LibraryRepository(fixture.handler)

        val chapter = fixture.chapters(started.id, 1).single()
        val glanced = fixture.novel("Glanced", favorite = false)
        val kept = fixture.novel("Kept")
        val novels = NovelRepository(fixture.handler)

        PositionRepository(fixture.handler).setPosition(chapter.id, ChapterPosition(2, 0))

        assertEquals(listOf(started.id), library.getReadNovelNotInLibrary().map { it.id })

        library.deleteNonLibraryNovel(listOf(started.source), keepRead = true)

        assertNull(novels.getNovelByUrlAndSourceId(glanced.url, glanced.source))
        assertEquals(listOf(started.id), library.getReadNovelNotInLibrary().map { it.id })
        assertEquals(kept, novels.getNovelById(kept.id))
    }

    @Test
    fun theCleanUpKeepsANovelWhosePositionOrShelfHasNotLeftForTheServer() = runTest {
        val fixture = DatabaseFixture.open()
        val positioned = fixture.novel("Positioned", favorite = false)
        val shelved = fixture.novel("Shelved", favorite = false)
        val categories = CategoryRepository(fixture.handler)
        val novels = NovelRepository(fixture.handler)

        PositionRepository(fixture.handler).setPosition(fixture.chapters(positioned.id, 1).single().id,
            ChapterPosition(2, 0))
        categories.insert(NewCategory("Later", 0))
        NovelCategoryRepository(fixture.handler).setNovelCategories(shelved.id, listOf(categories.getAll().last().id))

        LibraryRepository(fixture.handler).deleteNonLibraryNovel(listOf(positioned.source), keepRead = false)

        assertEquals(listOf(positioned.id, shelved.id), listOfNotNull(
            novels.getNovelByUrlAndSourceId(positioned.url, positioned.source)?.id,
            novels.getNovelByUrlAndSourceId(shelved.url, shelved.source)?.id,
        ))
    }
}
