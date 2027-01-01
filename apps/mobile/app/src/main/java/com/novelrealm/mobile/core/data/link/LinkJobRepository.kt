package com.novelrealm.mobile.core.data.link

import app.cash.sqldelight.async.coroutines.awaitAsList
import app.cash.sqldelight.async.coroutines.awaitAsOne
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.database.Link_job as LinkJobRow
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.designsystem.text.UiText
import kotlin.time.Instant

/**
 * Why a novel waits for its server ids. The lane takes the most urgent first: a community surface the member opened,
 * then the reader, then a novel added to the library, then the new chapters of a novel linked before.
 */
enum class LinkReason {
    NEW_CHAPTERS,
    LIBRARY,
    READER,
    COMMUNITY,
    ;

    /** The order of the lane, stored in `link_job.reason`: the higher, the sooner. */
    val priority: Long get() = ordinal.toLong()

    /** The reasons the member waits on, which the lane runs at once rather than when the device allows. */
    val expedited: Boolean get() = this == READER || this == COMMUNITY

    companion object {
        fun of(priority: Long): LinkReason = entries.firstOrNull { it.priority == priority } ?: NEW_CHAPTERS
    }
}

/** Where the report of a novel stands for a member who waits on it, on every surface that needs its server ids. */
enum class LinkStanding {
    /** No report waits: the last one is done, or nobody asked for one. */
    NONE,

    /** The lane reports the novel once the network lets it. */
    WAITING,

    /** The last report failed: the lane goes again later by itself, or at once when the member asks. */
    DELAYED,

    /** The server refused the novel. */
    REFUSED,

    /** The novel is on a server of the reader: it stays private, and no report of it ever leaves. */
    PERSONAL,
    ;

    /** Whether asking again brings the same answer. */
    val refused: Boolean get() = this == REFUSED || this == PERSONAL

    /** Whether waiting longer brings the member nothing. */
    val failed: Boolean get() = this == DELAYED || refused

    /** What every community surface says of a novel the server did not name. */
    val notice: UiText
        get() = UiText.Resource(
            when (this) {
                PERSONAL -> R.string.ui_community_link_personal
                REFUSED -> R.string.ui_community_link_refused
                else -> R.string.ui_community_link_pending
            }
        )

    companion object {
        /** The standing of the novel whose [job] the lane holds, null when it holds none. */
        fun of(job: LinkJobRow?, now: Instant): LinkStanding = when {
            job == null -> NONE
            job.refused_at != null -> if (job.next_at == NEVER) PERSONAL else REFUSED
            job.last_error != null && job.next_at > now.toEpochMilliseconds() -> DELAYED
            else -> WAITING
        }
    }
}

/** The time of a novel the lane leaves alone until the member asks for it. */
private const val NEVER = Long.MAX_VALUE

/** A novel waiting in the link lane: why, from when, how many times it failed, and since when the server refuses it. */
data class LinkJob(
    val novelId: Long,
    val reason: LinkReason,
    val nextAt: Instant,
    val attempts: Long,
    val refusedAt: Instant?,
    val lastError: String?,
)

/**
 * A failed report: when the novel goes again, null when it does not by itself, why, and since when it is refused, if it
 * is. One the server only asked to wait is not [counted], so that its next failure waits no longer for it.
 */
data class LinkFailure(val nextAt: Instant?, val error: String, val refusedAt: Instant? = null,
    val counted: Boolean = true)

/** The novels of the link lane, on this device only: the sync never reads the table. */
class LinkJobRepository(private val handler: DatabaseHandler) {

    /** Asks for [novelId]'s ids by [at]: a novel already waiting keeps the more urgent reason and the earlier time. */
    suspend fun enqueue(novelId: Long, reason: LinkReason, at: Instant) = handler.write {
        database.link_jobQueries.enqueue(novelId, reason.priority, at.toEpochMilliseconds())
    }

    /**
     * Asks for the ids of every library novel the server has not named, of a source installed here, by [at]. A novel
     * already waiting keeps its time: this runs at each opening of an account and must not cut a wait short.
     */
    suspend fun enqueueUnlinkedLibrary(at: Instant) = handler.write {
        database.link_jobQueries.enqueueUnlinkedLibrary(LinkReason.LIBRARY.priority, at.toEpochMilliseconds())
    }

    /** The jobs whose time has come, the most urgent first. */
    suspend fun dueJobs(now: Instant, limit: Long): List<LinkJob> = handler.await {
        link_jobQueries.getDueJobs(now.toEpochMilliseconds(), limit).awaitAsList().map { it.toLinkJob() }
    }

    /** When the next job is due, or null when none goes by itself. */
    suspend fun nextAt(): Instant? = handler.await {
        link_jobQueries.getNextAt().awaitAsOne().next_at?.takeIf { it != NEVER }?.let(Instant::fromEpochMilliseconds)
    }

    suspend fun recordFailure(novelId: Long, failure: LinkFailure) = handler.write {
        val queries = database.link_jobQueries
        val nextAt = failure.nextAt?.toEpochMilliseconds() ?: NEVER
        val refusedAt = failure.refusedAt

        when {
            refusedAt != null ->
                queries.recordRefusal(nextAt, refusedAt.toEpochMilliseconds(), failure.error, novelId)
            failure.counted -> queries.recordFailure(nextAt, failure.error, novelId)
            else -> queries.postpone(nextAt, failure.error, novelId)
        }
    }

    suspend fun remove(novelId: Long) = handler.write { database.link_jobQueries.remove(novelId) }
}

private fun LinkJobRow.toLinkJob() = LinkJob(
    novelId = novel_id,
    reason = LinkReason.of(reason),
    nextAt = Instant.fromEpochMilliseconds(next_at),
    attempts = attempts,
    refusedAt = refused_at?.let(Instant::fromEpochMilliseconds),
    lastError = last_error,
)
