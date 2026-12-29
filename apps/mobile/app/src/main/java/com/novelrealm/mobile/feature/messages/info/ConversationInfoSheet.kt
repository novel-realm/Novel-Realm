package com.novelrealm.mobile.feature.messages.info

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.OutlinedFlag
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceRow
import com.novelrealm.mobile.core.designsystem.choice.NrSwitchRow
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.profileLink
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import com.novelrealm.mobile.feature.messages.preview.avatar

/** The content the conversation sheet shows: its rows, the report, or the block step. */
internal enum class InfoStep { Menu, Report, Block }

internal data class InfoSheetEvents(val send: (ConversationAction) -> Unit, val step: (InfoStep) -> Unit,
    val profile: () -> Unit, val settings: () -> Unit, val exit: NrSheetExit)

/** Everything about the conversation behind the header's info button; toggles keep the sheet open. */
@Composable
internal fun ConversationInfoSheet(state: ConversationUiState, step: InfoStep, events: InfoSheetEvents,
    modifier: Modifier = Modifier) {
    val chat = state.chat ?: return
    val peer = chat.member.avatar().displayName()
    val exit = events.exit.closing {
        if (step == InfoStep.Report) events.send(ConversationAction.DismissReport)
        events.exit.close()
    }

    NrSheet(NrSheetSpec(stringResource(com.novelrealm.mobile.R.string.messages_conversation_title),
        initiallyExpanded = true, allowPartial = false), exit, modifier) {
        when (if (state.readOnly && step == InfoStep.Block) InfoStep.Menu else step) {
            InfoStep.Menu -> InfoRows(chat, events)
            InfoStep.Report -> ReportContent(state.reportStep ?: ReportStep(), peer, ReportEvents(
                { events.send(ConversationAction.Report(it)) }, { events.step(InfoStep.Block) }, exit.close,
                canBlock = !state.readOnly))
            InfoStep.Block -> BlockStep(peer, state.blocking, BlockEvents({ events.send(ConversationAction.Block) },
                { events.step(InfoStep.Menu) }))
        }
    }
}

@Composable
private fun InfoRows(chat: DirectConversationResponse, events: InfoSheetEvents) {
    val send = events.send
    val leave = { action: () -> Unit -> { events.exit.close(); action() } }

    val started = chat.status != ConversationStatus.DRAFT
    val sorted = chat.status == ConversationStatus.ACTIVE || chat.status == ConversationStatus.OUTGOING_REQUEST

    Column {
        PeerRow(chat, leave(events.profile))

        if (started) ToggleRow(stringResource(com.novelrealm.mobile.R.string.messages_mailbox_mute_label),
            Icons.Outlined.NotificationsOff, chat.muted) {
                send(ConversationAction.Mute(it))
        }

        if (sorted) SortingRows(chat, events)

        InfoRow(stringResource(com.novelrealm.mobile.R.string.messages_conversation_settings_label),
            Icons.Outlined.Settings, leave(events.settings))

        if (started) InfoRow(stringResource(com.novelrealm.mobile.R.string.messages_conversation_report_label),
            Icons.Outlined.OutlinedFlag, {
                send(ConversationAction.OpenReport(null))
                events.step(InfoStep.Report)
            })

        if (!chat.readOnly) {
            InfoRow(stringResource(com.novelrealm.mobile.R.string.messages_conversation_block_member_label,
                chat.member.pseudo), Icons.Outlined.Block, { events.step(InfoStep.Block) }, true)
        }

        if (sorted) InfoRow(stringResource(com.novelrealm.mobile.R.string.messages_mailbox_delete_label),
            Icons.Outlined.DeleteOutline,
            leave { send(ConversationAction.DeleteConversation) }, true)
    }
}

/** Pin and archive, which the server takes only once the conversation is accepted. */
@Composable
private fun SortingRows(chat: DirectConversationResponse, events: InfoSheetEvents) {
    val send = events.send

    ToggleRow(stringResource(com.novelrealm.mobile.R.string.messages_mailbox_pin_label), Icons.Outlined.PushPin,
        chat.pinned) { send(ConversationAction.Pin(it)) }
    InfoRow(stringResource(if (chat.archived) com.novelrealm.mobile.R.string.messages_mailbox_unarchive_label
        else com.novelrealm.mobile.R.string.messages_mailbox_archive_label),
        if (chat.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, {
            events.exit.close()
            send(ConversationAction.Archive(!chat.archived))
        })
}

@Composable
private fun PeerRow(chat: DirectConversationResponse, open: () -> Unit) {
    val profileLabel = stringResource(com.novelrealm.mobile.R.string.common_view_profile)
    val identity = chat.member.avatar()
    val link = if (chat.readOnly) Modifier else Modifier.profileLink(identity, open)

    Row(Modifier.fillMaxWidth().then(link)
        .heightIn(min = NrSize.twoLineRow).padding(horizontal = NrSpace.lg, vertical = NrSpace.md)
        .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(identity, NrSize.touch)
        Column {
            NrText(NrTextRole.Item, identity.displayName(),
                options = NrTextOptions(color = MaterialTheme.colorScheme.onSurface))
            if (!chat.readOnly) NrText(NrTextRole.Secondary, profileLabel,
                options = NrTextOptions(color = MaterialTheme.colorScheme.primary))
        }
    }
}

@Composable
private fun ToggleRow(title: String, icon: ImageVector, checked: Boolean, change: (Boolean) -> Unit) {
    NrSwitchRow(NrChoiceRow(title, leading = { RowIcon(icon, false) }), checked, change)
}

@Composable
private fun InfoRow(title: String, icon: ImageVector, onClick: () -> Unit, destructive: Boolean = false) {
    NrListRow(NrRowSpec(title, onClick = onClick, destructive = destructive), leading = { RowIcon(icon, destructive) })
}

@Composable
private fun RowIcon(icon: ImageVector, destructive: Boolean) {
    val colors = MaterialTheme.colorScheme

    NrIcon(NrIconSpec(icon, null), Modifier.size(NrSize.iconAction),
        tint = if (destructive) colors.error else colors.onSurfaceVariant)
}
