package com.novelrealm.mobile.core.data.libraryupdate.run

import com.novelrealm.client.model.EditionAfterRequest
import com.novelrealm.client.model.EditionChaptersRequest
import com.novelrealm.client.model.EditionChaptersResponse
import com.novelrealm.mobile.core.data.chapter.Chapter
import com.novelrealm.mobile.core.data.chapterlookup.GetChaptersByNovelId
import com.novelrealm.mobile.core.data.chaptermark.SetReadStatus
import com.novelrealm.mobile.core.data.chaptersync.InsertServerChapters
import com.novelrealm.mobile.core.data.chaptersync.ServerChapter
import com.novelrealm.mobile.core.data.serverlist.EditionCursor
import com.novelrealm.mobile.core.data.serverlist.toServerChapter
import com.novelrealm.mobile.core.preference.library.LibraryPreferences
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.withTimeoutOrNull

/** The server's editions this step can never ask for in one call. */
private const val EDITIONS_PER_CALL = 200

/** What the server step reads and writes: the editions to ask for, the call, and the insert of what it answers. */
class ServerStepParts(
    val requestSync: () -> Unit,
    val cursors: suspend () -> List<EditionCursor>,
    val chaptersAfter: suspend (EditionChaptersRequest) -> List<EditionChaptersResponse>?,
    val insert: suspend (Long, List<ServerChapter>) -> List<Chapter>,
)

/**
 * What the step brought: the chapters it announced per novel, how many editions it asked for, how long it took, and
 * whether the server answered within the budget.
 */
data class ServerStepResult(
    val announced: Map<Long, List<Chapter>>,
    val editions: Int,
    val elapsed: Duration,
    val answered: Boolean,
)

/**
 * For signed-in members, scheduled updates request a sync and ask the server for new chapters of linked novels
 * in the queue. The phone checks the sites at the same time.
 */
class ServerFirstStep(
    private val parts: ServerStepParts,
    private val budget: Duration = BUDGET,
    private val time: TimeSource = TimeSource.Monotonic,
) {

    suspend fun run(queuedIds: Set<Long>): ServerStepResult {
        val start = time.markNow()

        parts.requestSync()

        val cursors = parts.cursors().filter { it.novelId in queuedIds }
        val byEdition = cursors.associateBy { it.editionId }
        val announced = mutableMapOf<Long, List<Chapter>>()
        val answered = withTimeoutOrNull(budget) {
            cursors.chunked(EDITIONS_PER_CALL).all { chunk -> ask(chunk, byEdition, announced) }
        } == true

        return ServerStepResult(announced.toMap(), cursors.size, start.elapsedNow(), answered)
    }

    private suspend fun ask(chunk: List<EditionCursor>, byEdition: Map<Long, EditionCursor>,
        announced: MutableMap<Long, List<Chapter>>): Boolean {
        val request = EditionChaptersRequest(chunk.map { EditionAfterRequest(it.editionId, it.afterChapterId) })
        val editions = parts.chaptersAfter(request) ?: return false

        editions.forEach { edition ->
            val novelId = byEdition[edition.editionId]?.novelId ?: return@forEach
            val fresh = parts.insert(novelId, edition.chapters.map { it.toServerChapter() })

            if (fresh.isNotEmpty()) announced[novelId] = fresh
        }

        return true
    }

    private companion object {
        val BUDGET = 2.seconds
    }
}

// A server row can arrive before the site list, which then treats the duplicate as already stored.
internal class ServerChapterUpdate(
    private val insert: InsertServerChapters,
    private val chapters: GetChaptersByNovelId,
    private val mark: SetReadStatus,
    private val preferences: LibraryPreferences,
) {
    suspend fun await(novelId: Long, incoming: List<ServerChapter>): List<Chapter> {
        val added = insert.await(novelId, incoming)
        val choices = preferences.markDuplicateReadChapterAsRead.get()

        if (added.isEmpty() || LibraryPreferences.MARK_DUPLICATE_CHAPTER_READ_NEW !in choices) return added

        val read = chapters.await(novelId).readNumbers()
        val (duplicates, fresh) = added.partition { it.chapterNumber in read }

        mark.await(true, duplicates)

        return fresh
    }
}
