// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/mihon/domain/migration/usecases/MigrateMangaUseCase.kt.
// Modified for Novel Realm: manga renamed novel; no trackers, viewer flags or download flags; the marks through
// ChapterNumberMatch; the custom cover carried by the hash both novels then name; the target's site list must be
// complete; a replace writes the migration record on the old novel; the target asks the link lane for its server ids,
// its report joining the old novel's work.
package com.novelrealm.mobile.core.data.migration.migrate

import com.novelrealm.mobile.core.data.category.GetCategories
import com.novelrealm.mobile.core.data.category.SetNovelCategories
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptermark.UpdateChapter
import com.novelrealm.mobile.core.data.link.LinkReason
import com.novelrealm.mobile.core.data.migration.chaptermatch.ChapterNumberMatch
import com.novelrealm.mobile.core.data.migration.settings.MigrationFlag
import com.novelrealm.mobile.core.data.novel.Novel
import com.novelrealm.mobile.core.data.novel.NovelMove
import com.novelrealm.mobile.core.data.novel.NovelUpdate
import com.novelrealm.mobile.core.data.novelchange.RemoteFetch
import com.novelrealm.mobile.core.data.novelchange.UpdateNovel
import com.novelrealm.mobile.core.data.novelchange.RemoteNovelUpdate
import com.novelrealm.mobile.core.data.novelsource.NovelSite
import kotlin.time.Clock

/** What a migration reads and writes: the sites, the chapters and categories of both novels, and the link lane. */
data class MigrationParts(
    val siteOf: suspend (Novel) -> NovelSite,
    val fetch: suspend (RemoteFetch) -> RemoteNovelUpdate,
    val getChaptersByNovelId: GetChaptersByNovelId,
    val updateChapter: UpdateChapter,
    val getCategories: GetCategories,
    val setNovelCategories: SetNovelCategories,
    val updateNovel: UpdateNovel,
    val requestLink: suspend (Long, LinkReason) -> Unit,
)

/** How a migration ended. */
enum class MigrationResult {
    Migrated,

    /** The target's site gave no complete chapter list: nothing was carried, the old novel stays as it is. */
    IncompleteTarget,

    /** The target's site is not installed. */
    SourceMissing,
}

/**
 * Mihon's migration of a novel to the same novel on another site, on the phone's rows alone: the target's chapters
 * are fetched first and must form the site's complete list, then the marks follow by chapter number, and the
 * categories, the custom cover and the notes as [flags] say, the target joins the library, and a replace takes the old
 * novel out of it with the record of where it went, which the sync carries to the other devices.
 */
class MigrateNovelUseCase(
    private val parts: MigrationParts,
    private val flags: () -> Set<MigrationFlag>,
    private val clock: Clock = Clock.System,
) {

    suspend operator fun invoke(current: Novel, target: Novel, replace: Boolean): MigrationResult {
        val targetSite = parts.siteOf(target)
        val source = targetSite.source
        val family = targetSite.stored?.key

        if (source == null || family == null) return MigrationResult.SourceMissing

        val fetched = parts.fetch(RemoteFetch(target, source, fetchChapters = true)).novel

        return if (fetched.chapterListCompleteAt == null) {
            MigrationResult.IncompleteTarget
        } else {
            move(current, fetched, NovelMove(family, fetched.url), replace)
            MigrationResult.Migrated
        }
    }

    private suspend fun move(current: Novel, fetched: Novel, record: NovelMove, replace: Boolean) {
        val chosen = flags().filter { it.appliesTo(current) }

        if (MigrationFlag.Chapters in chosen) carryMarks(current, fetched)

        if (MigrationFlag.Categories in chosen) {
            parts.setNovelCategories.await(fetched.id, parts.getCategories.await(current.id).map { it.id })
        }

        val moved = NovelUpdate(current.id) {
            favoriteAt = null
            movedTo = record
        }.takeIf { replace }

        val joined = NovelUpdate(fetched.id) {
            favoriteAt = current.favoriteAt?.takeIf { replace } ?: clock.now()
            chapterFlags = current.chapterFlags

            if (MigrationFlag.Notes in chosen) notes = current.notes

            if (MigrationFlag.CustomCover in chosen) customCover = current.customCover
        }

        parts.updateNovel.awaitAll(listOfNotNull(moved, joined))
        parts.requestLink(fetched.id, LinkReason.LIBRARY)
    }

    private suspend fun carryMarks(current: Novel, target: Novel) {
        val previous = parts.getChaptersByNovelId.await(current.id)
        val chapters = parts.getChaptersByNovelId.await(target.id)
        val updates = ChapterNumberMatch.match(previous, chapters).map { it.toChapterUpdate() }

        parts.updateChapter.awaitAll(updates)
    }
}
