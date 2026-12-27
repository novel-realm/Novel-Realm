package com.novelrealm.mobile.core.data.gifpicker

import com.novelrealm.client.model.GifAvailabilityResponse
import com.novelrealm.client.model.GifPageResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.discussion.FakeGifApi
import com.novelrealm.mobile.core.data.discussion.FakeGifFavoriteApi
import com.novelrealm.mobile.core.data.discussion.GifFavoritesRepository
import com.novelrealm.mobile.core.data.discussion.GifFavoritesStore
import com.novelrealm.mobile.core.data.discussion.GifRepository
import com.novelrealm.mobile.core.data.discussion.gif
import com.novelrealm.mobile.core.data.discussion.gifPage
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerAction
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerContent
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifShelf
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

private val CAT = gif(id = "cat", url = "https://gif/cat.gif")
private val DOG = gif(id = "dog", url = "https://gif/dog.gif")
private val OWL = gif(id = "owl", url = "https://gif/owl.gif")
private const val NEXT_POSITION = "page-2"
private const val FEATURED = "featured"
private const val MEMBER = "id/1"
private const val CONFLICT = 409

@OptIn(ExperimentalCoroutinesApi::class)
class GifPickerTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val pages = mutableMapOf<Pair<String, String?>, GifPageResponse>()
    private val queries = mutableListOf<String>()
    private var failing = false

    private val gifApi = FakeGifApi().apply {
        onAvailability = { GifAvailabilityResponse(true) }
        onSearch = { query, cursor -> page(query, cursor) }
        onFeatured = { cursor -> page(FEATURED, cursor) }
    }

    private val preferences = InMemorySharedPreferences()
    private val favoriteApi = FakeGifFavoriteApi()
    private lateinit var picker: GifPicker

    @Before
    fun setUp() {
        val favorites = GifFavoritesRepository(favoriteApi, GifFavoritesStore(preferences, MEMBER)) { MEMBER }

        picker = GifPicker(GifRepository(gifApi), favorites, CoroutineScope(mainDispatcherRule.dispatcher))
    }

    @Test
    fun openShowsTheTrendingGifsWithTheirNextCursor() = runTest {
        pages[FEATURED to null] = gifPage(listOf(CAT, DOG), next = NEXT_POSITION)

        picker.onAction(GifPickerAction.Open)
        advanceUntilIdle()

        val state = picker.uiState.value
        assertEquals(listOf(CAT, DOG), state.results)
        assertEquals(NEXT_POSITION, state.nextPage.cursor)
        assertFalse(state.loading)
        assertEquals(GifPickerContent.GRID, state.content)
    }

    @Test
    fun typingSearchesOnlyTheQueryTheReaderStopsOn() = runTest {
        pages["chat" to null] = gifPage(listOf(CAT))
        picker.onAction(GifPickerAction.Open)
        advanceUntilIdle()

        picker.onAction(GifPickerAction.ChangeQuery("c"))
        picker.onAction(GifPickerAction.ChangeQuery("ch"))
        picker.onAction(GifPickerAction.ChangeQuery("chat"))
        advanceTimeBy(SEARCH_DEBOUNCE_MILLIS - 1)
        runCurrent()
        assertEquals(listOf(FEATURED), queries)

        advanceUntilIdle()
        assertEquals(listOf(FEATURED, "chat"), queries)
        assertEquals(listOf(CAT), picker.uiState.value.results)
    }

    @Test
    fun loadMoreAppendsTheNextPageWithoutDuplicates() = runTest {
        pages[FEATURED to null] = gifPage(listOf(CAT, DOG), next = NEXT_POSITION)
        pages[FEATURED to NEXT_POSITION] = gifPage(listOf(DOG, OWL), next = "")
        picker.onAction(GifPickerAction.Open)
        advanceUntilIdle()

        picker.onAction(GifPickerAction.LoadMore)
        advanceUntilIdle()

        val state = picker.uiState.value
        assertEquals(listOf(CAT, DOG, OWL), state.results)
        assertFalse(state.canLoadMore)
        assertFalse(state.nextPage.loading)
    }

    @Test
    fun aFailedNextPageKeepsTheGridUntilAnExplicitRetryUsesItsCursor() = runTest {
        pages[FEATURED to null] = gifPage(listOf(CAT), next = NEXT_POSITION)
        pages[FEATURED to NEXT_POSITION] = gifPage(listOf(CAT, DOG))
        picker.onAction(GifPickerAction.Open)
        advanceUntilIdle()
        failing = true
        picker.onAction(GifPickerAction.LoadMore)
        advanceUntilIdle()

        val failed = picker.uiState.value
        assertEquals(GifPickerContent.GRID, failed.content)
        assertEquals(listOf(CAT), failed.results)
        assertEquals(NEXT_POSITION, failed.nextPage.cursor)
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), failed.nextPage.error)

        failing = false
        picker.onAction(GifPickerAction.LoadMore)
        advanceUntilIdle()
        assertEquals(2, queries.size)

        picker.onAction(GifPickerAction.RetryMore)
        picker.onAction(GifPickerAction.RetryMore)
        advanceUntilIdle()

        val restored = picker.uiState.value
        assertEquals(3, queries.size)
        assertEquals(listOf(CAT, DOG), restored.results)
        assertFalse(restored.nextPage.showFooter)
        assertFalse(restored.canLoadMore)
    }

    @Test
    fun aRepeatedCursorStopsAutomaticPagingWithoutDroppingTheLastResults() = runTest {
        pages[FEATURED to null] = gifPage(listOf(CAT), next = NEXT_POSITION)
        pages[FEATURED to NEXT_POSITION] = gifPage(listOf(DOG), next = NEXT_POSITION)
        picker.onAction(GifPickerAction.Open)
        advanceUntilIdle()
        picker.onAction(GifPickerAction.LoadMore)
        advanceUntilIdle()
        picker.onAction(GifPickerAction.LoadMore)
        advanceUntilIdle()

        assertEquals(2, queries.size)
        assertFalse(picker.uiState.value.canLoadMore)
        assertEquals(listOf(CAT, DOG), picker.uiState.value.results)
    }

    @Test
    fun aServerFailureShowsItsMessageInPlaceOfTheGrid() = runTest {
        failing = true

        picker.onAction(GifPickerAction.Open)
        advanceUntilIdle()

        val state = picker.uiState.value
        assertEquals(UiText.Resource(R.string.error_network_unreachable_message), state.error)
        assertEquals(GifPickerContent.ERROR, state.content)
    }

    @Test
    fun toggleFavoriteAddsTheGifToTheFavoritesAndKeepsItOnTheDevice() = runTest {
        picker.onAction(GifPickerAction.ToggleFavorite(OWL))
        advanceUntilIdle()

        assertEquals(listOf(OWL), picker.uiState.value.favorites)
        assertTrue(picker.uiState.value.isFavorite(OWL))
        assertEquals(listOf(OWL), GifFavoritesStore(preferences, MEMBER).favorites.value)
    }

    @Test
    fun aFavoriteTheServerRefusesIsUndoneWithANoticeUntilShown() = runTest {
        favoriteApi.refusal = CONFLICT

        picker.onAction(GifPickerAction.ToggleFavorite(OWL))
        advanceUntilIdle()

        assertFalse(picker.uiState.value.isFavorite(OWL))
        assertEquals(UiText.Raw("Refusé"), picker.uiState.value.notice)

        picker.onAction(GifPickerAction.NoticeShown)
        assertNull(picker.uiState.value.notice)
    }

    @Test
    fun reopeningStartsAfreshOnTheTrendingGifs() = runTest {
        pages[FEATURED to null] = gifPage(listOf(CAT))
        picker.onAction(GifPickerAction.Open)
        picker.onAction(GifPickerAction.SelectShelf(GifShelf.FAVORITES))
        picker.onAction(GifPickerAction.ChangeQuery("chat"))
        advanceUntilIdle()

        picker.onAction(GifPickerAction.Open)
        advanceUntilIdle()

        val state = picker.uiState.value
        assertEquals("", state.query)
        assertEquals(GifShelf.TRENDING, state.shelf)
        assertNull(state.error)
        assertEquals(listOf(CAT), state.results)
    }

    @Test
    fun aQuickSearchChipEmptiesTheFieldAndSearchesItsTermWithoutWaiting() = runTest {
        pages["lol" to null] = gifPage(listOf(OWL))
        picker.onAction(GifPickerAction.Open)
        picker.onAction(GifPickerAction.ChangeQuery("chat"))
        advanceUntilIdle()

        picker.onAction(GifPickerAction.SelectShelf(GifShelf.LOL))
        runCurrent()

        val state = picker.uiState.value
        assertEquals("", state.query)
        assertEquals(GifShelf.LOL, state.selectedShelf)
        assertEquals(listOf(FEATURED, "chat", "lol"), queries)
        assertEquals(listOf(OWL), state.results)
    }

    @Test
    fun theFavoritesChipAsksNothingOfTheServer() = runTest {
        picker.onAction(GifPickerAction.Open)
        advanceUntilIdle()

        picker.onAction(GifPickerAction.SelectShelf(GifShelf.FAVORITES))
        advanceUntilIdle()

        assertEquals(listOf(FEATURED), queries)
        assertTrue(picker.uiState.value.showingFavorites)
        assertEquals(GifPickerContent.NO_FAVORITES, picker.uiState.value.content)
    }

    @Test
    fun emptyingTheFieldAfterTypingComesBackToTheTrendingGifs() = runTest {
        pages[FEATURED to null] = gifPage(listOf(CAT))
        picker.onAction(GifPickerAction.Open)
        picker.onAction(GifPickerAction.SelectShelf(GifShelf.SAD))
        picker.onAction(GifPickerAction.ChangeQuery("chat"))
        advanceUntilIdle()

        picker.onAction(GifPickerAction.ChangeQuery(""))
        advanceUntilIdle()

        val state = picker.uiState.value
        assertEquals(GifShelf.TRENDING, state.selectedShelf)
        assertEquals(FEATURED, queries.last())
        assertEquals(listOf(CAT), state.results)
    }

    private fun page(query: String, position: String?): GifPageResponse {
        queries += query

        if (failing) throw IOException()

        return pages[query to position] ?: gifPage(emptyList())
    }
}
