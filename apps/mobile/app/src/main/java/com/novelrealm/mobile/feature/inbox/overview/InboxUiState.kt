package com.novelrealm.mobile.feature.inbox.overview

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.noticequeue.PendingCommit
import com.novelrealm.mobile.core.ui.noticequeue.keys
import com.novelrealm.mobile.core.ui.noticequeue.notices
import java.util.UUID

data class InboxUiState(
    val isLoading: Boolean = true,
    /** Whether the member pulled the list or tried again, rather than a change heard of. */
    val isPulling: Boolean = false,
    val error: UiText? = null,
    val offline: Boolean = false,
    val notifications: List<SocialNoticeResponse> = emptyList(),
    val unreadOnly: Boolean = false,
    val isLoadingMore: Boolean = false,
    val nextCursor: String? = null,
    val unreadCount: Long = 0,
    val reading: Map<String, Boolean> = emptyMap(),
    val readingAll: Boolean = false,
    val notices: List<NrNotice> = emptyList(),
    val pageError: UiText? = null,
    val answering: Set<String> = emptySet(),
    val opening: Set<String> = emptySet(),
    /** The requests refused, by the id of their notice, each until its « Annuler » ends. */
    val refusals: List<PendingCommit<String>> = emptyList(),
) {
    val visibleCount get() = if (readingAll) 0L else
        (unreadCount + notifications.sumOf { difference(it, shownRead(it)) }).coerceAtLeast(0)

    val visibleNotifications get() = notifications.filterNot { it.id in refusals.keys() }.map { row ->
        row.copy(read = readingAll || shownRead(row))
    }.filter { !unreadOnly || !it.read || it.id in opening }

    val shownNotices: List<NrNotice> get() = refusals.notices() + notices

    /**
     * A tap reads its rows before the server answers, for something to happen at once under the finger; a refused
     * request no longer counts either.
     */
    private fun shownRead(row: SocialNoticeResponse) =
        row.id in opening || row.id in refusals.keys() || reading[row.id] ?: row.read
}

/** The request of [member] was answered: its notice is gone from the server. */
internal fun InboxUiState.withoutRequestOf(member: Long): InboxUiState {
    val (answered, others) = notifications.partition {
        it.noticeKind == NoticeKind.FOLLOW_REQUEST && it.actorId == member
    }

    return copy(notifications = others, unreadCount = (unreadCount - answered.count { !it.read }).coerceAtLeast(0))
}

internal fun InboxUiState.withMessage(text: UiText) = copy(notices = notices + NrNotice(UUID.randomUUID().toString(),
    text))

private fun difference(row: SocialNoticeResponse, read: Boolean): Long = when {
    read == row.read -> 0L
    read -> -1L
    else -> 1L
}

/** The lines [ids] once the server answered their write, or every line for null. */
internal fun InboxUiState.afterRead(ids: Set<String>?, read: Boolean, result: ApiResult<Unit>): InboxUiState {
    val finished = if (ids == null) copy(readingAll = false) else copy(reading = reading - ids)

    if (result is ApiResult.Error) return finished.withMessage(result.toUiText())

    val delta = notifications.filter { ids != null && it.id in ids }.sumOf { difference(it, read) }

    return finished.copy(unreadCount = if (ids == null) 0L else (unreadCount + delta).coerceAtLeast(0),
        notifications = notifications.map { if (ids == null || it.id in ids) it.copy(read = read) else it })
}
