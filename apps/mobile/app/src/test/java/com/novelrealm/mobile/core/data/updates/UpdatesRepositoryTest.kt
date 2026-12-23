package com.novelrealm.mobile.core.data.updates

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
import com.novelrealm.mobile.core.data.novel.LibraryRepository
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.SEED_TIME
import com.novelrealm.mobile.core.database.chapters
import com.novelrealm.mobile.core.database.novel
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

private val BEFORE: Instant = SEED_TIME - 1.minutes

class UpdatesRepositoryTest {

    private suspend fun UpdatesRepository.ids(filter: UpdatesFilter = UpdatesFilter(), limit: Long = 100) =
        subscribeAll(BEFORE, limit, filter).first().map { it.chapterId }

    @Test
    fun theUpdatesAreTheListedChaptersOfTheLibraryNewestFirst() = runTest {
        val fixture = DatabaseFixture.open()
        val kept = fixture.novel("Kept")
        val older = fixture.chapters(kept.id, 2, fetchedAt = SEED_TIME)
        val newer = fixture.chapters(fixture.novel("Newer").id, 1, fetchedAt = SEED_TIME + 1.minutes)
        val repository = UpdatesRepository(fixture.handler)

        fixture.chapters(fixture.novel("Browsed", favorite = false).id, 1)
        ChapterListRepository(fixture.handler).updateFromRemote(
            ChapterListChange(removedIds = listOf(older[1].id), removedAt = SEED_TIME),
        )

        assertEquals(listOf(newer[0].id, older[0].id), repository.ids())
        assertEquals(listOf(1.0, 1.0), repository.subscribeAll(BEFORE, 10, UpdatesFilter()).first()
            .map { it.chapterNumber })
        assertEquals(listOf(newer[0].id), repository.ids(limit = 1))
        assertEquals(emptyList<Long>(), repository.subscribeAll(SEED_TIME + 1.minutes, 10, UpdatesFilter()).first())
    }

    @Test
    fun theFiltersKeepTheReadTheStartedAndTheBookmarkedChapters() = runTest {
        val fixture = DatabaseFixture.open()
        val (read, started, bookmarked, untouched) = fixture.chapters(fixture.novel().id, 4)
        val chapters = ChapterRepository(fixture.handler)
        val repository = UpdatesRepository(fixture.handler)

        chapters.update(ChapterUpdate(read.id) { this.read = true })
        chapters.update(ChapterUpdate(bookmarked.id) { bookmark = true })
        PositionRepository(fixture.handler).setPosition(started.id, ChapterPosition(3, 0))

        assertEquals(setOf(read.id), repository.ids(UpdatesFilter(read = true)).toSet())
        assertEquals(setOf(started.id), repository.ids(UpdatesFilter(started = true)).toSet())
        assertEquals(setOf(bookmarked.id, untouched.id), repository.ids(UpdatesFilter(started = false)).toSet())
        assertEquals(setOf(bookmarked.id), repository.ids(UpdatesFilter(bookmarked = true)).toSet())
        assertEquals(setOf(read.id), repository.awaitWithRead(true, BEFORE, 10).map { it.chapterId }.toSet())
        assertEquals(3, repository.subscribeWithRead(false, BEFORE, 10).first().size)
    }

    @Test
    fun theCategoriesOfTheTabIncludeAndExcludeNovels() = runTest {
        val fixture = DatabaseFixture.open()
        val filed = fixture.novel("Filed")
        val loose = fixture.novel("Loose")
        val categories = CategoryRepository(fixture.handler)
        val repository = UpdatesRepository(fixture.handler)

        categories.insert(NewCategory("Summer", 0))

        val summer = categories.getAll().last().id
        val filedChapter = fixture.chapters(filed.id, 1).single().id
        val looseChapter = fixture.chapters(loose.id, 1).single().id

        NovelCategoryRepository(fixture.handler).setNovelCategories(filed.id, listOf(summer))

        val inSummer = UpdatesFilter(categories = CategoryFilter(included = setOf(summer)))
        val inNone = UpdatesFilter(categories = CategoryFilter(included = setOf(0L)))
        val outOfSummer = UpdatesFilter(categories = CategoryFilter(excluded = setOf(summer)))

        assertEquals(listOf(filedChapter), repository.ids(inSummer))
        assertEquals(listOf(looseChapter), repository.ids(inNone))
        assertEquals(listOf(looseChapter), repository.ids(outOfSummer))
    }

    @Test
    fun aNovelWhoseOnlyCategoryWasDeletedIsInTheDefaultOneAsInTheLibrary() = runTest {
        val fixture = DatabaseFixture.open()
        val novel = fixture.novel("Filed")
        val chapter = fixture.chapters(novel.id, 1).single().id
        val categories = CategoryRepository(fixture.handler)
        val repository = UpdatesRepository(fixture.handler)
        val inDefault = UpdatesFilter(categories = CategoryFilter(included = setOf(0L)))
        val outOfDefault = UpdatesFilter(categories = CategoryFilter(excluded = setOf(0L)))

        categories.insert(NewCategory("Marsh", 0))

        val marsh = categories.getAll().last().id

        NovelCategoryRepository(fixture.handler).setNovelCategories(novel.id, listOf(marsh))

        assertEquals(emptyList<Long>(), repository.ids(inDefault))
        assertEquals(listOf(chapter), repository.ids(outOfDefault))

        categories.delete(marsh)

        assertEquals(listOf(0L), LibraryRepository(fixture.handler).getLibraryNovel().single().categories)
        assertEquals(listOf(chapter), repository.ids(inDefault))
        assertEquals(emptyList<Long>(), repository.ids(outOfDefault))
    }
}
