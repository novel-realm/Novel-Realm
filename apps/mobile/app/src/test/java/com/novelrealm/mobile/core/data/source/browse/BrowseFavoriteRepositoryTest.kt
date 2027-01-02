package com.novelrealm.mobile.core.data.source.browse

import com.novelrealm.mobile.core.data.category.CategoryRepository
import com.novelrealm.mobile.core.data.category.NewCategory
import com.novelrealm.mobile.core.data.category.NovelCategoryRepository
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.registry.rows
import com.novelrealm.mobile.core.database.DatabaseFixture
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.core.preference.chapter.ChapterSettings
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val COVER = "https://alpha.example.org/covers/river.jpg"

class BrowseFavoriteRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var rows: BrowseRowsFixture

    private suspend fun TestScope.repository(): BrowseFavoriteRepository {
        rows = BrowseRowsFixture(DatabaseFixture.open(), folder.newFolder("covers"))

        return BrowseFavoriteRepository(rows.favorites, StandardTestDispatcher(testScheduler))
    }

    private suspend fun listed(title: String = "A River", url: String = "/river", sourceId: Long = 1): Novel =
        rows.browsed.networkToLocalNovel(networkNovel(title, sourceId, url).copy(thumbnailUrl = COVER))

    private suspend fun row(novel: Novel): Novel = rows.novels.getNovelById(novel.id)

    @Test
    fun aNovelJoinsTheLibraryWithTheDefaultChapterFlags() = runTest {
        val repository = repository()
        val novel = listed()

        rows.preferences.sortChapterBySourceOrNumber.set(ChapterSettings.CHAPTER_SORTING_NUMBER)

        assertEquals(FavoriteOutcome.Added, repository.toggle(novel))
        assertTrue(row(novel).favorite)
        assertEquals(ChapterSettings.CHAPTER_SORTING_NUMBER,
            row(novel).chapterFlags and ChapterSettings.CHAPTER_SORTING_MASK)
    }

    @Test
    fun aNovelAsksForItsServerIdsWhenItJoinsTheLibraryAndNotWhenItLeaves() = runTest {
        val repository = repository()
        val novel = listed()

        repository.toggle(novel)
        repository.toggle(row(novel))

        assertEquals(listOf(novel.id), rows.linkRequests)
    }

    @Test
    fun aNovelLeavesTheLibraryWithItsCoverFile() = runTest {
        val repository = repository()

        repository.toggle(listed())

        val kept = row(listed())
        val file = checkNotNull(rows.coverCache.getCoverFile(COVER)).also { it.writeText("cover") }

        assertEquals(FavoriteOutcome.Removed, repository.toggle(kept))

        assertFalse(row(kept).favorite)
        assertFalse(file.exists())
    }

    @Test
    fun aDuplicateNamesItsSourceAndCanBeAddedAnyway() = runTest {
        val repository = repository()
        val site = SiteDefinition(schema = 1, revision = 1, minAppEngine = 1, key = "beta", name = "Beta",
            language = "en", baseUrl = "https://beta.example.org", kotlin = "Beta")

        rows.sources.store(ExtensionCatalog.EMPTY.copy(revision = 1, sites = listOf(site)).rows())
        repository.toggle(listed(url = "/kept", sourceId = HttpSource.generateId("beta")))

        val novel = listed(url = "/other")
        val asked = repository.toggle(novel) as FavoriteOutcome.Duplicates
        val source = repository.sourceOf(asked.duplicates.single().novel)

        assertEquals("Beta" to true, source?.name to source?.installed)
        assertFalse(row(novel).favorite)
        assertEquals(FavoriteOutcome.Added, repository.addDuplicate(novel))
        assertTrue(row(novel).favorite)
    }

    @Test
    fun withCategoriesTheMemberChoosesWhereTheNovelGoes() = runTest {
        val repository = repository()
        val categories = CategoryRepository(rows.fixture.handler)

        categories.insertAll(listOf(NewCategory("Summer", 0), NewCategory("Winter", 0)))

        val winter = categories.getAll().single { it.name == "Winter" }
        val novel = listed()
        val asked = repository.toggle(novel) as FavoriteOutcome.AskCategories

        repository.addTo(novel, listOf(winter.id))

        assertEquals(setOf("Summer", "Winter"), asked.selection.map { it.value.name }.toSet())
        assertTrue(row(novel).favorite)
        assertEquals(listOf(winter.id),
            NovelCategoryRepository(rows.fixture.handler).getCategoriesByNovelId(novel.id).map { it.id })
    }
}
