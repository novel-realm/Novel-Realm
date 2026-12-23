package com.novelrealm.mobile.core.data.syncapply

import app.cash.sqldelight.async.coroutines.awaitAsOneOrNull
import com.novelrealm.client.model.SyncChapterPull
import com.novelrealm.client.model.SyncNovelPull
import com.novelrealm.client.model.SyncResponse
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.sync.EchoedValue
import com.novelrealm.mobile.core.data.sync.MergedCategory
import com.novelrealm.mobile.core.data.sync.PulledValue
import com.novelrealm.mobile.core.data.sync.acknowledgeChapters
import com.novelrealm.mobile.core.data.sync.acknowledgeNovels
import com.novelrealm.mobile.core.data.sync.acknowledgeSettings
import com.novelrealm.mobile.core.data.sync.applyClearFromSync
import com.novelrealm.mobile.core.data.sync.applyDurationFromSync
import com.novelrealm.mobile.core.data.sync.applyEchoed
import com.novelrealm.mobile.core.data.sync.applyPulled
import com.novelrealm.mobile.core.data.sync.setCategoryServerId
import com.novelrealm.mobile.core.data.syncbatch.SentChapter
import com.novelrealm.mobile.core.data.syncbatch.SentRows
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.database.profile.MetaKeys
import com.novelrealm.mobile.core.database.trace.TraceSection
import com.novelrealm.mobile.core.database.trace.traced
import com.novelrealm.mobile.core.database.write.NovelWriteLocks
import com.novelrealm.mobile.core.database.write.WriteScope
import com.novelrealm.mobile.core.preference.synced.SyncedPreferenceKey

/** About the rows one write transaction applies, so that a tap waits at most one such transaction. */
const val SYNC_CHUNK_ROWS = 500

/** How a page applies: the answer to this device's batch, or another profile's rows copied in by a merge. */
enum class ApplyMode { Sync, Copy }

/**
 * Applies an answer of the server in transactions of about [SYNC_CHUNK_ROWS] rows, so that the screens observing the
 * library re-query at most once per transaction and a member's tap never waits behind the whole page. First what the
 * batch sent loses its mark; then each value: through `*FromEcho` for a row the batch sent and the member left alone
 * since, which takes the server's value whatever its stamp; through `*FromSync` otherwise, which takes it when newer.
 * The rows a page names and the profile lacks are made; the chapter rows of a novel under that novel's lock. A page
 * never moves the newest chapter the server told of, from which the library update asks for the server's list: its
 * chapters are the few the member marked, and the chapters between them would never be asked for.
 */
class SyncResponseApplier(
    private val handler: DatabaseHandler,
    private val locks: NovelWriteLocks,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onCategoryMerged: (MergedCategory) -> Unit = {},
    private val onServerReset: suspend () -> Unit = {},
) {

    /** The profile applied [merges]: what names a category outside of it, as the settings do, follows. */
    fun followMerges(merges: List<MergedCategory>) = merges.forEach(onCategoryMerged)

    /** The server lost what it held: what it took outside of the batches, as the custom covers, goes again. */
    suspend fun followReset() = onServerReset()

    suspend fun apply(response: SyncResponse, sent: SentRows, mode: ApplyMode = ApplyMode.Sync) {
        if (mode == ApplyMode.Sync) acknowledge(sent, response.appliedBatch.toString())

        val index = SentIndex(sent)

        handler.write { applyCategories(response, index, mode) }

        chunks(response.novels).forEach { chunk -> traced(TraceSection.SyncChunk) { applyChunk(chunk, index, mode) } }

        handler.write {
            response.preferences.filter { it.key in SyncedPreferenceKey.keys }.forEach {
                apply(PulledValue.Preference(it.key, it.value, it.at), index.preferences[it.key])

                if (mode == ApplyMode.Copy) markCopiedSetting(null, it.key)
            }

            response.historyClears.forEach { applyClearFromSync(it.scope, it.at) }
        }
    }

    /**
     * Clears the marks of what the batch sent. Each chunk of chapters subtracts the reading time it sent in the
     * transaction that records it acknowledged, so that an answer applied again, after an apply cut short and the
     * batch sent again, subtracts it once.
     */
    private suspend fun acknowledge(sent: SentRows, batchId: String) {
        sent.novels.chunked(SYNC_CHUNK_ROWS).forEach { handler.write { acknowledgeNovels(it) } }

        val done = handler.await { metaQueries.getValue(MetaKeys.ACKNOWLEDGED_CHUNKS).awaitAsOneOrNull() }
            ?.takeIf { it.substringBeforeLast(':') == batchId }?.substringAfterLast(':')?.toIntOrNull() ?: 0

        sent.chapters.chunked(SYNC_CHUNK_ROWS).forEachIndexed { index, chunk ->
            if (index >= done) {
                handler.write {
                    acknowledgeChapters(chunk)
                    database.metaQueries.setValue(MetaKeys.ACKNOWLEDGED_CHUNKS, "$batchId:${index + 1}")
                }
            }
        }

        handler.write { acknowledgeSettings(sent) }
    }

    private suspend fun WriteScope.applyCategories(response: SyncResponse, index: SentIndex, mode: ApplyMode) {
        response.categories.forEach { category ->
            val version = index.categories[category.uuid.toString()]

            category.categoryValues().forEach { apply(it, version) }

            if (category.serverId > 0) setCategoryServerId(category.uuid.toString(), category.serverId)

            if (mode == ApplyMode.Copy) markCopiedSetting(category.uuid.toString(), null)
        }
    }

    private suspend fun applyChunk(chunk: List<NovelSlice>, index: SentIndex, mode: ApplyMode) {
        val held = handler.await {
            chunk.mapNotNull { slice ->
                novelQueries.getNovelByUrlAndSource(HttpSource.generateId(slice.novel.source), slice.novel.url)
                    .awaitAsOneOrNull()?.id
            }
        }

        locks.withAll(held.distinct().sorted()) {
            handler.write { chunk.forEach { applySlice(it, index, mode) } }
        }
    }

    private suspend fun WriteScope.applySlice(slice: NovelSlice, index: SentIndex, mode: ApplyMode) {
        val novel = slice.novel
        val novelId = resolveNovel(novel.source, novel.url, novel.snapshot)

        if (slice.withGroups) {
            novel.novelValues(novelId).forEach { apply(it, index.novels[novelId]) }
            novel.membershipValues(novelId).forEach { apply(it, index.memberships[novelId to it.categoryUuid]) }
            novel.link?.let { database.novel_linkQueries.upsertIds(novelId, it.novelId, it.editionId) }
        }

        val chapterIds = resolveChapters(novelId, slice.chapters, novel.newestFetch(clock()))

        slice.chapters.forEach { chapter ->
            chapterIds[chapter.url]?.let { applyChapter(chapter, it, index.chapters[it], mode) }
        }

        if (mode == ApplyMode.Copy) markCopied(novelId, chapterIds.values)
    }

    private suspend fun WriteScope.applyChapter(
        chapter: SyncChapterPull,
        chapterId: Long,
        sent: SentChapter?,
        mode: ApplyMode,
    ) {
        chapter.markValues(chapterId).forEach { apply(it, sent?.version?.takeIf { sent.marked }) }
        chapter.positionValue(chapterId)?.let { apply(it, sent?.positionVersion) }
        chapter.readingValue(chapterId)?.let { apply(it, sent?.historyVersion) }

        when (mode) {
            ApplyMode.Sync -> applyDurationFromSync(chapterId, chapter.durationTotal)
            ApplyMode.Copy -> addUnsentDuration(chapterId, chapter.durationTotal)
        }

        chapter.link?.let { database.chapter_linkQueries.upsert(chapterId, it.chapterId, it.ordinal.toLong()) }
    }

    private suspend fun WriteScope.apply(value: PulledValue, sentVersion: Long?) {
        if (sentVersion != null) applyEchoed(EchoedValue(value, sentVersion)) else applyPulled(value)
    }
}

/** Part of a novel document: its own groups once, then its chapters a chunk at a time. */
internal class NovelSlice(val novel: SyncNovelPull, val withGroups: Boolean, val chapters: List<SyncChapterPull>) {
    val rows: Int get() = (if (withGroups) 1 + novel.categories.size else 0) + chapters.size
}

/** The documents of a page cut into chunks of about [SYNC_CHUNK_ROWS] rows, a long novel across several. */
internal fun chunks(novels: List<SyncNovelPull>): List<List<NovelSlice>> {
    val slices = novels.flatMap { novel ->
        val groups = 1 + novel.categories.size.coerceAtMost(SYNC_CHUNK_ROWS / 2)
        val parts = novel.chapters.chunked(SYNC_CHUNK_ROWS - groups)

        if (parts.isEmpty()) {
            listOf(NovelSlice(novel, true, emptyList()))
        } else {
            parts.mapIndexed { index, chapters -> NovelSlice(novel, index == 0, chapters) }
        }
    }

    val chunks = mutableListOf<MutableList<NovelSlice>>()
    var rows = 0

    slices.forEach { slice ->
        if (chunks.isEmpty() || rows + slice.rows > SYNC_CHUNK_ROWS) {
            chunks += mutableListOf<NovelSlice>()
            rows = 0
        }

        chunks.last() += slice
        rows += slice.rows
    }

    return chunks
}

/** Holds the locks of [ids], taken in that order, around [block]. */
internal suspend fun <T> NovelWriteLocks.withAll(ids: List<Long>, block: suspend () -> T): T =
    if (ids.isEmpty()) block() else withLock(ids.first()) { withAll(ids.drop(1), block) }

/** What a batch sent, by the local row the answer names: the version it was sent at, for the echo. */
private class SentIndex(sent: SentRows) {
    val novels: Map<Long, Long> = sent.novels.filter { it.marked }.associate { it.id to it.version }
    val chapters = sent.chapters.associateBy { it.id }
    val memberships = sent.memberships.associate { (it.novelId to it.uuid) to it.version }
    val categories = sent.categories.associate { it.uuid to it.version }
    val preferences = sent.preferences.associate { it.key to it.version }
}
