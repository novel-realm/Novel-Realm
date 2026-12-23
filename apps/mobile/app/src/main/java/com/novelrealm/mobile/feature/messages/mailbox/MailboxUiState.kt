package com.novelrealm.mobile.feature.messages.mailbox

import androidx.annotation.StringRes
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.PreferencesRequest
import com.novelrealm.client.model.ReportReason
import com.novelrealm.mobile.core.data.messagecache.CachedInbox
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.feature.messages.info.ReportStep
import java.time.Instant
import java.util.UUID

internal enum class MailboxCommand(@StringRes val active: Int, @StringRes val inactive: Int) {
    Archive(R.string.messages_mailbox_unarchive_label, R.string.messages_mailbox_archive_label),
    Mute(R.string.messages_mailbox_unmute_label, R.string.messages_mailbox_mute_label),
    Pin(R.string.messages_mailbox_unpin_label, R.string.messages_mailbox_pin_label);

    fun isActive(chat: DirectConversationResponse) = when (this) {
        Archive -> chat.archived
        Mute -> chat.muted
        Pin -> chat.pinned
    }

    fun patch(value: Boolean) = when (this) {
        Archive -> PreferencesRequest(archived = value)
        Mute -> PreferencesRequest(muted = value)
        Pin -> PreferencesRequest(pinned = value)
    }

    fun label(chat: DirectConversationResponse) = if (isActive(chat)) active else inactive
}

/** The report or block step opened on a request from the list; no [report] means the block step. */
internal data class RequestSafety(val chat: DirectConversationResponse, val report: ReportStep? = null,
    val blocking: Boolean = false)

/** A filter of the mailbox, and the folder its list reads. */
internal enum class MailboxFilter(@StringRes val label: Int, val folder: Mailbox) {
    All(R.string.messages_mailbox_filter_all_label, Mailbox.Inbox),
    Unread(R.string.messages_mailbox_filter_unread_label, Mailbox.Unread),
    Requests(R.string.messages_mailbox_filter_requests_label, Mailbox.Requests),
    Archived(R.string.messages_mailbox_filter_archived_label, Mailbox.Archived);

    companion object {
        /** The filter a route names by its folder, « Toutes » for the inbox. */
        fun of(folder: String): MailboxFilter = entries.firstOrNull { it.folder.name == folder } ?: All
    }
}

internal data class MailboxUiState(
    val folder: Mailbox,
    val query: String = "",
    val searching: Boolean = query.isNotEmpty(),
    val rows: List<DirectConversationResponse> = emptyList(),
    val nextPage: NextPage = NextPage(),
    val loading: Boolean = true,
    val error: UiText? = null,
    val notices: List<NrNotice> = emptyList(),
    val typingUntil: Map<Long, Instant> = emptyMap(),
    val answering: Set<Long> = emptySet(),
    val safety: RequestSafety? = null,
    private val droppedDuringLoad: Set<Long> = emptySet(),
    private val answered: String = "",
) {
    /** The rows the list shows: under « Non lues », one marked read from the list leaves it at once. */
    val shownRows: List<DirectConversationResponse> get() =
        if (folder == Mailbox.Unread) rows.filter { it.unreadCount > 0 } else rows

    val canCompose: Boolean get() = !searching && (folder == Mailbox.Inbox || folder == Mailbox.Unread)

    val pagingEnabled: Boolean get() = !loading && error == null

    /** The rows of the pages read can all leave the list, read, archived or deleted, with older pages left. */
    val canCheckOlder: Boolean get() = pagingEnabled && nextPage.canStart()

    /** Nothing to show for this search: no rows, or those of another one, which would pass for its results. */
    val lacksRows: Boolean get() = rows.isEmpty() || answered != query

    fun started(more: Boolean): MailboxUiState =
        if (more) copy(nextPage = nextPage.started(), droppedDuringLoad = emptySet())
        else copy(loading = true, error = null, nextPage = nextPage.copy(loading = false),
            droppedDuringLoad = emptySet())

    /** The rows stay through a failed refresh of the same search. */
    fun failed(more: Boolean, reason: UiText): MailboxUiState =
        if (more) copy(nextPage = nextPage.failed(reason), droppedDuringLoad = emptySet())
        else copy(loading = false, error = reason, droppedDuringLoad = emptySet(),
            rows = if (lacksRows) emptyList() else rows)

    /** The inbox kept on the device stands in for the server's until it answers. */
    fun standingIn(inbox: CachedInbox): MailboxUiState {
        val unanswered = loading || error != null

        return if (unanswered && query.isEmpty() && lacksRows)
            copy(rows = inbox.rows, nextPage = NextPage(inbox.next), answered = "")
        else this
    }

    fun refused(reason: UiText): MailboxUiState =
        copy(notices = notices + NrNotice(UUID.randomUUID().toString(), reason))

    fun markedRead(chatId: Long): MailboxUiState =
        copy(rows = rows.map { row -> if (row.id == chatId) row.copy(unreadCount = 0) else row })

    /** An older response can still include a conversation just deleted, or a request just answered or blocked. */
    fun without(chatId: Long): MailboxUiState =
        copy(rows = rows.filterNot { it.id == chatId },
            droppedDuringLoad = if (loading || nextPage.loading) droppedDuringLoad + chatId else droppedDuringLoad)

    fun loaded(more: Boolean, items: List<DirectConversationResponse>, cursor: String?): MailboxUiState {
        val visible = if (droppedDuringLoad.isEmpty()) items else items.filterNot { it.id in droppedDuringLoad }
        val conversations = if (more) rows + visible else visible
        val next = when {
            more -> nextPage.advanced(cursor)
            cursor == nextPage.cursor -> nextPage
            else -> NextPage(cursor)
        }

        return copy(rows = conversations.distinctBy { it.id }, nextPage = next, loading = false,
            droppedDuringLoad = emptySet(), answered = query)
    }

    fun typing(chatId: Long, now: Instant): Boolean = typingUntil[chatId]?.isAfter(now) == true
}

internal fun MailboxUiState.blocked(chatId: Long): MailboxUiState =
    without(chatId).copy(safety = null)

internal fun MailboxUiState.accepted(chatId: Long): MailboxUiState =
    without(chatId).copy(answering = answering - chatId)

internal fun MailboxUiState.changed(chat: DirectConversationResponse, command: MailboxCommand): MailboxUiState {
    val removed = command == MailboxCommand.Archive && when (folder) {
        Mailbox.Inbox, Mailbox.Unread -> chat.archived
        Mailbox.Archived -> !chat.archived
        Mailbox.Requests -> false
    }

    return if (removed) copy(rows = rows.filterNot { it.id == chat.id })
    else copy(rows = rows.map { if (it.id == chat.id) chat else it })
}

/** Marks [chatId] as typing until [until], or stops it when [until] is null. */
internal fun MailboxUiState.withTyping(chatId: Long, until: Instant?): MailboxUiState =
    copy(typingUntil = if (until == null) typingUntil - chatId else typingUntil + (chatId to until))

internal sealed interface MailboxAction {
    data class Search(val value: String?) : MailboxAction
    data class Change(val chat: DirectConversationResponse, val command: MailboxCommand) : MailboxAction
    data class MarkRead(val chat: DirectConversationResponse) : MailboxAction
    data class Accept(val chat: DirectConversationResponse) : MailboxAction
    data class OpenSafety(val chat: DirectConversationResponse, val block: Boolean) : MailboxAction
    data object CloseSafety : MailboxAction
    data class Report(val reason: ReportReason) : MailboxAction
    data object Block : MailboxAction
    data object Start : MailboxAction
    data object Stop : MailboxAction
    data object Retry : MailboxAction
    data object More : MailboxAction
    data object RetryMore : MailboxAction
    data class NoticeTaken(val id: String) : MailboxAction
}
