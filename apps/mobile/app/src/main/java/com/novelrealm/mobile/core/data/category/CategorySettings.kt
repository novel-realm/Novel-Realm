package com.novelrealm.mobile.core.data.category

import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences
import com.novelrealm.mobile.core.preference.store.Preference
import com.novelrealm.mobile.core.preference.updates.UpdatesPreferences

/**
 * Every setting that names categories, for what changes the names: a merge of two categories. A deletion needs
 * nothing, since [filterOf] and the screens leave out a category the open account no longer has.
 */
class CategorySettings(
    library: LibraryPreferences,
    download: DownloadPreferences,
    updates: UpdatesPreferences,
) {

    private val defaultCategory = library.defaultCategory

    /** The sets that named a category by its id on this phone, which another account's category may have too. */
    private val formerlyById = listOf(library.updateCategories, library.updateCategoriesExclude,
        updates.filterIncludedCategories, updates.filterExcludedCategories)

    private val sets = formerlyById + listOf(download.removeExcludeCategories, download.downloadNewChapterCategories,
        download.downloadNewChapterCategoriesExclude)

    /** The category [absorbed] became [kept], both by uuid: the settings that named it follow. */
    fun merged(absorbed: String, kept: String) {
        sets.forEach { set -> set.rename { if (it == absorbed) kept else it } }

        if (defaultCategory.get() == absorbed) defaultCategory.set(kept)
    }

    /** Names by uuid what an older version named by id, among [categories]; an id none of them has goes. */
    fun nameByUuid(categories: List<Category>) {
        val keys = categories.associate { it.id.toString() to it.settingKey }

        formerlyById.forEach { set -> set.rename { if (it.toLongOrNull() == null) it else keys[it] } }
    }
}

private fun Preference<Set<String>>.rename(name: (String) -> String?) {
    val former = get()
    val named = former.mapNotNullTo(LinkedHashSet(), name)

    if (named != former) set(named)
}
