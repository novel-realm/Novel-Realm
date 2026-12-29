package com.novelrealm.mobile.app.cardprinter

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.carddesign.toWire
import com.novelrealm.mobile.core.data.quotecard.CardRatio
import com.novelrealm.mobile.feature.explore.migratedialog.MigrateDialogRoute
import com.novelrealm.mobile.feature.library.category.CategoryRoute
import com.novelrealm.mobile.feature.messages.sharing.MessageCardNavigation
import com.novelrealm.mobile.feature.novel.overview.NovelRoute

@Composable
internal fun messageCards(preview: CardRatio? = null, open: (NavKey) -> Unit): MessageCardNavigation {
    val printer = cardPrinting()

    return remember(printer, preview, open) {
        MessageCardNavigation(printer.messagePrinter(preview), printer.printPost, previewRatio = preview?.toWire(),
            events = { books ->
                books.events({ open(NovelRoute(it, fromSource = false)) }, { from, to ->
                    open(MigrateDialogRoute(from, to))
                }, { open(CategoryRoute) })
            })
    }
}
