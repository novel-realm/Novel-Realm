// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/mihon/domain/chapter/interactor/
// FilterChaptersForDownload.kt. Modified for Novel Realm: manga renamed novel; the shelves and chapters are read
// through functions the library update is given; the rule of the shelves is CategoryFilter's.
package com.novelrealm.mobile.core.data.libraryupdate.run

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.category.filterOf
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.preference.settings.DownloadPreferences

/** Mihon's choice of the new chapters of a novel the library update downloads, by the download settings. */
class NewChapterDownloads(
    private val preferences: DownloadPreferences,
    private val categories: suspend () -> List<Category>,
    private val categoriesOf: suspend (Long) -> List<Category>,
    private val chaptersOf: suspend (Long) -> List<Chapter>,
) {

    suspend fun await(novel: Novel, newChapters: List<Chapter>): List<Chapter> {
        val wanted = newChapters.isNotEmpty() && preferences.downloadNewChapters.get() && shouldDownload(novel)

        return when {
            !wanted -> emptyList()
            !preferences.downloadNewUnreadChaptersOnly.get() -> newChapters
            else -> unread(novel, newChapters)
        }
    }

    private suspend fun unread(novel: Novel, newChapters: List<Chapter>): List<Chapter> {
        val readNumbers = chaptersOf(novel.id).readNumbers()

        return newChapters.filterNot { it.chapterNumber in readNumbers }
    }

    private suspend fun shouldDownload(novel: Novel): Boolean {
        if (!novel.favorite) return false

        val filter = categories().filterOf(preferences.downloadNewChapterCategories.get(),
            preferences.downloadNewChapterCategoriesExclude.get())

        return !filter.isActive || filter.accepts(categoriesOf(novel.id).map { it.id })
    }
}

internal fun List<Chapter>.readNumbers(): Set<Double> =
    asSequence().filter { it.read && it.isRecognizedNumber }.mapTo(HashSet()) { it.chapterNumber }
