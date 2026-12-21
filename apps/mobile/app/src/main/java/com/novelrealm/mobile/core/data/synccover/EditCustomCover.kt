// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, editCover of app/src/main/java/eu/kanade/tachiyomi/util/MangaExtensions.kt
// and editCover and deleteCustomCover of app/src/main/java/eu/kanade/tachiyomi/ui/manga/MangaCoverViewModel.kt.
// Modified for Novel Realm: no local source; the image is named by its sha256, which the novel's user_cover takes
// through the write funnel, so that the sync carries the choice (decision D12 B), and it goes up at once; an image no
// novel of the profile names any more is deleted, as Mihon deletes the file of a removed custom cover.
package com.novelrealm.mobile.core.data.synccover

import android.net.Uri
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelRepository
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlinx.coroutines.withContext

/**
 * Mihon's custom cover of a library novel: an image of the phone in place of the site's cover, or the site's cover
 * back. The choice is one local write, which the sync carries to the member's other devices with the image.
 */
class EditCustomCover(
    private val covers: CustomCovers,
    private val novels: NovelRepository,
    private val picked: PickedCover,
    private val upload: () -> Unit,
    private val io: CoroutineContext,
    private val clock: Clock = Clock.System,
) {

    /**
     * Sets the image at [image] as the cover of [novel]; false, and nothing is kept, when it cannot be read or, as in
     * Mihon, for a novel outside the library.
     */
    suspend fun edit(novel: Novel, image: Uri): Boolean {
        val bytes = (if (novel.favorite) picked.bytes(image) else null) ?: return false
        val hash = withContext(io) { covers.store(bytes) }

        set(novel, hash)
        upload()

        return true
    }

    /** Takes the custom cover of [novel] away: the site's cover comes back, here and on the member's other devices. */
    suspend fun delete(novel: Novel) = set(novel, null)

    private suspend fun set(novel: Novel, hash: String?) {
        val now = clock.now()

        novels.update(NovelUpdate(novel.id) {
            customCover = hash
            coverLastModified = now
        })

        val previous = novel.customCover ?: return

        if (previous != hash && !novels.isCustomCoverNamed(previous)) {
            withContext(io) { covers.forget(previous) }
        }
    }
}
