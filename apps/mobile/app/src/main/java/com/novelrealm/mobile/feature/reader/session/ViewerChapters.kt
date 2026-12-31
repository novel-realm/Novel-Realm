// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/ui/reader/model/ViewerChapters.kt.
// Modified for Novel Realm: the chapters of the phone's database rather than reader chapters with their pages, which
// the text loader keeps instead; the place of the chapter read in its novel's list, which the reader's bars show.
package com.novelrealm.mobile.feature.reader.session

import com.novelrealm.mobile.core.data.chapter.Chapter

/** The chapter read and its neighbours in the reader's order, the first chapter first. */
data class ViewerChapters(
    val currChapter: Chapter,
    val prevChapter: Chapter?,
    val nextChapter: Chapter?,
    /** The rank of [currChapter] in its novel's list, from 1, and the size of that list. */
    val rank: Int,
    val count: Int,
    val listPending: Boolean = false,
) {
    val isLast: Boolean get() = count > 0 && !listPending && nextChapter == null
}

/** The chapter of [chapterId] with its neighbours in [chapters], or null when the list does not hold it. */
fun viewerChapters(chapters: List<Chapter>, chapterId: Long, listPending: Boolean = false): ViewerChapters? {
    val index = chapters.indexOfFirst { it.id == chapterId }.takeIf { it >= 0 } ?: return null

    return ViewerChapters(chapters[index], chapters.getOrNull(index - 1), chapters.getOrNull(index + 1), index + 1,
        chapters.size, listPending)
}
