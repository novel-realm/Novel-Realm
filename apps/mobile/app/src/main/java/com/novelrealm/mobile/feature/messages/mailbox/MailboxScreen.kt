package com.novelrealm.mobile.feature.messages.mailbox

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.FloatingButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrFloatingButton
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.icon.NrGlyphs
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyContent
import com.novelrealm.mobile.core.designsystem.placeholder.EmptyScreenCommand
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.date.rememberLocalDay
import com.novelrealm.mobile.core.ui.opening.Opening
import com.novelrealm.mobile.core.ui.opening.ReportOpened
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.paging.NextPageFooter
import com.novelrealm.mobile.feature.messages.chrome.messageFeedback
import com.novelrealm.mobile.feature.messages.entry.ConversationRemoval
import com.novelrealm.mobile.feature.messages.entry.MessageSessionAction
import com.novelrealm.mobile.feature.messages.entry.MessageSessionUiState
import com.novelrealm.mobile.feature.messages.entry.MessageSessionViewModel
import com.novelrealm.mobile.feature.messages.entry.messageSession
import com.novelrealm.mobile.feature.messages.info.BlockEvents
import com.novelrealm.mobile.feature.messages.info.BlockSheet
import com.novelrealm.mobile.feature.messages.info.ReportEvents
import com.novelrealm.mobile.feature.messages.info.MessageReportPanel
import com.novelrealm.mobile.feature.messages.preview.avatar
import java.time.Instant

/** The rows of the chosen filter, the session around them, and what each row can do. */
private data class MailboxPage(val state: MailboxUiState, val session: MessageSessionUiState,
    val nav: MailboxNavigation, val send: (MailboxAction) -> Unit, val tell: (MessageSessionAction) -> Unit,
    val filters: MailboxFilters)

/**
 * The mailbox: the pills choose a filter, each with its own list and its own scroll. A filter keeps its rows in its own
 * ViewModel, so going back to it shows them at once while they refresh.
 */
@Composable
internal fun MailboxScreen(navigation: MailboxNavigation, folder: String, modifier: Modifier = Modifier,
    session: MessageSessionViewModel = messageSession()) {
    var filter by rememberSaveable { mutableStateOf(MailboxFilter.of(folder)) }
    val lists = MailboxFilter.entries.associateWith { rememberLazyListState() }
    val shared by session.uiState.collectAsStateWithLifecycle()

    MailboxFilterScreen(MailboxShell(navigation, shared, session::onAction,
        MailboxFilters(filter, lists.getValue(filter)) { filter = it }), modifier)
}

/** What the mailbox lends the list of each filter: the way out, the session, and the filters. */
private data class MailboxShell(val nav: MailboxNavigation, val session: MessageSessionUiState,
    val tell: (MessageSessionAction) -> Unit, val filters: MailboxFilters)

/** The list of the filter shown, whose ViewModel the filter keys. */
@Composable
private fun MailboxFilterScreen(shell: MailboxShell, modifier: Modifier = Modifier,
    viewModel: MailboxViewModel = viewModel(key = "mailbox-${shell.filters.current.name}",
        factory = MailboxViewModel.factory(shell.filters.current))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.onAction(MailboxAction.Start)
        onPauseOrDispose { viewModel.onAction(MailboxAction.Stop) }
    }

    ReportOpened(Opening.Mailbox, ready = !state.loading)
    MailboxContent(MailboxPage(state, shell.session, shell.nav, viewModel::onAction, shell.tell, shell.filters),
        modifier)
    MailboxSheets(state, viewModel::onAction)
}

@Composable
private fun MailboxContent(page: MailboxPage, modifier: Modifier = Modifier) {
    val state = page.state
    val list = page.filters.list
    val rows = state.shownRows.filterNot { it.id in page.session.removed }
    val feedback = messageFeedback(state.loading && !state.searching, state.writeError ?: state.error,
        rows.isNotEmpty()) { page.send(MailboxAction.Retry) }
    val bar = if (state.searching) null else NrTopBarSpec(stringResource(R.string.messages_mailbox_title),
        page.nav.onBack,
        actions = { MailboxActions({ page.send(MailboxAction.Search("")) }, page.nav.onSettings) })
    val writes = state.folder == Mailbox.Inbox && !state.searching

    NrScreen(NrFrame.Detail(bar), feedback.copy(notices = noticeQueue(page)), modifier) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.searching) SearchBar(state.query) { page.send(MailboxAction.Search(it)) }
            else FilterPills(page.filters, page.session.unread)

            Box(Modifier.weight(1f)) {
                MailboxList(page.copy(state = state.copy(rows = rows)), list)

                if (writes) NewMessageButton(page, Modifier.align(Alignment.BottomEnd))
            }
        }
    }
}

/**
 * An icon alone, as Instagram starts a conversation. The FAB lives in the page while the snackbar lives in the
 * scaffold, which hit-tests the page first: left under a snackbar, the FAB would take the tap meant for « Annuler ».
 * It rises above the snackbar while one shows.
 */
@Composable
private fun NewMessageButton(page: MailboxPage, modifier: Modifier = Modifier) {
    val shown = page.session.notices.isNotEmpty()
    val motion = materialAppearance().motion
    val description = stringResource(R.string.messages_mailbox_new_message_description)
    val lift by animateDpAsState(if (shown) NrSize.touch else NrSpace.none,
        if (motion == NrMotion.Full) tween(Duration.normal) else snap(), label = "fab lift")

    Box(modifier.padding(NrSpace.lg).padding(bottom = lift)) {
        NrFloatingButton(FloatingButtonSpec(description, NrGlyphs.NewMessage, page.nav.onCompose))
    }
}

/** Only deferred removals and errors follow the member between folders. */
private fun noticeQueue(page: MailboxPage) = NrNoticeQueue(page.session.notices) { id, result ->
    page.tell(MessageSessionAction.Resolve(id, result))
}

@Composable
private fun MailboxList(page: MailboxPage, list: LazyListState) {
    val state = page.state
    val day = rememberLocalDay()
    val now = Instant.now()

    if (state.pagingEnabled && state.rows.isNotEmpty() && state.nextPage.canStart()) {
        LoadMoreEffect(list, state.nextPage.cursor) { page.send(MailboxAction.More) }
    }

    LazyColumn(Modifier.fillMaxWidth(), list, PaddingValues(bottom = NrSize.touch + NrSize.bar - NrSpace.xxl)) {
        if (state.folder == Mailbox.Requests && state.rows.isNotEmpty()) item(key = "about") { RequestsAbout() }

        items(state.rows, key = { it.id }) { chat ->
            MailboxRow(MailboxRowSpec(chat, state.folder, day, state.typing(chat.id, now), chat.id in state.answering),
                rowEvents(page, chat))
        }

        if (state.pagingEnabled && state.nextPage.showFooter) {
            item(key = "more") { NextPageFooter(state.nextPage, { page.send(MailboxAction.RetryMore) }) }
        } else if (state.rows.isEmpty() && !state.loading) {
            item(key = "empty") { MailboxEmpty(page) }
        }
    }
}

@Composable
private fun RequestsAbout() {
    NrText(NrTextRole.Meta, stringResource(R.string.messages_mailbox_requests_intro),
        Modifier.padding(horizontal = NrSpace.lg).padding(top = NrSpace.xs, bottom = NrSpace.md),
        NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant))
}

@Composable
private fun LazyItemScope.MailboxEmpty(page: MailboxPage) {
    val state = page.state
    val write = EmptyScreenCommand(stringResource(R.string.messages_mailbox_write_label), NrGlyphs.NewMessage,
        page.nav.onCompose)

    when {
        state.canCheckOlder -> NrButton(
            NrButtonSpec(stringResource(R.string.messages_mailbox_older_label), NrButtonKind.Text),
            { page.send(MailboxAction.More) }, Modifier.fillMaxWidth().padding(NrSpace.lg))
        state.searching -> EmptyContent(stringResource(R.string.messages_mailbox_search_empty),
            Modifier.fillParentMaxSize())
        state.folder == Mailbox.Requests -> EmptyContent(stringResource(R.string.messages_mailbox_requests_empty),
            Modifier.fillParentMaxSize())
        page.filters.current == MailboxFilter.Unread ->
            EmptyContent(stringResource(R.string.messages_mailbox_unread_empty), Modifier.fillParentMaxSize())
        state.folder == Mailbox.Archived -> EmptyContent(stringResource(R.string.messages_mailbox_archived_empty),
            Modifier.fillParentMaxSize())
        else -> EmptyContent(stringResource(R.string.messages_mailbox_empty),
            Modifier.fillParentMaxSize(), listOf(write))
    }
}

private fun rowEvents(page: MailboxPage, chat: DirectConversationResponse) =
    MailboxRowEvents(
        open = { page.nav.onOpen(chat.id) },
        change = { page.send(MailboxAction.Change(chat, it)) },
        markRead = { page.send(MailboxAction.MarkRead(chat)) },
        profile = { page.nav.onMember(chat.member.id) },
        delete = { page.tell(MessageSessionAction.Remove(ConversationRemoval(chat.id, refuse = false))) },
        answer = { accept ->
            if (accept) page.send(MailboxAction.Accept(chat))
            else page.tell(MessageSessionAction.Remove(ConversationRemoval(chat.id, refuse = true)))
        },
        report = { page.send(MailboxAction.OpenSafety(chat, block = false)) },
        block = { page.send(MailboxAction.OpenSafety(chat, block = true)) },
    )

/** The report and block steps opened on a request from the list. */
@Composable
private fun MailboxSheets(state: MailboxUiState, send: (MailboxAction) -> Unit) {
    val safety = state.safety ?: return
    val chat = state.rows.firstOrNull { it.id == safety.chat.id } ?: safety.chat
    val peer = chat.member.avatar().displayName()
    val close = { send(MailboxAction.CloseSafety) }
    val report = safety.report

    if (report != null) MessageReportPanel(report, peer, ReportEvents({ send(MailboxAction.Report(it)) },
        { send(MailboxAction.OpenSafety(chat, block = true)) }, close, canBlock = !chat.readOnly))
    else if (!chat.readOnly) BlockSheet(peer, safety.blocking, BlockEvents({
        send(MailboxAction.Block)
    }, close))
}
