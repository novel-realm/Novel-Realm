package com.novelrealm.mobile.app.navigation.reader

import androidx.compose.runtime.State
import androidx.compose.runtime.rememberCoroutineScope
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.attachment.attachmentSources
import com.novelrealm.mobile.app.navigation.book.openBook
import com.novelrealm.mobile.app.reaction.ReactionPalettePanel
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.data.sendto.SendItem
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.feature.card.CardRoute
import com.novelrealm.mobile.feature.forge.editor.ForgeRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderNavigation
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderScreen
import com.novelrealm.mobile.feature.webview.page.WebViewRoute
import kotlinx.coroutines.launch

/**
 * The reader, on a chapter of the phone's database: what its community opens, a member or the forge of a card, the page
 * of the chapter on its site, and the chapter of another quote of the member, which [books] resolves.
 * [ReaderInputs.sending] opens the sheet of a message over it.
 */
internal fun EntryProviderScope<NavKey>.readerDestinations(
    stack: RouteStack,
    inputs: State<ReaderInputs>,
    books: (CommunityBook) -> Unit,
) {
    screen<ReaderRoute>(stack) { nav ->
        val scope = rememberCoroutineScope()
        val sources = attachmentSources()

        ReactionPalettePanel { palette ->
            ReaderScreen(
                appearance = inputs.value.appearance,
                navigation = ReaderNavigation(
                    palette = palette,
                    onBack = nav.back,
                    onOpenUser = { nav.navigate(PublicProfileRoute(it)) },
                    onCreateCard = { nav.navigate(ForgeRoute.from(it, grows = true)) },
                    onOpenCard = { nav.navigate(CardRoute.of(listOf(it))) },
                    onSendTo = { inputs.value.sending.send(SendItem.Share(it)) },
                    onShareQuote = { source -> scope.launch { inputs.value.sending.share(sources.latest(source)) } },
                    attachments = inputs.value.attachments,
                    onOpenChapter = { nav.openBook(it, books) },
                    onOpenNovel = { nav.move { openNovelRead(it) } },
                    onOpenWebView = { url, sourceId -> nav.navigate(WebViewRoute(url, sourceId = sourceId)) },
                ),
            )
        }
    }
}

/** The page of the novel [id] being read: the one the reader opened from when it stands just under, else a new one. */
internal fun RouteStack.openNovelRead(id: Long) {
    val under = routes.getOrNull(routes.lastIndex - 1) as? NovelRoute

    if (under?.novelId == id) pop() else push(NovelRoute(id, fromSource = false))
}
