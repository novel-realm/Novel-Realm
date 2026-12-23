package com.novelrealm.mobile.core.data.syncbatch

import com.novelrealm.client.model.SyncCategoryPush
import com.novelrealm.client.model.SyncChapterPush
import com.novelrealm.client.model.SyncCover
import com.novelrealm.client.model.SyncFavorite
import com.novelrealm.client.model.SyncFinished
import com.novelrealm.client.model.SyncFlag
import com.novelrealm.client.model.SyncMembership
import com.novelrealm.client.model.SyncMove
import com.novelrealm.client.model.SyncNovelPush
import com.novelrealm.client.model.SyncNumber
import com.novelrealm.client.model.SyncPosition
import com.novelrealm.client.model.SyncReading
import com.novelrealm.client.model.SyncSnapshot
import com.novelrealm.client.model.SyncText
import com.novelrealm.mobile.core.database.Category
import com.novelrealm.mobile.core.database.GetDirtyChapterEntries
import com.novelrealm.mobile.core.database.GetDirtyMembershipsOfNovels
import com.novelrealm.mobile.core.database.GetSyncNovels
import java.util.UUID

/** A group the member never set has the stamp 0, and is never sent: it would only lose. */
private fun <T> stamped(at: Long, group: (Long) -> T): T? = if (at > 0) group(at) else null

/**
 * The document of a novel as the batch sends it: its natural key, what a device lacking it needs to show it, and, when
 * the novel itself is marked ([withGroups]), every group the member set.
 */
internal fun GetSyncNovels.toPush(
    withGroups: Boolean,
    memberships: List<SyncMembership>,
    chapters: List<SyncChapterPush>,
): SyncNovelPush {
    val snapshot = SyncSnapshot(author = remote_author, cover = remote_cover, status = remote_status.toInt(),
        title = remote_title)
    val base = SyncNovelPush(categories = memberships, chapters = chapters, snapshot = snapshot, source = family,
        url = remote_url)

    if (!withGroups) return base

    return base.copy(
        favorite = stamped(user_favorite_modified_at) {
            SyncFavorite(addedAt = user_favorite_at?.toEpochMilliseconds(), at = it)
        },
        notes = stamped(user_notes_modified_at) { SyncText(at = it, value = user_notes) },
        chapterFlags = stamped(user_chapter_flags_modified_at) { SyncNumber(at = it, value = user_chapter_flags) },
        movedTo = stamped(user_moved_modified_at) {
            SyncMove(at = it, source = user_moved_to_source, url = user_moved_to_url)
        },
        customCover = stamped(user_cover_modified_at) { SyncCover(at = it, sha256 = user_cover) },
    )
}

/**
 * A chapter entry: every group of the chapter the member set, its [finishes] the server does not hold yet, and the
 * reading time added since the last push.
 */
internal fun GetDirtyChapterEntries.toPush(finishes: List<Long>): SyncChapterPush = SyncChapterPush(
    durationAdd = durationToSend,
    name = remote_name,
    number = remote_chapter_number,
    url = remote_url,
    read = stamped(user_read_modified_at) { SyncFlag(at = it, value = user_read) },
    bookmark = stamped(user_bookmark_modified_at) { SyncFlag(at = it, value = user_bookmark) },
    finished = stamped(user_finished_modified_at) {
        SyncFinished(at = it, value = user_finished_at?.toEpochMilliseconds())
    },
    position = stamped(position_modified_at ?: 0) {
        SyncPosition(at = it, block = (block ?: 0).toInt(), offset = (block_offset ?: 0).toInt())
    },
    history = stamped(read_at_modified_at ?: 0) {
        SyncReading(at = it, readAt = read_at?.toEpochMilliseconds())
    },
    finishes = finishes.ifEmpty { null },
)

internal fun GetDirtyChapterEntries.toSent(key: String, finishes: List<Long>): SentChapter = SentChapter(
    id = id,
    key = key,
    version = sync_version,
    marked = sync_dirty,
    positionVersion = position_version.takeIf { position_dirty == true },
    historyVersion = history_version.takeIf { history_dirty == true },
    duration = durationToSend,
    finishes = finishes,
)

/**
 * The reading time to send. A clock set back during a reading left some phones less than none, which the server refuses
 * with the whole batch: they send none, and the acknowledged batch brings the row back to zero.
 */
private val GetDirtyChapterEntries.durationToSend: Long
    get() = if (history_dirty == true) (read_duration_unsynced ?: 0).coerceAtLeast(0) else 0

/** A membership, or null for a category whose uuid the server could not read. */
internal fun GetDirtyMembershipsOfNovels.toPush(): SyncMembership? =
    uuidOrNull(uuid)?.let { SyncMembership(at = modified_at, member = member, uuid = it) }

internal fun uuidOrNull(text: String): UUID? = runCatching { UUID.fromString(text) }.getOrNull()

/** A category's groups the member set, and its deletion; null for a uuid the server could not read. */
internal fun Category.toPush(): SyncCategoryPush? {
    val id = uuidOrNull(uuid) ?: return null

    return SyncCategoryPush(
        uuid = id,
        deletedAt = deleted_at,
        flags = stamped(flags_modified_at) { SyncNumber(at = it, value = flags) },
        name = stamped(name_modified_at) { SyncText(at = it, value = name) },
        order = stamped(order_modified_at) { SyncNumber(at = it, value = order) },
    )
}
