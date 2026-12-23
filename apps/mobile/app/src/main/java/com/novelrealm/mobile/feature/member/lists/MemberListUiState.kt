package com.novelrealm.mobile.feature.member.lists

import com.novelrealm.client.model.FollowRequestSummaryResponse
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.core.ui.noticequeue.keys
import com.novelrealm.mobile.core.ui.person.SuggestedReaders
import com.novelrealm.mobile.feature.member.rows.PeoplePage

/**
 * One tab of the member lists, with the rows of the filter [found]. [privateList] says the member's lists are closed
 * to the viewer; [summary] is the requests row of the owner's Followers tab; [ownerPseudo] names the signed-in member
 * when a route has no username; [suggestions] fill the owner's Following tab when it is empty or short; [removals] are
 * the rows taken away whose notice still offers Undo.
 */
data class MemberListUiState(
    val page: PeoplePage<MemberSummaryResponse> = PeoplePage(),
    val query: String = "",
    val found: String = "",
    val refreshing: Boolean = false,
    val privateList: Boolean = false,
    val busy: Set<Long> = emptySet(),
    val notices: List<MemberFeedback> = emptyList(),
    val removals: List<PendingCommit<ListRemoval>> = emptyList(),
    val summary: FollowRequestSummaryResponse? = null,
    val ownerPseudo: String? = null,
    val suggestions: SuggestedReaders? = null,
) {
    /** The rows the list shows: the page less the removals waiting for their notice. */
    val rows: List<MemberSummaryResponse> get() {
        val removed = removals.keys().mapTo(mutableSetOf()) { it.memberId }

        return page.rows.filterNot { it.id in removed }
    }
}

/**
 * An act the member cannot undo alone, removing a follower or refusing a request: the row leaves at once and [command]
 * goes to the server only once the notice ends without Undo, or once the page is gone.
 */
data class ListRemoval(val memberId: Long, val command: MemberCommand)

/** The requests received the tab row counts: a refusal waiting for its notice to end has already left the list. */
internal val MemberListUiState.receivedCount: Long
    get() {
        val refusing = removals.count { it.key.command == MemberCommand.Refuse }

        return (summary?.received ?: 0L) - refusing
    }

/** One request fewer, received, as soon as it is answered, before the server's count confirms it. */
internal fun MemberListUiState.answered() =
    copy(summary = summary?.let { it.copy(received = (it.received - 1).coerceAtLeast(0)) })

internal fun MemberListUiState.withRows(rows: List<MemberSummaryResponse>) = copy(page = page.copy(rows = rows))

internal fun MemberListUiState.without(id: Long) = withRows(page.rows.filterNot { it.id == id })

internal fun MemberListUiState.withRelation(id: Long, relation: MemberRelationStatus) =
    withRows(page.rows.map { if (it.id == id) it.copy(relation = relation) else it })

internal fun MemberListUiState.withMutes(mutes: Map<Long, Boolean>): MemberListUiState {
    if (mutes.isEmpty()) return this

    return withRows(page.rows.map { row -> mutes[row.id]?.let { row.copy(muted = it) } ?: row })
}
