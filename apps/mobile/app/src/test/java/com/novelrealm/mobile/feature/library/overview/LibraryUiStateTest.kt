package com.novelrealm.mobile.feature.library.overview

import com.novelrealm.mobile.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LibraryUiStateTest {
    @Test
    fun downloadedOnlyShowsNoMatchesAndLeavesSearchAndFilterMessagesToThePages() {
        val filtered = LibraryUiState(isLoading = false, downloadedOnly = true)

        assertEquals(R.string.library_no_matches_empty, filtered.emptyMessage)
        assertEquals(R.string.library_empty, filtered.copy(downloadedOnly = false).emptyMessage)
        assertNull(filtered.copy(searchQuery = "River").emptyMessage)
        assertNull(filtered.copy(hasActiveFilters = true).emptyMessage)
    }
}
