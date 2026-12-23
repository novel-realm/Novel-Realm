package com.novelrealm.mobile.core.data.sync

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.mobile.core.data.history.HISTORY_CLEAR_ALL
import com.novelrealm.mobile.core.data.syncbatch.SentChapter
import com.novelrealm.mobile.core.data.syncbatch.SentNovel
import com.novelrealm.mobile.core.data.syncbatch.SentRows
import com.novelrealm.mobile.core.database.write.WriteScope
import java.util.Locale

/**
 * The server holds what a batch sent: each row it named loses its mark, unless the member changed it during the push,
 * which left it at a later version to send next time; the reading time and the finishes sent leave what this device
 * still owes.
 */
internal suspend fun WriteScope.acknowledgeNovels(novels: List<SentNovel>) {
    novels.filter { it.marked }.forEach { database.novelQueries.clearDirty(it.id, it.version) }
}

internal suspend fun WriteScope.acknowledgeChapters(chapters: List<SentChapter>) {
    chapters.forEach { chapter ->
        if (chapter.marked) database.chapterQueries.clearDirty(chapter.id, chapter.version)
        chapter.positionVersion?.let { database.chapter_positionQueries.clearDirty(chapter.id, it) }
        chapter.finishes.forEach { database.chapter_finishQueries.delete(chapter.id, it) }

        if (chapter.historyVersion != null) {
            database.sync_applyQueries.subtractSentDuration(chapter.duration, chapter.id)
            database.sync_applyQueries.clearHistoryDirty(chapter.id, chapter.historyVersion)
        }
    }
}

internal suspend fun WriteScope.acknowledgeSettings(sent: SentRows) {
    sent.memberships.forEach { database.novel_categoryQueries.clearDirty(it.novelId, it.categoryId, it.version) }
    sent.categories.forEach { database.categoryQueries.clearDirty(it.id, it.version) }
    sent.clears.forEach { database.history_clearQueries.clearDirty(it.scope, it.clearedAt) }
    sent.preferences.forEach { database.synced_preferenceQueries.clearDirty(it.key, it.version) }
}

/** The reading time of a chapter across the account's devices, to which this device adds what it has not sent. */
internal suspend fun WriteScope.applyDurationFromSync(chapterId: Long, total: Long) {
    database.historyQueries.durationFromSync(total, chapterId)
}

/** The id the server gives a category, which the settings show it under. */
internal suspend fun WriteScope.setCategoryServerId(uuid: String, serverId: Long) {
    database.categoryQueries.setServerId(serverId, uuid)
}

/**
 * Stores a clear of History another device made and removes the readings stamped before it: every reading for
 * [HISTORY_CLEAR_ALL], those of the novels of one family and address for `<family>|<url>`.
 */
internal suspend fun WriteScope.applyClearFromSync(scope: String, clearedAt: Long) {
    database.history_clearQueries.fromSync(scope, clearedAt)

    if (scope == HISTORY_CLEAR_ALL) {
        database.historyQueries.applyClearAll(clearedAt)
    } else {
        val family = scope.substringBefore('|')
        val url = scope.substringAfter('|')

        database.history_clearQueries.getNovelIdsInScope(family, url).awaitAsList().forEach { novelId ->
            database.historyQueries.applyClearNovel(clearedAt, novelId)
        }
    }

    observe(clearedAt)
}

/** Two categories of one name made one: [absorbed] went, and [kept] took its novels. Both are uuids. */
data class MergedCategory(val absorbed: String, val kept: String)

/**
 * The server made two categories of the same name one: the memberships of the absorbed one move to the kept one, and
 * the absorbed one is deleted at [at], as the server holds it.
 */
internal suspend fun WriteScope.mergeCategory(merge: MergedCategory, at: Long) {
    val absorbedId = categoryIdOf(merge.absorbed)
    val keptId = categoryIdOf(merge.kept)

    database.sync_applyQueries.repointMemberships(keptId, absorbedId)
    database.sync_applyQueries.deleteMembershipsOf(absorbedId)
    database.categoryQueries.deletedFromSync(at, merge.absorbed)
}

/**
 * After a merge into an account, a category this device made signed out takes the place of the account's of the same
 * name, whatever its case, as Mihon's restore does: its memberships move there and it goes. Returns those that went.
 */
internal suspend fun WriteScope.joinCategoriesByName(): List<MergedCategory> {
    val categories = database.sync_applyQueries.getNamedCategories().awaitAsList()
    val synced = categories.filter { it.server_category_id != null }
        .groupBy { it.name.lowercase(Locale.ROOT) }

    return categories.filter { it.server_category_id == null }.mapNotNull { local ->
        val kept = synced[local.name.lowercase(Locale.ROOT)]?.firstOrNull() ?: return@mapNotNull null

        database.sync_applyQueries.repointMemberships(kept.id, local.id)
        database.sync_applyQueries.deleteMembershipsOf(local.id)
        database.sync_applyQueries.deleteUnsyncedCategory(local.id)
        markDirty()

        MergedCategory(local.uuid, kept.uuid)
    }
}
