package com.novelrealm.mobile.core.data.live

import com.novelrealm.client.model.SourceKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.plus
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import kotlin.time.TimeSource

private const val DISCUSSION_EVENT = "discussion"

/**
 * Something changed in the discussion of a chapter: its comments when [kind] is [SourceKind.CHAPTER_COMMENT], the
 * reactions or comments of the passage [blockIndex] when it is [SourceKind.PASSAGE_COMMENT]. A null [blockIndex] on a
 * passage stands for any of them. The change carries no content: the reader refetches what it shows of it.
 */
data class DiscussionChange(val kind: SourceKind, val blockIndex: Int?)

/** The data of a `discussion` event of the stream. */
@Serializable
private class DiscussionEventData(val kind: SourceKind, val blockIndex: Int? = null)

/** Everything of the discussion may have changed, as after a reconnection: what the stream missed is unknown. */
internal val DISCUSSION_CHANGED = listOf(
    DiscussionChange(SourceKind.CHAPTER_COMMENT, blockIndex = null),
    DiscussionChange(SourceKind.PASSAGE_COMMENT, blockIndex = null),
)

/** The connection the collectors of one chapter share, and the job its sharing coroutine runs in. */
private class SharedChapter(val job: Job, val changes: SharedFlow<DiscussionChange>) {
    var collectors = 0
}

/**
 * The live changes of the discussion of a chapter, from the stream the server pushes them on.
 *
 * The panels of the reader that follow one chapter share one connection, opened in [scope] while one of them at least
 * collects, and closed when none does. A connection that fails is opened again by [ReconnectionPolicy], until the
 * server refuses the stream.
 */
class ChapterLiveRepository(
    private val liveApi: ChapterLiveApi,
    private val scope: CoroutineScope,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {

    private val json = Json { ignoreUnknownKeys = true }
    private val shared = mutableMapOf<Long, SharedChapter>()

    /** The changes of the discussion of [chapterId], for as long as they are collected. */
    fun changes(chapterId: Long): Flow<DiscussionChange> = flow {
        val chapter = acquire(chapterId)

        try {
            emitAll(chapter.changes)
        } finally {
            release(chapterId, chapter)
        }
    }

    /** The changes of [chapterId] over successive connections, each new one after the delay of the policy. */
    internal fun follow(chapterId: Long): Flow<DiscussionChange> = flow {
        val policy = ReconnectionPolicy(timeSource = timeSource)

        while (relay(chapterId, policy)) delay(policy.nextDelay())
    }

    private fun acquire(chapterId: Long): SharedChapter = synchronized(shared) {
        shared.getOrPut(chapterId) { share(chapterId) }.apply { collectors++ }
    }

    // The sharing coroutine of shareIn outlives its last collector, waiting for the next one: the chapter's own job is
    // what ends it, or every chapter read would leave one behind in the scope of the application.
    private fun release(chapterId: Long, chapter: SharedChapter) = synchronized(shared) {
        chapter.collectors--

        if (chapter.collectors == 0) {
            shared.remove(chapterId)
            chapter.job.cancel()
        }
    }

    private fun share(chapterId: Long): SharedChapter {
        val job = Job(scope.coroutineContext[Job])

        return SharedChapter(job, follow(chapterId).shareIn(scope + job, SharingStarted.WhileSubscribed()))
    }

    /** Relays the changes of one connection; answers whether to connect again, false once the server refused. */
    private suspend fun FlowCollector<DiscussionChange>.relay(chapterId: Long, policy: ReconnectionPolicy): Boolean =
        try {
            liveApi.connect(chapterId).collect { signal ->
                when (signal) {
                    LiveSignal.Opened -> if (policy.opened()) DISCUSSION_CHANGED.forEach { emit(it) }
                    is LiveSignal.Received -> signal.event.toDiscussionChange()?.let { emit(it) }
                }
            }

            true
        } catch (_: IOException) {
            true
        } catch (_: LiveStreamRefusedException) {
            false
        }

    // An event this version does not know, a kind it does not know (the client decodes it as
    // UNKNOWN_DEFAULT_OPEN_API rather than failing), or data it cannot read, is skipped rather than ending the stream.
    private fun ServerSentEvent.toDiscussionChange(): DiscussionChange? {
        if (name != DISCUSSION_EVENT) return null

        val event = try {
            json.decodeFromString<DiscussionEventData>(data)
        } catch (_: SerializationException) {
            null
        }

        return event
            ?.takeIf { it.kind != SourceKind.UNKNOWN_DEFAULT_OPEN_API }
            ?.let { DiscussionChange(it.kind, it.blockIndex) }
    }
}
