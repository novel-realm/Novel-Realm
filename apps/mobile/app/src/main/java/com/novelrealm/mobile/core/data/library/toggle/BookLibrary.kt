package com.novelrealm.mobile.core.data.library.toggle

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.communitybook.CommunityBooks
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.data.source.browse.BrowseFavoriteRepository
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.favorite.BookLibraryAction
import com.novelrealm.mobile.core.ui.favorite.FavoriteEvents
import com.novelrealm.mobile.core.ui.favorite.FavoritePrompt
import com.novelrealm.mobile.core.ui.favorite.FavoriteQuestion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

/** Owned by the screen's ViewModel. Only a tap may look up a locator or create a local row. */
class BookLibrary(
    private val books: CommunityBooks,
    repository: BrowseFavoriteRepository,
    scope: CoroutineScope,
    private val notify: (UiText) -> Unit,
) {
    class Factory(private val books: CommunityBooks, private val repository: BrowseFavoriteRepository) {
        fun create(scope: CoroutineScope, notify: (UiText) -> Unit) = BookLibrary(books, repository, scope, notify)
    }

    private val state = MutableStateFlow(FavoritePrompt())
    val prompt = state.asStateFlow()
    val favoriteWorks = books.favoriteWorks
    private val toggles = FavoriteToggles(repository, scope) { state.value = it }

    fun action(book: CommunityNovel, works: Set<Long>?): BookLibraryAction? = when {
        works == null -> null
        book.serverNovelId in works -> BookLibraryAction.InLibrary
        else -> BookLibraryAction.Add { requestAdd(book) }
    }

    fun events(onOpenNovel: (Long) -> Unit, onMigrate: (Long, Long) -> Unit, onEditCategories: () -> Unit) =
        FavoriteEvents(
            onRemove = { (state.value.question as? FavoriteQuestion.Remove)?.let(toggles::remove) },
            onAddDuplicate = toggles::addDuplicate,
            onChoose = toggles::choose,
            onDismiss = toggles::dismiss,
            onOpenNovel = onOpenNovel,
            onMigrate = onMigrate,
            onEditCategories = onEditCategories,
        )

    private fun requestAdd(book: CommunityNovel) {
        if (state.value.question != null) return

        toggles.add {
            if (book.serverNovelId in favoriteWorks.first()) return@add null

            books.forLibrary(book).also {
                if (it == null) notify(UiText.Resource(R.string.ui_community_book_unavailable))
            }
        }
    }
}
