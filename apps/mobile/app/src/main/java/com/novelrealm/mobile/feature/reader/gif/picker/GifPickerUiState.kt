package com.novelrealm.mobile.feature.reader.gif.picker

import androidx.compose.runtime.Immutable
import com.novelrealm.client.model.GifResponse
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.gif.GifFavoriteSet
import com.novelrealm.mobile.core.ui.paging.NextPage

enum class GifPickerContent { LOADING, ERROR, EMPTY, NO_FAVORITES, GRID }

/**
 * The GIF picker: the GIFs of the chosen [shelf] or the results of the typed [query], paged by the [nextPage]
 * cursor of the server, and the member's favourites, kept by the server and cached on the device. A typed query
 * deselects the chips. [notice] says why the server refused a favourite, which was undone.
 */
@Immutable
data class GifPickerUiState(
    val query: String = "",
    val shelf: GifShelf = GifShelf.TRENDING,
    val results: List<GifResponse> = emptyList(),
    val nextPage: NextPage = NextPage(),
    val loading: Boolean = false,
    val error: UiText? = null,
    val favorites: List<GifResponse> = emptyList(),
    val notice: UiText? = null,
) {
    private val favoriteSet = GifFavoriteSet(favorites)

    val searching: Boolean get() = query.isNotBlank()

    /** The chip shown as chosen; none while the reader types. */
    val selectedShelf: GifShelf? get() = shelf.takeUnless { searching }

    val showingFavorites: Boolean get() = selectedShelf == GifShelf.FAVORITES

    /** What the server is asked: the typed query, the term of a quick search, or nothing for the trending GIFs. */
    val searchTerm: String get() = if (searching) query.trim() else shelf.term

    val shownGifs: List<GifResponse> get() = if (showingFavorites) favorites else results

    val canLoadMore: Boolean get() = !showingFavorites && !loading && nextPage.canStart()

    val content: GifPickerContent
        get() = when {
            showingFavorites -> if (favorites.isEmpty()) GifPickerContent.NO_FAVORITES else GifPickerContent.GRID
            loading -> GifPickerContent.LOADING
            error != null -> GifPickerContent.ERROR
            results.isEmpty() -> GifPickerContent.EMPTY
            else -> GifPickerContent.GRID
        }

    fun isFavorite(gif: GifResponse): Boolean = gif in favoriteSet

    /**
     * What the page of [page] shows in the pager of the shelves: this state on the page of the chosen shelf. A page a
     * swipe only uncovers shows what that shelf will show once chosen: the favourites at once, the others loading.
     */
    fun pageOf(page: GifShelf): GifPickerUiState =
        if (page == selectedShelf) {
            this
        } else {
            copy(query = "", shelf = page, results = emptyList(), nextPage = NextPage(),
                loading = true, error = null)
        }
}
