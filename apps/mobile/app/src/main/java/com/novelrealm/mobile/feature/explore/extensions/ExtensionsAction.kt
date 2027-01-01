package com.novelrealm.mobile.feature.explore.extensions

sealed interface ExtensionsAction {

    /** The search of the bar, null once it closes. */
    data class Search(val query: String?) : ExtensionsAction

    /** Adds an extension, updates it, or tries again after a failure, as Mihon's one install. */
    data class Add(val key: String) : ExtensionsAction

    /** Stops the installation or the update of an extension. */
    data class Cancel(val key: String) : ExtensionsAction

    /** Updates every extension of the first group, those the search left out excepted, as Mihon. */
    data object UpdateAll : ExtensionsAction

    /** Mihon's long press of an installed extension: it is removed at once, as from its details. */
    data class Remove(val key: String) : ExtensionsAction

    data object Refresh : ExtensionsAction

    data class NoticeShown(val id: String) : ExtensionsAction
}
