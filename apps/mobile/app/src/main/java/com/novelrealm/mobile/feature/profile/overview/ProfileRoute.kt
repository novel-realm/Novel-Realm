package com.novelrealm.mobile.feature.profile.overview

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.TracedRoute
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import com.novelrealm.mobile.core.data.account.MemberListTab
import com.novelrealm.mobile.core.ui.lifecycle.ReadAgain
import com.novelrealm.mobile.core.ui.notification.NotificationBellSpec
import kotlinx.serialization.Serializable

@Serializable
data object ProfileRoute : NavKey, TracedRoute {
    override val opening: Opening get() = Opening.Profile
}

/** A list of a member's readers to open; [known] says the viewer follows some of the member's followers. */
data class ReadersRequest(val memberId: Long, val pseudo: String, val tab: MemberListTab, val owner: Boolean,
    val known: Boolean = false)

/**
 * [onFindReaders] opens “Search for readers”. In the shell, the bar shows the shell's [bell]. A notification that leads
 * to the profile already open asks it to [readAgain].
 */
data class ProfileNavigation(
    val onOpen: (Any) -> Unit,
    val onReaders: (ReadersRequest) -> Unit,
    val onSettings: () -> Unit,
    val onCustomize: () -> Unit,
    val onNovel: (CommunityNovel) -> Unit,
    val onBack: (() -> Unit)? = null,
    val onMessage: (Long) -> Unit = {},
    val onConversation: (Long) -> Unit = {},
    val onPreview: (Long) -> Unit = {},
    val scrollToTop: Flow<Unit> = emptyFlow(),
    val onFindReaders: () -> Unit = {},
    val bell: () -> NotificationBellSpec? = { null },
    val readAgain: ReadAgain = ReadAgain.Never,
)
