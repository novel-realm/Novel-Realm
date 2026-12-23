package com.novelrealm.mobile.core.data.updates

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.category.filterOf
import com.novelrealm.mobile.core.preference.checkbox.TriStateFilter
import com.novelrealm.mobile.core.preference.updates.UpdatesPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** The filters the member set on Updates, among [categories], those of the open account. */
class UpdatesFilters(preferences: UpdatesPreferences, categories: Flow<List<Category>>) {

    /** What the database keeps of the updates. */
    val rows: Flow<UpdatesFilter> = combine(
        combine(preferences.filterUnread.changes(), preferences.filterStarted.changes(),
            preferences.filterBookmarked.changes(), ::Triple),
        preferences.filterIncludedCategories.changes(),
        preferences.filterExcludedCategories.changes(),
        categories,
    ) { (unread, started, bookmarked), included, excluded, shelves ->
        UpdatesFilter(read = unread.toBooleanOrNull()?.not(), started = started.toBooleanOrNull(),
            bookmarked = bookmarked.toBooleanOrNull(), categories = shelves.filterOf(included, excluded))
    }.distinctUntilChanged()

    /** Whether the chapter is downloaded, which the downloads know and the database does not. */
    val downloaded: Flow<TriStateFilter> = preferences.filterDownloaded.changes().distinctUntilChanged()
}
