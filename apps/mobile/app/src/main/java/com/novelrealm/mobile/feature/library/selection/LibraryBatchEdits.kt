// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryViewModel.kt
// (markReadSelection, removeMangas, setMangaCategories, getCategoryIds and openChangeCategoryDialog).
// Modified for Novel Realm to share chapter selection with the novel page.
package com.novelrealm.mobile.feature.library.selection

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.cover.removeCovers
import com.novelrealm.mobile.core.data.download.listing.targets
import com.novelrealm.mobile.core.data.library.shelf.LibraryShelfRepository
import com.novelrealm.mobile.core.preference.checkbox.CheckboxChoice
import com.novelrealm.mobile.core.ui.download.DownloadAmount
import com.novelrealm.mobile.feature.library.pipeline.LibraryItem
import kotlinx.coroutines.withContext

/** What a selection of the library changes, each through the interactor Mihon calls. */
class LibraryBatchEdits(private val repository: LibraryShelfRepository) {

    suspend fun markRead(novelIds: Collection<Long>, read: Boolean) {
        repository.setRead(novelIds, read)
    }

    suspend fun download(items: List<LibraryItem>, amount: DownloadAmount) = withContext(repository.computation) {
        val downloads = repository.downloads

        items.forEach { item ->
            val novel = item.libraryNovel.novel
            val chapters = repository.chaptersInReadingOrder(novel.id)
            val targets = amount.targets(chapters, downloads.statesOf(novel, chapters).keys)

            if (targets.isNotEmpty()) downloads.download(novel, targets)
        }
    }

    suspend fun remove(items: List<LibraryItem>) {
        repository.setFavoriteDates(items.associate { it.id to null })
        items.forEach { it.libraryNovel.novel.removeCovers(repository.coverCache) }
    }

    /** Whether [deleteDownloads] has anything to remove: a file, or a chapter still in the queue. */
    fun hasDownloads(items: List<LibraryItem>): Boolean =
        items.any { it.downloadCount > 0 || repository.downloads.isQueued(it.libraryNovel.novel) }

    suspend fun deleteDownloads(items: List<LibraryItem>) {
        items.forEach { repository.downloads.deleteNovel(it.libraryNovel.novel) }
    }

    /** Adds the novels to [addCategories] and takes them out of [removeCategories], their other categories kept. */
    suspend fun setCategories(novels: List<LibraryItem>, addCategories: List<Long>, removeCategories: List<Long>) {
        novels.forEach { item ->
            val categoryIds = categoryIdsOf(item).subtract(removeCategories.toSet()).plus(addCategories).toList()

            repository.setCategories(item.id, categoryIds)
        }
    }

    /**
     * Mihon's preselection of the dialog that moves novels: a category every novel is in is checked, one only some
     * are in is left as it is, the others unchecked. The default category is never listed.
     */
    fun categoryChoices(novels: List<LibraryItem>, categories: List<Category>):
        List<CheckboxChoice<Category>> {
        val novelCategoryIds = novels.map { categoryIdsOf(it) }
        val common = novelCategoryIds.reduceOrNull { first, second -> first intersect second }.orEmpty()
        val mix = novelCategoryIds.flatten().toSet() - common

        return categories.filterNot { it.isSystemCategory }.map {
            when (it.id) {
                in common -> CheckboxChoice.State.Checked(it)
                in mix -> CheckboxChoice.TriState.Exclude(it)
                else -> CheckboxChoice.State.None(it)
            }
        }
    }

    // The library reports a novel in no category as being in the default one, whose id is 0
    private fun categoryIdsOf(item: LibraryItem): Set<Long> =
        item.libraryNovel.categories.filterTo(mutableSetOf()) { it != Category.UNCATEGORIZED_ID }
}
