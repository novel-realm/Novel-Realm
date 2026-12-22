// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/domain/download/interactor/DeleteDownload.kt,
// with the deletion after marking read of app/src/main/java/eu/kanade/domain/chapter/interactor/SetReadStatus.kt.
// Modified for Novel Realm: manga renamed novel; the files need no source to be found; the deletion after marking read
// is the hook SetReadStatus calls, so the chapters come with their new mark.
package com.novelrealm.mobile.core.data.download.manager

import com.novelrealm.mobile.core.data.category.Category
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chaptermark.MarkedReadHook
import com.novelrealm.mobile.core.data.novel.Novel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** The key a category set of the download settings names [category] by: its uuid, and "0" for the default one. */
val Category.downloadSettingKey: String get() = if (isSystemCategory) Category.UNCATEGORIZED_ID.toString() else uuid

/** The keys the download settings know a novel of these categories by: the default one's when it is in none. */
fun List<Category>.downloadSettingKeys(): Set<String> =
    if (isEmpty()) setOf(Category.UNCATEGORIZED_ID.toString()) else mapTo(HashSet()) { it.downloadSettingKey }

class DeleteDownload(private val downloadManager: DownloadManager) : MarkedReadHook {

    /** Deletes the downloads of [chapters] of [novel]; leaving the screen that asked does not stop it. */
    suspend fun awaitAll(novel: Novel, chapters: List<Chapter>) = withContext(NonCancellable) {
        downloadManager.deleteChapters(chapters, novel)
    }

    /** As Mihon's SetReadStatus: the downloads of chapters marked read go when the settings say so. */
    override suspend fun onMarkedRead(chapters: List<Chapter>) {
        if (!downloadManager.lookups.preferences.removeAfterMarkedAsRead.get()) return

        chapters.groupBy { it.novelId }.forEach { (novelId, novelChapters) ->
            downloadManager.lookups.novels.getNovelOrNull(novelId)?.let { awaitAll(it, novelChapters) }
        }
    }
}
