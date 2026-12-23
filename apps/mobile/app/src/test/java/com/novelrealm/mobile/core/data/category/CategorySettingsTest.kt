package com.novelrealm.mobile.core.data.category

import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.store.AndroidPreferenceStore
import com.novelrealm.mobile.core.preference.updates.UpdatesPreferences
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private val default = Category(Category.UNCATEGORIZED_ID, "", "", -1, 0)
private val summer = Category(1, "0b6c2f0e-6f0a-4d0e-9a51-0d8a3f6f1c11", "Summer", 0, 0)
private val winter = Category(2, "9d1f7a52-3c5b-4b7e-8f60-2e4c7b9a1d22", "Winter", 1, 0)

/** The first category the other account of the phone made: it has the id of [summer]. */
private val thrillers = Category(1, "5e2a8b14-7f3d-4c6a-b0e9-6d1c9f8e7a33", "Thrillers", 0, 0)

class CategorySettingsTest {

    private val storage = InMemorySharedPreferences()
    private val store = AndroidPreferenceStore(storage)
    private val library = LibraryPreferences(store)
    private val download = DownloadPreferences(store)
    private val updates = UpdatesPreferences(store)
    private val settings = CategorySettings(library, download, updates)

    @Test
    fun aCategoryTheAccountDoesNotHaveFiltersNothing() {
        val chosen = setOf(summer.settingKey)

        assertEquals(CategoryFilter(included = setOf(1L)), listOf(default, summer).filterOf(chosen, emptySet()))
        assertFalse(listOf(default, winter).filterOf(chosen, emptySet()).isActive)
        assertFalse(listOf(default, thrillers).filterOf(emptySet(), chosen).isActive)
    }

    @Test
    fun aNovelInNoCategoryIsInTheDefaultOne() {
        assertTrue(CategoryFilter(included = setOf(0L)).accepts(emptyList()))
        assertFalse(CategoryFilter(excluded = setOf(0L)).accepts(emptyList()))
        assertFalse(CategoryFilter(included = setOf(1L, 2L), excluded = setOf(2L)).accepts(listOf(1L, 2L)))
    }

    @Test
    fun everySettingFollowsACategoryMergedIntoAnother() {
        val sets = listOf(library.updateCategories, library.updateCategoriesExclude, updates.filterIncludedCategories,
            updates.filterExcludedCategories, download.removeExcludeCategories, download.downloadNewChapterCategories,
            download.downloadNewChapterCategoriesExclude)

        sets.forEach { it.set(setOf("0", summer.uuid)) }
        library.defaultCategory.set(summer.uuid)
        settings.merged(absorbed = summer.uuid, kept = winter.uuid)

        assertEquals(sets.map { setOf("0", winter.uuid) }, sets.map { it.get() })
        assertEquals(winter.uuid, library.defaultCategory.get())
    }

    @Test
    fun theIdsOfAnOlderVersionBecomeTheUuidsOfTheOpenAccountOnce() {
        storage.edit().putString("pref_filter_updates_included_categories", "1,0,9").apply()
        library.updateCategories.set(setOf("2", "9"))
        library.updateCategoriesExclude.set(setOf("0"))

        settings.nameByUuid(listOf(default, summer, winter))
        settings.nameByUuid(listOf(default, thrillers))

        assertEquals(setOf(summer.uuid, "0"), updates.filterIncludedCategories.get())
        assertEquals(setOf(winter.uuid), library.updateCategories.get())
        assertEquals(setOf("0"), library.updateCategoriesExclude.get())
    }
}
