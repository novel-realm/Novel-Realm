package com.novelrealm.mobile.feature.settings.library

import androidx.compose.runtime.Immutable
import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.preference.library.LibraryPreferences.ChapterSwipe

/** The category a novel entering the library joins: the dialog's choice while [ask], else [defaultCategory]. */
@Immutable
data class CategoryDefault(val ask: Boolean = true, val defaultCategory: String = "")

/**
 * Mihon's global update, as the phone schedules it: the interval in hours, 0 for none, and what it skips; and whether
 * the Recents tab counts the new chapters it found.
 */
@Immutable
data class LibraryUpdateChoice(
    val intervalHours: Int = 0,
    val deviceRestrictions: Set<String> = emptySet(),
    val includedCategories: Set<String> = emptySet(),
    val excludedCategories: Set<String> = emptySet(),
    val refreshMetadata: Boolean = false,
    val novelRestrictions: Set<String> = emptySet(),
    val showUpdatesCount: Boolean = true,
)

@Immutable
data class ChapterBehavior(
    val toStart: ChapterSwipe = ChapterSwipe.ToggleBookmark,
    val toEnd: ChapterSwipe = ChapterSwipe.ToggleRead,
    val markDuplicates: Set<String> = emptySet(),
    val hideMissing: Boolean = false,
)

@Immutable
data class SettingsLibraryUiState(
    val categories: List<Category> = emptyList(),
    val categoryDefault: CategoryDefault = CategoryDefault(),
    val categorizedDisplay: Boolean = false,
    val update: LibraryUpdateChoice = LibraryUpdateChoice(),
    val behavior: ChapterBehavior = ChapterBehavior(),
)

sealed interface SettingsLibraryAction {
    /** The uuid of the category new novels join, empty for the default one, or [ASK_CATEGORY] for the dialog. */
    data class SetDefaultCategory(val choice: String) : SettingsLibraryAction

    data class SetCategorizedDisplay(val enabled: Boolean) : SettingsLibraryAction

    data class SetSwipeToStart(val swipe: ChapterSwipe) : SettingsLibraryAction

    data class SetSwipeToEnd(val swipe: ChapterSwipe) : SettingsLibraryAction

    data class SetMarkDuplicates(val choices: Set<String>) : SettingsLibraryAction

    data class SetHideMissing(val enabled: Boolean) : SettingsLibraryAction

    data class SetUpdateInterval(val hours: Int) : SettingsLibraryAction

    data class SetDeviceRestrictions(val restrictions: Set<String>) : SettingsLibraryAction

    data class SetUpdateCategories(val included: Set<String>, val excluded: Set<String>) : SettingsLibraryAction

    data class SetRefreshMetadata(val enabled: Boolean) : SettingsLibraryAction

    data class SetNovelRestrictions(val restrictions: Set<String>) : SettingsLibraryAction

    data class SetShowUpdatesCount(val enabled: Boolean) : SettingsLibraryAction
}

/** The choice of the default category that asks each time, never a uuid. */
const val ASK_CATEGORY = "ask"
