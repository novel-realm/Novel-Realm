package com.novelrealm.mobile.core.data.library.shelf

import com.novelrealm.mobile.core.data.sourcedb.SourceRepository
import kotlinx.coroutines.CoroutineDispatcher

/**
 * The library and its categories as the screens read them, built once by the container from the interactors it
 * holds. [computation] is where the library filters, groups and sorts its novels, off the main thread.
 */
class LibraryComponent(
    private val reads: LibraryReads,
    private val edits: LibraryEdits,
    private val categoryEdits: CategoryEdits,
    private val sourceRepository: SourceRepository,
    private val computation: CoroutineDispatcher,
) {
    val shelfRepository: LibraryShelfRepository by lazy {
        LibraryShelfRepository(reads, edits, ShelfSources(sourceRepository), computation)
    }

    val categoryEditRepository: CategoryEditRepository by lazy {
        CategoryEditRepository(reads.getCategories, categoryEdits)
    }
}
