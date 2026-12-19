package com.novelrealm.mobile.feature.reader.gif.picker

import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.paging.NextPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val CAT = gif(id = "cat")
private val DOG = gif(id = "dog")

class GifPickerUiStateTest {

    @Test
    fun theFavoritesChipShowsTheFavoritesWithoutPaging() {
        val state = GifPickerUiState(
            shelf = GifShelf.FAVORITES,
            results = listOf(CAT),
            nextPage = NextPage("2"),
            favorites = listOf(DOG),
        )

        assertTrue(state.showingFavorites)
        assertEquals(listOf(DOG), state.shownGifs)
        assertFalse(state.canLoadMore)
        assertEquals(GifPickerContent.GRID, state.content)
    }

    @Test
    fun typingDeselectsTheChipsAndSearchesTheQuery() {
        val state = GifPickerUiState(query = " chat ", shelf = GifShelf.FAVORITES, results = listOf(CAT),
            favorites = listOf(DOG))

        assertNull(state.selectedShelf)
        assertFalse(state.showingFavorites)
        assertEquals("chat", state.searchTerm)
        assertEquals(listOf(CAT), state.shownGifs)
    }

    @Test
    fun aQuickSearchChipSearchesItsTermAndTheTrendingChipNothing() {
        assertEquals("lol", GifPickerUiState(shelf = GifShelf.LOL).searchTerm)
        assertEquals(GifShelf.LOL, GifPickerUiState(shelf = GifShelf.LOL).selectedShelf)
        assertEquals("", GifPickerUiState().searchTerm)
    }

    @Test
    fun loadingAndErrorsOnlyCoverTheServerResults() {
        assertEquals(GifPickerContent.LOADING, GifPickerUiState(loading = true).content)
        assertEquals(GifPickerContent.ERROR, GifPickerUiState(error = UiText.Raw("hors ligne")).content)
        assertEquals(GifPickerContent.EMPTY, GifPickerUiState(query = "zzz").content)
        assertEquals(GifPickerContent.GRID,
            GifPickerUiState(shelf = GifShelf.FAVORITES, loading = true, favorites = listOf(CAT)).content)
    }

    @Test
    fun noFavoriteShowsHowToAddOne() {
        assertEquals(GifPickerContent.NO_FAVORITES,
            GifPickerUiState(shelf = GifShelf.FAVORITES, error = UiText.Raw("hors ligne")).content)
    }

    @Test
    fun isFavoriteMatchesGifsByIdOrByTheUrlOfOneSavedFromAMessage() {
        val state = GifPickerUiState(favorites = listOf(CAT, gif(id = "url-0123", url = "https://gif/owl.gif")))

        assertTrue(state.isFavorite(gif(id = "cat", url = "autre")))
        assertTrue(state.isFavorite(gif(id = "owl", url = "https://gif/owl.gif")))
        assertFalse(state.isFavorite(DOG))
    }

    @Test
    fun thePageOfTheChosenShelfShowsTheStateAndAnotherPageItsShelfAsItWillLoad() {
        val state = GifPickerUiState(shelf = GifShelf.LOL, results = listOf(CAT), nextPage = NextPage("2"),
            favorites = listOf(DOG))

        assertEquals(state, state.pageOf(GifShelf.LOL))
        assertEquals(GifPickerContent.LOADING, state.pageOf(GifShelf.SAD).content)
        assertFalse(state.pageOf(GifShelf.SAD).canLoadMore)
        assertEquals(listOf(DOG), state.pageOf(GifShelf.FAVORITES).shownGifs)
        assertEquals(GifPickerContent.GRID, state.pageOf(GifShelf.FAVORITES).content)
    }
}
