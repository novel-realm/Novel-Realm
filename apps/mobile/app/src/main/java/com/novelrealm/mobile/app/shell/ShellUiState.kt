package com.novelrealm.mobile.app.shell

/**
 * The count of the bell, the conversations with unread messages, the signed-in member whose avatar is the icon of
 * the Profile tab, and the new chapters and the extensions to update the badges of Recents and Explorer count.
 */
data class ShellUiState(
    val unreadCount: Long = 0L,
    val accountId: Long? = null,
    val pseudo: String? = null,
    val avatarUrl: String? = null,
    val messageUnread: Long = 0L,
    val newUpdates: Long = 0L,
    val extensionUpdates: Int = 0,
)

/**
 * The number on [tab], as Mihon's: the new chapters on « Récents », which holds its Updates, and the extensions to
 * update on Explorer, its Browse; no other tab counts.
 */
internal fun badgeCount(tab: TopLevelDestination, style: ShellBarStyle): Long = when (tab) {
    TopLevelDestination.Recents -> style.updates.coerceAtLeast(0L)
    TopLevelDestination.Explore -> style.extensions.toLong()
    else -> 0L
}
