package com.novelrealm.mobile.feature.history.overview

import com.novelrealm.mobile.core.designsystem.pager.NrPageBar
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** Where History leads, and what the screen that holds it hands it. */
data class HistoryNavigation(
    val onOpenNovel: (novelId: Long) -> Unit,
    val onOpenChapter: (chapterId: Long) -> Unit,
    /** The screen of the categories, which the choice of a novel's categories offers to edit. */
    val onOpenCategories: () -> Unit = {},
    /** The migration of a novel of the library to the one read, which a duplicate offers. */
    val onMigrate: (fromNovelId: Long, toNovelId: Long) -> Unit = { _, _ -> },
    /** A new tap on the tab while History is shown, which resumes the next chapter to read, as in Mihon. */
    val reselect: Flow<Unit> = emptyFlow(),
    /** Receives this list's part of the bar of the screen that holds it: search and clearing, or the open search. */
    val onBar: (NrPageBar) -> Unit = {},
    /** The bell the open search shows, as the bar it replaces does. */
    val bell: () -> NotificationBellSpec? = { null },
)
