package com.novelrealm.mobile.core.data.syncrun

import com.novelrealm.client.model.SyncCategoryMerge
import com.novelrealm.client.model.SyncCategoryPull
import com.novelrealm.client.model.SyncCategoryPush
import com.novelrealm.client.model.SyncChapterLink
import com.novelrealm.client.model.SyncChapterPull
import com.novelrealm.client.model.SyncChapterPush
import com.novelrealm.client.model.SyncClamped
import com.novelrealm.client.model.SyncCover
import com.novelrealm.client.model.SyncEntity
import com.novelrealm.client.model.SyncFavorite
import com.novelrealm.client.model.SyncFinished
import com.novelrealm.client.model.SyncFlag
import com.novelrealm.client.model.SyncGroup
import com.novelrealm.client.model.SyncGroup.BOOKMARK
import com.novelrealm.client.model.SyncGroup.CATEGORY_FLAGS
import com.novelrealm.client.model.SyncGroup.CATEGORY_NAME
import com.novelrealm.client.model.SyncGroup.CATEGORY_ORDER
import com.novelrealm.client.model.SyncGroup.CHAPTER_FLAGS
import com.novelrealm.client.model.SyncGroup.CUSTOM_COVER
import com.novelrealm.client.model.SyncGroup.FAVORITE
import com.novelrealm.client.model.SyncGroup.FINISHED
import com.novelrealm.client.model.SyncGroup.HISTORY
import com.novelrealm.client.model.SyncGroup.MEMBERSHIP
import com.novelrealm.client.model.SyncGroup.MOVED_TO
import com.novelrealm.client.model.SyncGroup.POSITION
import com.novelrealm.client.model.SyncHistoryClear
import com.novelrealm.client.model.SyncMembership
import com.novelrealm.client.model.SyncMove
import com.novelrealm.client.model.SyncNovelLink
import com.novelrealm.client.model.SyncNovelPull
import com.novelrealm.client.model.SyncNovelPush
import com.novelrealm.client.model.SyncNumber
import com.novelrealm.client.model.SyncPosition
import com.novelrealm.client.model.SyncPreference
import com.novelrealm.client.model.SyncReading
import com.novelrealm.client.model.SyncRejection
import com.novelrealm.client.model.SyncRejectionKind
import com.novelrealm.client.model.SyncRequest
import com.novelrealm.client.model.SyncResponse
import com.novelrealm.client.model.SyncSnapshot
import com.novelrealm.client.model.SyncText
import com.novelrealm.client.model.SyncWorkMerge
import com.novelrealm.mobile.core.network.ApiResult
import java.util.Locale
import java.util.UUID

/** A novel of the account on the server, its groups stamped and its chapters by address. */
class ServerNovel(val source: String, val url: String, var snapshot: SyncSnapshot, var id: Long) {
    var favorite: Stamped<Long?>? = null
    var notes: Stamped<String>? = null
    var flags: Stamped<Long>? = null
    var moved: Stamped<Pair<String?, String?>>? = null
    var cover: Stamped<String?>? = null
    val members = mutableMapOf<UUID, Stamped<Boolean>>()
    val chapters = linkedMapOf<String, ServerChapter>()
    var seq = 0L
}

class ServerChapter(val name: String, val number: Double, val id: Long) {
    var read: Stamped<Boolean>? = null
    var bookmark: Stamped<Boolean>? = null
    var finished: Stamped<Long?>? = null
    val finishes = sortedSetOf<Long>()
    var position: Stamped<Pair<Int, Int>>? = null
    var reading: Stamped<Long?>? = null
    var duration = 0L
    var seq = 0L
}

class ServerCategory(val uuid: UUID, val serverId: Long) {
    var name: Stamped<String>? = null
    var order: Stamped<Long>? = null
    var flags: Stamped<Long>? = null
    var deletedAt: Long? = null
    var mergedInto: UUID? = null
    var seq = 0L
}

/** What one batch made the server say beside its rows, and whether it changed rows it did not name. */
private class Said {
    val clamped = mutableListOf<SyncClamped>()
    val rejected = mutableListOf<SyncRejection>()
    val categoryMerges = mutableListOf<SyncCategoryMerge>()
    var changedUnnamed = false
    var before = 0L
    var after = 0L
}

/**
 * The seqs around a batch, as `SyncPageService.Seqs`: the page reads up to [before], and a pull that read everything
 * goes on from [after], or from [before] when the batch changed rows its echo does not carry.
 */
private class Window(val before: Long, val after: Long, val changedUnnamed: Boolean) {
    val resumeFrom: Long get() = if (changedUnnamed) before else after
}

/**
 * The server of the sync for one account, in memory, as `module.sync` behaves: it applies a batch once by its id, by
 * the rules of [ServerRules], answers the echo of what the batch named and a page of the rows past the cursor up to
 * the seqs before the batch, which goes on from before them when the batch changed rows it did not name (a clear of
 * the history, a merge of categories), refuses what its validation would, merges two categories of one name, sends a
 * membership of a merged category to the one it went into, and answers `reset` to a device whose last batch it lost.
 * The tests drive it to lose an answer, to change something during a push, to merge two works, or to refuse a source.
 */
class FakeSyncServer(var now: () -> Long = System::currentTimeMillis, private val pageSize: Int = 50) : SyncTransport {

    val requests = mutableListOf<SyncRequest>()
    val novels = linkedMapOf<String, ServerNovel>()
    val categories = linkedMapOf<UUID, ServerCategory>()
    val refusedSources = mutableSetOf<String>()
    var notesLimit = Int.MAX_VALUE
    var loseNextAnswer = false
    var beforeAnswer: suspend () -> Unit = {}

    private var seq = 0L
    private var ids = 0L
    private val preferences = mutableMapOf<String, Pair<Stamped<String>, Long>>()
    val clears = mutableMapOf<String, Pair<Long, Long>>()
    private val workMerges = mutableListOf<Pair<SyncWorkMerge, Long>>()
    private val categoryMergeLog = mutableListOf<Pair<SyncCategoryMerge, Long>>()
    private val said = mutableMapOf<UUID, Said>()
    private val lastBatchOf = mutableMapOf<UUID, UUID>()

    override suspend fun send(request: SyncRequest): ApiResult<SyncResponse> {
        requests += request

        val response = answer(request)

        beforeAnswer()

        if (loseNextAnswer) {
            loseNextAnswer = false

            return ApiResult.Error(null, "The answer was lost")
        }

        return ApiResult.Success(response)
    }

    /** The server forgets the batches it acknowledged, as a restore from a backup does. */
    fun forgetBatches() {
        said.clear()
        lastBatchOf.clear()
    }

    /** An administrator merged the work [absorbed] into [kept]. */
    fun mergeWorks(kept: Long, absorbed: Long) {
        novels.values.filter { it.id == absorbed }.forEach { it.id = kept }
        workMerges += SyncWorkMerge(absorbed = absorbed, kept = kept) to ++seq
    }

    private fun answer(request: SyncRequest): SyncResponse {
        val device = request.deviceId
        val last = request.lastBatchId

        if (last != null && last != lastBatchOf[device] && last !in said) return reset(request)

        val replay = request.batchId in said
        val words = said.getOrPut(request.batchId) {
            Said().also {
                it.before = seq
                apply(request, it)
                it.after = seq
            }
        }

        val cursor = request.cursor?.toLongOrNull() ?: 0
        val window = if (replay) Window(seq, seq, false) else Window(words.before, words.after, words.changedUnnamed)

        lastBatchOf[device] = request.batchId

        return respond(request, words, cursor, window)
    }

    private fun reset(request: SyncRequest) = SyncResponse(
        appliedBatch = request.batchId, categories = emptyList(), categoryMerges = emptyList(), clamped = emptyList(),
        cursor = "0", historyClears = emptyList(), merges = emptyList(), more = false, novels = emptyList(),
        preferences = emptyList(), rejected = emptyList(), reset = true, serverTime = now(),
    )

    private fun apply(request: SyncRequest, words: Said) {
        val by = request.deviceId.toString()

        request.historyClears.forEach { push -> refusal(push)?.let { words.rejected += it } ?: clear(push, by, words) }
        request.categories.forEach { category(it, by, words) }
        request.preferences.forEach { preference(it, by, words) }
        request.novels.forEach { novel ->
            refusal(novel)?.let { words.rejected += it } ?: novel(novel, by, words)
        }

        mergeCategoriesOfOneName(words)
    }

    /** A clear of a novel of a refused source, as one the quota of the account leaves no room for. */
    private fun refusal(clear: SyncHistoryClear): SyncRejection? {
        val source = clear.scope.substringBefore('|')
        val kind = SyncRejectionKind.SYNC_QUOTA_REACHED

        if (source !in refusedSources) return null

        return SyncRejection(categoryUuid = null, chapterUrl = null, entity = SyncEntity.HISTORY_CLEAR,
            message = kind.value, preferenceKey = null, reason = kind, retryable = true, source = source,
            url = clear.scope.substringAfter('|'))
    }

    private fun refusal(novel: SyncNovelPush): SyncRejection? {
        val kind = when {
            novel.source in refusedSources -> SyncRejectionKind.SYNC_SOURCE_INVALID
            (novel.notes?.value?.length ?: 0) > notesLimit -> SyncRejectionKind.SYNC_NOTES_TOO_LONG
            else -> return null
        }

        return SyncRejection(categoryUuid = null, chapterUrl = null, entity = SyncEntity.NOVEL, message = kind.value,
            preferenceKey = null, reason = kind, retryable = false, source = novel.source, url = novel.url)
    }

    private fun stamper(by: String, words: Said, where: (SyncGroup) -> SyncClamped) = Stamper(by, words, now(), where)

    private fun novel(push: SyncNovelPush, by: String, words: Said) {
        val key = "${push.source}|${push.url}"
        val novel = novels.getOrPut(key) { ServerNovel(push.source, push.url, push.snapshot, ++ids) }
        val stamp = stamper(by, words) { SyncClamped(null, null, it, null, push.source, push.url) }
        val before = novelState(novel)

        push.favorite?.let { novel.favorite = ServerRules.favorite(novel.favorite, stamp(it.addedAt, it.at, FAVORITE)) }
        push.notes?.let { novel.notes = ServerRules.merge(novel.notes, stamp(it.value, it.at, SyncGroup.NOTES)) }
        push.chapterFlags?.let { novel.flags = ServerRules.merge(novel.flags, stamp(it.value, it.at, CHAPTER_FLAGS)) }
        push.movedTo?.let { novel.moved = ServerRules.merge(novel.moved, stamp(it.source to it.url, it.at, MOVED_TO)) }
        push.customCover?.let { novel.cover = ServerRules.merge(novel.cover, stamp(it.sha256, it.at, CUSTOM_COVER)) }
        push.categories.forEach {
            val uuid = followMerges(it.uuid) ?: return@forEach

            ServerRules.merge(novel.members[uuid], stamp(it.member, it.at, MEMBERSHIP))?.let { merged ->
                novel.members[uuid] = merged
            }
        }

        if (novelState(novel) != before) novel.seq = ++seq

        push.chapters.forEach { chapter(novel, it, by, words) }
    }

    private fun chapter(novel: ServerNovel, push: SyncChapterPush, by: String, words: Said) {
        val chapter = novel.chapters.getOrPut(push.url) { ServerChapter(push.name, push.number, ++ids) }
        val stamp = stamper(by, words) { SyncClamped(null, push.url, it, null, novel.source, novel.url) }
        val before = chapterState(chapter)

        push.read?.let { chapter.read = ServerRules.merge(chapter.read, stamp(it.value, it.at, SyncGroup.READ)) }
        push.bookmark?.let { chapter.bookmark = ServerRules.merge(chapter.bookmark, stamp(it.value, it.at, BOOKMARK)) }
        push.finished?.let { chapter.finished = ServerRules.merge(chapter.finished, stamp(it.value, it.at, FINISHED)) }
        chapter.finishes += push.finishes.orEmpty()
        push.position?.let {
            chapter.position = ServerRules.merge(chapter.position, stamp(it.block to it.offset, it.at, POSITION))
        }

        push.history?.let {
            chapter.reading = ServerRules.reading(chapter.reading, stamp(it.readAt, it.at, HISTORY), clearedAt(novel))
        }

        chapter.duration += push.durationAdd

        if (chapterState(chapter) != before) chapter.seq = ++seq
    }

    /** The category a membership naming [uuid] goes to, the one it was merged into; null when deleted otherwise. */
    private fun followMerges(uuid: UUID): UUID? {
        var category = categories[uuid] ?: return uuid

        while (true) category = category.mergedInto?.let(categories::get) ?: break

        return category.uuid.takeIf { category.deletedAt == null }
    }

    private fun clearedAt(novel: ServerNovel): Long? =
        listOfNotNull(clears["*"]?.first, clears["${novel.source}|${novel.url}"]?.first).maxOrNull()

    private fun clear(push: SyncHistoryClear, by: String, words: Said) {
        val at = maxOf(push.at, clears[push.scope]?.first ?: 0)

        clears[push.scope] = at to ++seq
        novels.values.filter { push.scope == "*" || push.scope == "${it.source}|${it.url}" }.forEach { novel ->
            novel.chapters.values.filter { (it.reading?.at ?: Long.MAX_VALUE) <= at }.forEach {
                it.reading = Stamped(null, at, by)
                it.seq = ++seq
                words.changedUnnamed = true
            }
        }
    }

    private fun category(push: SyncCategoryPush, by: String, words: Said) {
        val category = categories.getOrPut(push.uuid) { ServerCategory(push.uuid, ++ids) }
        val stamp = stamper(by, words) { SyncClamped(push.uuid, null, it, null, null, null) }

        push.name?.let { category.name = ServerRules.merge(category.name, stamp(it.value, it.at, CATEGORY_NAME)) }
        push.order?.let { category.order = ServerRules.merge(category.order, stamp(it.value, it.at, CATEGORY_ORDER)) }
        push.flags?.let { category.flags = ServerRules.merge(category.flags, stamp(it.value, it.at, CATEGORY_FLAGS)) }
        push.deletedAt?.let { category.deletedAt = maxOf(it, category.deletedAt ?: 0) }
        category.seq = ++seq
    }

    private fun preference(push: SyncPreference, by: String, words: Said) {
        val stamp = stamper(by, words) { SyncClamped(null, null, it, push.key, null, null) }
        val merged = ServerRules.merge(preferences[push.key]?.first, stamp(push.value, push.at, SyncGroup.PREFERENCE))
            ?: return

        preferences[push.key] = merged to ++seq
    }

    /** Two live categories of one name, whatever its case, become the older one. */
    private fun mergeCategoriesOfOneName(words: Said) {
        val live = categories.values.filter { it.deletedAt == null && it.name != null }
        val byName = live.groupBy { it.name?.value.orEmpty().lowercase(Locale.ROOT) }.values.filter { it.size > 1 }

        byName.forEach { group ->
            val kept = group.minBy { it.serverId }

            group.filter { it !== kept }.forEach { absorbed ->
                absorbed.deletedAt = now()
                absorbed.mergedInto = kept.uuid
                absorbed.seq = ++seq
                words.changedUnnamed = true
                novels.values.forEach { novel -> moveMembership(novel, absorbed.uuid, kept.uuid) }

                val merge = SyncCategoryMerge(absorbed = absorbed.uuid, kept = kept.uuid)

                words.categoryMerges += merge
                categoryMergeLog += merge to seq
            }
        }
    }

    private fun moveMembership(novel: ServerNovel, absorbed: UUID, kept: UUID) {
        val moving = novel.members.remove(absorbed) ?: return
        val moved = moving.copy(at = maxOf(moving.at, now()))

        ServerRules.merge(novel.members[kept], moved)?.let { novel.members[kept] = it }
        novel.seq = ++seq
    }

    /**
     * The echo of what [request] named, then the page of the rows past [cursor] up to the seqs before the batch, as
     * the server leaves the batch's own seqs to the echo.
     */
    private fun respond(request: SyncRequest, words: Said, cursor: Long, window: Window): SyncResponse {
        val upTo = window.before
        val inPage = { rowSeq: Long -> rowSeq > cursor && rowSeq <= upTo }
        val named = request.novels.associateBy { "${it.source}|${it.url}" }
        val refused = words.rejected.map { "${it.source}|${it.url}" }.toSet()
        val echo = named.filterKeys { it !in refused }.map { (key, push) ->
            document(novels.getValue(key), push.chapters.map { it.url }.toSet(), inPage)
        }

        val seqsOf = { novel: ServerNovel -> (listOf(novel.seq) + novel.chapters.values.map { it.seq }).filter(inPage) }
        val changed = novels.filterKeys { it !in named }.values.filter { seqsOf(it).isNotEmpty() }
            .sortedBy { novel -> seqsOf(novel).max() }
        val page = changed.take(pageSize)
        val more = changed.size > pageSize
        val next = if (more) page.maxOf { seqsOf(it).max() } else window.resumeFrom
        val scopes = request.historyClears.map { it.scope }.toSet()

        return SyncResponse(
            appliedBatch = request.batchId,
            categories = categories.values.filter { category ->
                inPage(category.seq) || request.categories.any { it.uuid == category.uuid }
            }
                .map(::categoryPull),
            categoryMerges = (words.categoryMerges + categoryMergeLog.filter { inPage(it.second) }.map { it.first })
                .distinct(),
            clamped = words.clamped,
            cursor = next.toString(),
            historyClears = clears.filter { inPage(it.value.second) || it.key in scopes }
                .map { SyncHistoryClear(it.value.first, it.key) },
            merges = workMerges.filter { it.second > cursor }.map { it.first },
            more = more || window.changedUnnamed,
            novels = echo + page.map { novel -> document(novel, null, inPage) },
            preferences = preferences.filter { (key, value) ->
                inPage(value.second) || request.preferences.any { it.key == key }
            }.map { SyncPreference(it.value.first.at, it.key, it.value.first.value) },
            rejected = words.rejected,
            reset = false,
            serverTime = now(),
        )
    }

    /** A novel with the chapters the batch [named], echoed, and those of the page. */
    private fun document(novel: ServerNovel, named: Set<String>?, inPage: (Long) -> Boolean): SyncNovelPull =
        SyncNovelPull(
            categories = novel.members.map { (uuid, member) -> SyncMembership(member.at, member.value, uuid) },
            chapterFlags = novel.flags?.let { SyncNumber(it.at, it.value) },
            chapters = novel.chapters.filter { (url, chapter) -> named.orEmpty().contains(url) || inPage(chapter.seq) }
                .map { (url, chapter) -> chapterPull(url, chapter) },
            customCover = novel.cover?.let { SyncCover(it.at, it.value) },
            favorite = novel.favorite?.let { SyncFavorite(addedAt = it.value, at = it.at) },
            link = SyncNovelLink(editionId = novel.id, novelId = novel.id),
            movedTo = novel.moved?.let { SyncMove(it.at, it.value.first, it.value.second) },
            notes = novel.notes?.let { SyncText(it.at, it.value) },
            snapshot = novel.snapshot,
            source = novel.source,
            url = novel.url,
        )

    private fun chapterPull(url: String, chapter: ServerChapter) = SyncChapterPull(
        bookmark = chapter.bookmark?.let { SyncFlag(it.at, it.value) },
        durationTotal = chapter.duration,
        finished = chapter.finished?.let { SyncFinished(it.at, it.value) },
        history = chapter.reading?.let { SyncReading(it.at, it.value) },
        link = SyncChapterLink(chapterId = chapter.id, ordinal = chapter.number.toInt()),
        name = chapter.name,
        number = chapter.number,
        position = chapter.position?.let { SyncPosition(it.at, it.value.first, it.value.second) },
        read = chapter.read?.let { SyncFlag(it.at, it.value) },
        url = url,
    )

    private fun categoryPull(category: ServerCategory) = SyncCategoryPull(
        deletedAt = category.deletedAt,
        flags = category.flags?.let { SyncNumber(it.at, it.value) },
        name = category.name?.let { SyncText(it.at, it.value) },
        order = category.order?.let { SyncNumber(it.at, it.value) },
        serverId = category.serverId,
        uuid = category.uuid,
    )

    private fun novelState(novel: ServerNovel): List<Any?> =
        listOf(novel.favorite, novel.notes, novel.flags, novel.moved, novel.cover, novel.members.toMap())

    private fun chapterState(chapter: ServerChapter): List<Any?> =
        listOf(chapter.read, chapter.bookmark, chapter.finished, chapter.position, chapter.reading, chapter.duration)
}

/** Stamps the groups of one entry with the device that sent them, lowering a stamp from a fast clock. */
private class Stamper(
    private val by: String,
    private val words: Said,
    private val now: Long,
    private val where: (SyncGroup) -> SyncClamped,
) {
    operator fun <T> invoke(value: T, at: Long, group: SyncGroup): Stamped<T> {
        val bounded = ServerRules.clamp(at, now)

        if (bounded != at) words.clamped += where(group)

        return Stamped(value, bounded, by)
    }
}
