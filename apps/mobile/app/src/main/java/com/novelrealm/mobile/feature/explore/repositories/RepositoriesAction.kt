package com.novelrealm.mobile.feature.explore.repositories

sealed interface RepositoriesAction {

    data class ShowDialog(val dialog: RepositoryDialog) : RepositoriesAction

    /** Closes the dialog, and gives up on the link being read. */
    data object DismissDialog : RepositoriesAction

    /** Reads the list at [link] and adds its repository, or says in the dialog why it cannot. */
    data class Add(val link: String) : RepositoriesAction

    data class Remove(val key: String) : RepositoriesAction

    data object Refresh : RepositoriesAction

    data class NoticeShown(val id: String) : RepositoriesAction
}
