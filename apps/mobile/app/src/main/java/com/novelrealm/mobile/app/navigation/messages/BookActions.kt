package com.novelrealm.mobile.app.navigation.messages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogRoute
import com.novelrealm.mobile.feature.library.category.CategoryRoute
import com.novelrealm.mobile.feature.messages.sharing.MessageCardNavigation
import com.novelrealm.mobile.feature.novel.overview.NovelRoute

/** Where the library button of a book in a message leads, by [open]. */
@Composable
internal fun messageCards(open: (NavKey) -> Unit): MessageCardNavigation = remember(open) {
    MessageCardNavigation(events = { books ->
        books.events({ open(NovelRoute(it, fromSource = false)) }, { from, to -> open(MigrateDialogRoute(from, to)) },
            { open(CategoryRoute) })
    })
}
