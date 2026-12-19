package com.novelrealm.mobile.feature.settings.blocked

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.noticequeue.memberErrors
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.person.PersonRow
import com.novelrealm.mobile.core.ui.person.PersonRowEvents
import com.novelrealm.mobile.core.ui.person.PersonRowSpec
import com.novelrealm.mobile.core.ui.person.PersonTrailing
import com.novelrealm.mobile.core.ui.person.identity

/** Blocks and mutes share one list, with an independent action for each restriction. */
@Composable
internal fun BlockedMembersScreen(navigation: BlockedMembersNavigation, modifier: Modifier = Modifier,
    viewModel: BlockedMembersViewModel = viewModel(factory = BlockedMembersViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val send = viewModel::onAction
    val list = rememberLazyListState()
    val queue = memberErrors(state.notices) { id -> send(BlockedMembersAction.NoticeHandled(id)) }
    ReloadEffect { send(BlockedMembersAction.Load) }

    if (state.canLoadMore) {
        LoadMoreEffect(list) { send(BlockedMembersAction.More) }
    }

    val muted = state.muted
    val title = if (muted) R.string.settings_muted_members_title else R.string.settings_blocked_members_title

    NrScreen(NrFrame.Detail(NrTopBarSpec(stringResource(title), navigation.onBack)),
        NrScreenFeedback(blockedPhase(state) { send(BlockedMembersAction.Load) }, notices = queue), modifier) {
        LazyColumn(Modifier.fillMaxSize(), list, it) {
            items(state.members, key = { member -> member.id }) { member ->
                BlockedRow(member, muted, { navigation.onProfile(member.id) }) {
                    send(BlockedMembersAction.Restore(member))
                }
            }

            if (state.error != null && state.members.isNotEmpty()) item {
                NrButton(NrButtonSpec(stringResource(R.string.common_retry), NrButtonKind.Text), {
                    send(state.retry)
                })
            }
        }
    }
}

@Composable
private fun BlockedRow(member: MemberSummaryResponse, muted: Boolean, open: () -> Unit, restore: () -> Unit) {
    val label = if (muted) R.string.settings_unmute_label else R.string.settings_unblock_label
    val action = if (muted) R.string.settings_unmute_member_label else R.string.settings_unblock_member_label
    val trailing = PersonTrailing.Pill(stringResource(label), stringResource(action, member.pseudo))

    PersonRow(PersonRowSpec(member.identity(), trailing = trailing), PersonRowEvents(open, follow = restore))
}

@Composable
private fun blockedPhase(state: BlockedMembersUiState, retry: () -> Unit): NrPhase {
    val error = state.error

    return when {
        state.members.isNotEmpty() -> NrPhase.Content
        state.loading -> NrPhase.Loading(NrSkeletonPattern.Row)
        error != null -> NrPhase.Error(NrMessage(stringResource(R.string.settings_blocked_load_error),
            error.toUiText().resolve(), NrMessageActionSpec(stringResource(R.string.common_retry), retry)))
        state.muted -> NrPhase.Empty(NrMessage(stringResource(R.string.settings_muted_empty_title),
            stringResource(R.string.settings_muted_empty_message)))
        else -> NrPhase.Empty(NrMessage(stringResource(R.string.settings_blocked_empty_title),
            stringResource(R.string.settings_blocked_empty_message)))
    }
}
