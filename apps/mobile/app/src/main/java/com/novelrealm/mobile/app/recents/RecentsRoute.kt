package com.novelrealm.mobile.app.recents

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.designsystem.pager.NrPageBar
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.Serializable

@Serializable
data object RecentsRoute : NavKey

/**
 * The shell's request of a new tap on « Récents », which reaches the page shown, and the bell of its bar.
 * [newChapters] is true while a notification asks for « Nouveautés », and [onNewChapters] answers it once shown.
 */
data class RecentsNavigation(
    val reselect: Flow<Unit> = emptyFlow(),
    val bell: () -> NotificationBellSpec? = { null },
    val newChapters: Boolean = false,
    val onNewChapters: () -> Unit = {},
)

/**
 * What a page of « Récents » receives from the screen: the shell's request of a new tap on the tab while the page is
 * shown, where it hands the bar its actions and its mode, and whether it is the page the pager settled on.
 */
data class RecentsPage(
    val reselect: Flow<Unit>,
    val onBar: (NrPageBar) -> Unit,
    val shown: () -> Boolean,
)
