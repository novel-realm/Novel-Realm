package com.novelrealm.mobile.app.navigation.book

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.data.communitybook.OpenedBook
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.EntryNavigator
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute

/** A book resolved for the tap [tap], which the root opens once. */
internal data class BookTarget(val tap: Long, val book: OpenedBook)

/** The book to open next, if one was resolved, and whether the last one could not be found. */
internal data class BookOpenerUiState(val target: BookTarget? = null, val missing: Boolean = false)

internal sealed interface BookOpenerAction {
    data class Open(val book: CommunityBook) : BookOpenerAction

    data class Shown(val target: BookTarget) : BookOpenerAction

    data object MissingShown : BookOpenerAction
}

/** The local route of [book]: its novel's page, or the reader at the passage, the comment or the discussion asked. */
internal fun OpenedBook.route(): NavKey = when (this) {
    is OpenedBook.Novel -> NovelRoute(novelId, fromSource = false)
    is OpenedBook.Chapter ->
        if (openComments && block == null) ReaderRoute.discussion(chapterId, commentId)
        else ReaderRoute(chapterId, block, commentId, anchor, quoteId)
}

/** A tap on a book of the community: each tap is a new one, even on the book tapped last. */
internal class BookTap(val book: CommunityBook)

/** The last book tapped, which [BookOpenerPanel] opens. */
@Composable
internal fun rememberBookTap(): MutableState<BookTap?> = remember { mutableStateOf(null) }

/**
 * How the root opens a book of the community: [tap] is resolved off the main thread, then pushed on [stack] over the
 * screen that asked, a novel or chapter that cannot be found saying so through [notify].
 */
@Composable
internal fun BookOpenerPanel(tap: BookTap?, stack: RouteStack, notify: (String) -> Unit,
    viewModel: BookOpenerViewModel = viewModel(factory = BookOpenerViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val missing = stringResource(R.string.ui_community_book_unavailable)
    val currentNotify by rememberUpdatedState(notify)

    SideEffect(tap) {
        tap?.let { viewModel.onAction(BookOpenerAction.Open(it.book)) }
    }

    SideEffect(state.target) {
        state.target?.let { target ->
            stack.pushOnce(target.book.route())
            viewModel.onAction(BookOpenerAction.Shown(target))
        }
    }

    SideEffect(state.missing) {
        if (state.missing) {
            currentNotify(missing)
            viewModel.onAction(BookOpenerAction.MissingShown)
        }
    }
}

/** Opens [book] through [books] while this entry is the one shown, as any move of an entry. */
internal fun EntryNavigator.openBook(book: CommunityBook, books: (CommunityBook) -> Unit) = move { books(book) }
