package com.novelrealm.mobile.feature.inbox.overview

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.appbar.AppBar
import com.novelrealm.mobile.core.designsystem.appbar.AppBarOptions
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.chip.NrFilterPills
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.connectivity.networkAvailable
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.refresh.PullRefresh
import com.novelrealm.mobile.core.designsystem.refresh.PullRefreshSpec
import com.novelrealm.mobile.core.designsystem.scaffold.Scaffold
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldOptions
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.date.rememberLocalDay
import com.novelrealm.mobile.feature.inbox.alerts.KIND_ACCEPTED
import com.novelrealm.mobile.feature.inbox.alerts.KIND_FOLLOWER
import com.novelrealm.mobile.feature.inbox.alerts.KIND_REQUEST
import com.novelrealm.mobile.feature.inbox.alerts.NoticeEvents
import com.novelrealm.mobile.feature.inbox.alerts.NoticeGroup
import com.novelrealm.mobile.feature.inbox.alerts.NoticeRow
import com.novelrealm.mobile.feature.inbox.alerts.NoticeRowSpec
import com.novelrealm.mobile.feature.inbox.alerts.groupNotices
import com.novelrealm.mobile.feature.inbox.feed.FeedList
import com.novelrealm.mobile.feature.inbox.feed.FeedPage
import com.novelrealm.mobile.feature.inbox.feed.FeedSpec
import com.novelrealm.mobile.core.data.inbox.notificationDestination

@Composable
fun InboxScreen(navigation: InboxNavigation, modifier: Modifier = Modifier,
    viewModel: InboxViewModel = viewModel(factory = InboxViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    InboxContent(state, { action ->
        when (action) {
            InboxAction.Back -> navigation.onBack()
            is InboxAction.OpenMember -> navigation.onOpenMember(action.id)
            is InboxAction.Open -> viewModel.onAction(if (navigation.open(action, state.viewerId)) action
                else InboxAction.Unavailable)
            else -> viewModel.onAction(action)
        }
    }, modifier)
}

/**
 * A comment opens the reader at its place; a follow opens the member, and several new followers the list of the
 * [viewer]'s followers.
 */
private fun InboxNavigation.open(row: InboxAction.Open, viewer: Long?): Boolean {
    val notice = row.notice
    val destination = when (notice.kind) {
        KIND_FOLLOWER -> viewer?.takeIf { row.ids.size > 1 }?.let { onOpenFollowers(it, row.ids.size) }
            ?: notice.actorId?.let(onOpenMember)
        KIND_ACCEPTED, KIND_REQUEST -> notice.actorId?.let(onOpenMember)
        else -> notificationDestination(notice)?.let(onOpenChapter)
    }

    return destination != null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InboxContent(uiState: InboxUiState, onAction: (InboxAction) -> Unit, modifier: Modifier = Modifier) {
    val filters = listOf(NrChoice(false, stringResource(R.string.inbox_overview_filter_all_label)),
        NrChoice(true, stringResource(R.string.inbox_overview_filter_unread_label)))
    val queue = NrNoticeQueue(uiState.notices) { id, _ -> onAction(InboxAction.MessageShown(id)) }
    val day = rememberLocalDay()
    val rows = uiState.visibleNotifications
    val groups = remember(rows, day) { groupNotices(rows, day.zone) }

    Scaffold(modifier, bars = ScaffoldBars(topBar = { scroll -> InboxBar(uiState.visibleCount > 0, onAction, scroll) },
        snackbarHost = { NrSnackbarHost(queue) }), options = ScaffoldOptions(containerColor =
        MaterialTheme.colorScheme.surface)) { insets ->
        Column(Modifier.padding(insets)) {
            NrFilterPills(NrChoiceGroup(filters, uiState.unreadOnly), { onAction(InboxAction.ShowUnreadOnly(it)) },
                Modifier.padding(horizontal = NrSpace.lg))
            val pull = PullRefreshSpec(uiState.isLoading && rows.isNotEmpty(), true, { onAction(InboxAction.Retry) })

            PullRefresh(pull) {
                InboxRows(uiState, InboxRowsData(groups, day), onAction)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InboxBar(unread: Boolean, onAction: (InboxAction) -> Unit, scroll: TopAppBarScrollBehavior) {
    AppBar(stringResource(R.string.inbox_overview_title), options = AppBarOptions(
        navigateUp = { onAction(InboxAction.Back) },
        scrollBehavior = scroll, actions = {
            val status = if (unread) NrButtonStatus.Ready else NrButtonStatus.Disabled

            NrIconButton(NrIconButtonSpec(stringResource(R.string.inbox_overview_mark_all_read_description),
                Icons.Outlined.DoneAll, state = status), { onAction(InboxAction.MarkAllRead) })
        }))
}

private data class InboxRowsData(val groups: List<NoticeGroup>, val day: LocalDay)

@Composable
private fun InboxRows(state: InboxUiState, data: InboxRowsData, onAction: (InboxAction) -> Unit) {
    val empty = stringResource(if (state.unreadOnly) R.string.inbox_feed_unread_empty else R.string.inbox_feed_empty)
    val page = FeedPage(data.groups, state.isLoading, state.error, state.offline && !networkAvailable(),
        state.isLoadingMore, state.nextCursor != null && !state.readingAll, state.pageError)
    val spec = FeedSpec<NoticeGroup>({ it.lead.id }, { it.lead.createdAt },
        empty, { onAction(InboxAction.Retry) },
        { onAction(InboxAction.LoadMore) }, emptyIcon = Icons.Outlined.NotificationsNone)

    FeedList(page, spec, data.day) { group ->
        val lead = group.lead
        NoticeRow(NoticeRowSpec(group, lead.id in state.answering), NoticeEvents(
            open = { onAction(InboxAction.Open(lead, group.ids)) },
            changeRead = { onAction(InboxAction.ChangeRead(group.ids, !group.read)) },
            openMember = { onAction(InboxAction.OpenMember(it)) },
            answer = { onAction(InboxAction.AnswerRequest(lead, it)) },
        ))
    }
}
