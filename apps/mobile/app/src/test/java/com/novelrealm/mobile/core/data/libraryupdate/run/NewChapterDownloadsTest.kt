package com.novelrealm.mobile.core.data.libraryupdate.run

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.libraryupdate.chapterOf
import com.novelrealm.mobile.core.data.libraryupdate.libraryNovel
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.store.InMemoryPreferenceStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class NewChapterDownloadsTest {
    private val default = Category(Category.UNCATEGORIZED_ID, "", "", -1, 0)
    private val summer = Category(1, "0b6c2f0e-6f0a-4d0e-9a51-0d8a3f6f1c11", "Summer", 0, 0)
    private val winter = Category(2, "9d1f7a52-3c5b-4b7e-8f60-2e4c7b9a1d22", "Winter", 1, 0)
    private val account = listOf(default, summer, winter)
    private val found = listOf(chapterOf(1, 10))
    private val preferences = DownloadPreferences(InMemoryPreferenceStore()).apply { downloadNewChapters.set(true) }

    private suspend fun chosenOn(vararg shelves: Category): List<Chapter> =
        NewChapterDownloads(preferences, { account }, { shelves.toList() }, { emptyList() })
            .await(libraryNovel(1), found)

    private fun choose(included: List<Category> = emptyList(), excluded: List<Category> = emptyList()) {
        preferences.downloadNewChapterCategories.set(included.map { it.settingKey }.toSet())
        preferences.downloadNewChapterCategoriesExclude.set(excluded.map { it.settingKey }.toSet())
    }

    @Test
    fun withoutAChosenShelfEveryNovelDownloads() = runTest {
        assertEquals(found, chosenOn(summer))
        assertEquals(found, chosenOn())
    }

    @Test
    fun anIncludedShelfDownloadsItsNovelsAlone() = runTest {
        choose(included = listOf(summer))

        assertEquals(found, chosenOn(summer, winter))
        assertEquals(emptyList<Chapter>(), chosenOn(winter))
        assertEquals(emptyList<Chapter>(), chosenOn())
    }

    @Test
    fun anExcludedShelfWinsOverAnIncludedOne() = runTest {
        choose(included = listOf(summer), excluded = listOf(winter))

        assertEquals(found, chosenOn(summer))
        assertEquals(emptyList<Chapter>(), chosenOn(summer, winter))
    }

    @Test
    fun aShelfDeletedSinceChoosesNothing() = runTest {
        choose(included = listOf(summer.copy(uuid = "4c0d8e2f-1a6b-4f3e-9d7c-8b5a2e1f0c44")))

        assertEquals(found, chosenOn(winter))
    }

    @Test
    fun theDefaultShelfIsTheOneOfTheNovelsOnNone() = runTest {
        choose(included = listOf(default))

        assertEquals(found, chosenOn())
        assertEquals(emptyList<Chapter>(), chosenOn(summer))
    }
}
