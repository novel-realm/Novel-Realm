package com.novelrealm.mobile.feature.explore.globalsearch

import com.novelrealm.mobile.core.data.source.sources.SourceEntry
import com.novelrealm.mobile.core.database.networkNovel
import com.novelrealm.mobile.feature.explore.sourcesearch.SearchItemResult
import com.novelrealm.mobile.feature.explore.sourcesearch.SourceSearch
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun search(id: Long, name: String, result: SearchItemResult, pinned: Boolean = false) =
    SourceSearch(SourceEntry(id, name, "en", supportsLatest = true, pinned = pinned), result)

class GlobalSearchUiStateTest {

    private val found = SearchItemResult.Success(listOf(MutableStateFlow(networkNovel("A", url = "/a"))))
    private val items = listOf(
        search(1, "Zeta", SearchItemResult.Success(emptyList()), pinned = true),
        search(2, "Brume", SearchItemResult.Loading),
        search(3, "Alpha", SearchItemResult.Error(IOException("offline"))),
        search(4, "Lumière", found),
    )

    @Test
    fun theProgressCountsTheAnsweredSourcesAndTheFilterKeepsThoseWithResults() {
        val state = GlobalSearchUiState(items = items, onlyShowHasResults = true)

        assertEquals(3, state.progress)
        assertEquals(4, state.total)
        assertEquals(listOf("Lumière"), state.shownItems.map { it.source.name })
    }

    @Test
    fun onlyASearchThatRanWithoutAnySourceSaysThereIsNone() {
        val typed = GlobalSearchUiState(searchQuery = "heav")

        assertFalse(typed.noSources)
        assertTrue(typed.copy(searchedQuery = "heav").noSources)
        assertFalse(typed.copy(searchedQuery = "heav", items = items).noSources)
    }
}
