// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, domain/src/main/java/tachiyomi/domain/manga/interactor/UpdateMangaNotes.kt.
// Modified for Novel Realm: manga renamed novel; the notes are stamped and synced like the member's other values, and
// their length is bounded.
package com.novelrealm.mobile.core.data.novelchange

import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate

/** The longest notes the server keeps: past it, it refuses the novel with its chapters. */
const val MAX_NOTES_LENGTH = 10_000

class UpdateNovelNotes(private val novelRepository: NovelRepository) {

    suspend operator fun invoke(novelId: Long, notes: String) =
        novelRepository.update(NovelUpdate(novelId) { this.notes = notes })
}
