package com.novelrealm.mobile.core.data.syncbatch

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.client.model.SyncCategoryPush
import com.novelrealm.client.model.SyncHistoryClear
import com.novelrealm.client.model.SyncNovelPush
import com.novelrealm.client.model.SyncPreference
import com.novelrealm.client.model.SyncRequest
import com.novelrealm.mobile.core.database.Database
import com.novelrealm.mobile.core.database.GetDirtyChapterEntries
import com.novelrealm.mobile.core.database.GetDirtyMembershipsOfNovels
import com.novelrealm.mobile.core.database.GetSyncNovels
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey
import java.util.UUID

/** The server's limits on one batch (plan 2.10.2): a larger push goes in several. */
object SyncLimits {
    const val NOVELS = 200
    const val CHAPTERS = 5000
    const val CATEGORIES = 1000
    const val CLEARS = 1000
    const val PREFERENCES = 200
}

/** The entities of the `sync_rejection` table, which `sync_collect.sq` names too, by what the server refused. */
object RejectedEntity {
    const val NOVEL = "novel"
    const val CHAPTER = "chapter"
    const val CATEGORY = "category"
    const val PREFERENCE = "preference"
    const val HISTORY_CLEAR = "history_clear"
}

/** Who sends the batch, and from where in the account's changes it pulls. */
data class BatchHeader(val accountId: Long, val deviceId: String, val cursor: String?, val lastBatchId: String?)

/** A batch to send and the versions it read, or nothing to push when [sent] is empty. */
data class CollectedBatch(val request: SyncRequest, val sent: SentRows)

/**
 * Collects what the member changed since the last push: the rows marked dirty, read through the partial indexes of the
 * flags, each with its version, up to the server's limits per batch. A row the server refused stays out until it
 * changes again, left out before the limits, so that it never takes the place of a row that can go. With [pushing]
 * false the batch only pulls, as the first pull of a merge or after a reset does.
 */
class SyncCollector(private val clock: () -> Long = System::currentTimeMillis) {

    suspend fun collect(database: Database, header: BatchHeader, pushing: Boolean = true): CollectedBatch {
        val parts = if (pushing) Parts.read(database) else Parts.EMPTY
        val request = SyncRequest(
            accountId = header.accountId,
            batchId = UUID.randomUUID(),
            categories = parts.categories,
            clock = clock(),
            deviceId = UUID.fromString(header.deviceId),
            historyClears = parts.clears,
            novels = parts.novels,
            preferences = parts.preferences,
            cursor = header.cursor,
            lastBatchId = header.lastBatchId?.let(UUID::fromString),
        )

        return CollectedBatch(request, parts.sent)
    }

    private class Parts(
        val novels: List<SyncNovelPush>,
        val categories: List<SyncCategoryPush>,
        val clears: List<SyncHistoryClear>,
        val preferences: List<SyncPreference>,
        val sent: SentRows,
    ) {
        companion object {
            val EMPTY = Parts(emptyList(), emptyList(), emptyList(), emptyList(), SentRows())

            suspend fun read(database: Database): Parts {
                val refused = Refusals.read(database)
                val novels = NovelDocuments.read(database)
                val categories = database.categoryQueries.getDirtyCategories().awaitAsList()
                    .filterNot { refused.has(RejectedEntity.CATEGORY, it.uuid, it.sync_version) }
                    .mapNotNull { row -> row.toPush()?.let { row to it } }
                    .take(SyncLimits.CATEGORIES)
                val clears = database.history_clearQueries.getDirtyClears().awaitAsList()
                    .filterNot { refused.has(RejectedEntity.HISTORY_CLEAR, it.scope, it.cleared_at) }
                    .take(SyncLimits.CLEARS)
                val preferences = database.synced_preferenceQueries.getDirtyPreferences().awaitAsList()
                    .filter { it.key in SyncedPreferenceKey.keys }
                    .filterNot { refused.has(RejectedEntity.PREFERENCE, it.key, it.sync_version) }
                    .take(SyncLimits.PREFERENCES)
                val sent = novels.sent.copy(
                    categories = categories.map { (row, _) -> SentCategory(row.id, row.uuid, row.sync_version) },
                    clears = clears.map { SentClear(it.scope, it.cleared_at) },
                    preferences = preferences.map { SentPreference(it.key, it.sync_version) },
                )

                return Parts(
                    novels = novels.documents,
                    categories = categories.map { it.second },
                    clears = clears.map { SyncHistoryClear(at = it.cleared_at, scope = it.scope) },
                    preferences = preferences.map {
                        SyncPreference(at = it.modified_at, key = it.key, value = it.value_)
                    },
                    sent = sent,
                )
            }
        }
    }
}

/** The rows the server refused, each at the version it refused: the same version is not sent again. */
internal class Refusals(private val versions: Map<Pair<String, String>, Long>) {

    fun has(entity: String, key: String, version: Long): Boolean = versions[entity to key] == version

    companion object {
        suspend fun read(database: Database): Refusals = Refusals(
            database.sync_rejectionQueries.getRejections().awaitAsList()
                .associate { (it.entity to it.entity_key) to it.sync_version },
        )
    }
}

/**
 * The novel documents of a batch: the novels marked, and those whose chapters or memberships are. The queries leave out
 * the novels and chapters the server refused, so that the limits count only rows that go.
 */
private class NovelDocuments(val documents: List<SyncNovelPush>, val sent: SentRows) {

    companion object {
        suspend fun read(database: Database): NovelDocuments {
            val collect = database.sync_collectQueries
            val entries = collect.getDirtyChapterEntries(SyncLimits.CHAPTERS.toLong()).awaitAsList()
            val ids = (collect.getDirtyNovelIds().awaitAsList() + entries.map { it.novel_id } +
                collect.getNovelIdsOfDirtyMemberships().awaitAsList()).distinct().sorted().take(SyncLimits.NOVELS)

            if (ids.isEmpty()) return NovelDocuments(emptyList(), SentRows())

            val novels = collect.getSyncNovels(ids).awaitAsList()
            val memberships = collect.getDirtyMembershipsOfNovels(ids).awaitAsList().groupBy { it.novel_id }
            val chapters = entries.groupBy { it.novel_id }
            // Read after the chapters: one finished meanwhile sends its finish early, and its mark stays for the rest.
            val finishes = database.chapter_finishQueries.getAll().awaitAsList()
                .groupBy({ it.chapter_id }, { it.finished_at })
            val documents = novels.mapNotNull { novel ->
                val read = chapters[novel.id].orEmpty().map { DirtyChapter(it, finishes[it.id].orEmpty()) }

                Document.of(novel, read, memberships[novel.id].orEmpty())
            }

            return NovelDocuments(
                documents = documents.map { it.push },
                sent = SentRows(
                    novels = documents.map { it.novel },
                    chapters = documents.flatMap { it.chapters },
                    memberships = documents.flatMap { it.memberships },
                ),
            )
        }
    }
}

/** A chapter to send, with its finishes the server does not hold yet. */
private data class DirtyChapter(val entry: GetDirtyChapterEntries, val finishes: List<Long>)

private class Document(
    val push: SyncNovelPush,
    val novel: SentNovel,
    val chapters: List<SentChapter>,
    val memberships: List<SentMembership>,
) {
    companion object {
        fun of(
            novel: GetSyncNovels,
            chapters: List<DirtyChapter>,
            memberships: List<GetDirtyMembershipsOfNovels>,
        ): Document? {
            val key = novelKey(novel.family, novel.remote_url)
            val marked = novel.sync_dirty
            val joined = memberships.mapNotNull { row -> row.toPush()?.let { row to it } }

            val empty = !marked && chapters.isEmpty() && joined.isEmpty()

            return if (empty) null else Document(
                push = novel.toPush(marked, joined.map { it.second }, chapters.map { it.entry.toPush(it.finishes) }),
                novel = SentNovel(novel.id, key, novel.sync_version, marked),
                chapters = chapters.map { (entry, finishes) ->
                    entry.toSent(chapterKey(novel.family, novel.remote_url, entry.remote_url), finishes)
                },
                memberships = joined.map { (row, _) ->
                    SentMembership(row.novel_id, row.category_id, row.uuid, row.sync_version)
                },
            )
        }
    }
}
