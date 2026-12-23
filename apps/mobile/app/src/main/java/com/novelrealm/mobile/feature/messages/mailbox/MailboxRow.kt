package com.novelrealm.mobile.feature.messages.mailbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.OutlinedFlag
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messagecache.readOnly
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.badge.NrBadge
import com.novelrealm.mobile.core.designsystem.badge.NrBadgeSpec
import com.novelrealm.mobile.core.designsystem.badge.display
import com.novelrealm.mobile.core.designsystem.focusmenu.NrFocusMenu
import com.novelrealm.mobile.core.designsystem.focusmenu.NrFocusMenuSpec
import com.novelrealm.mobile.core.designsystem.gesture.NrPressActions
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeCommand
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeRow
import com.novelrealm.mobile.core.designsystem.gesture.NrSwipeSpec
import com.novelrealm.mobile.core.designsystem.gesture.nrPress
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.date.chatListTime
import com.novelrealm.mobile.feature.messages.preview.avatar
import com.novelrealm.mobile.feature.messages.preview.messageExcerpt
import com.novelrealm.mobile.feature.messages.preview.ownPrefix
import com.novelrealm.mobile.feature.messages.preview.previewLine
import com.novelrealm.mobile.feature.messages.preview.resolveText
import com.novelrealm.mobile.feature.messages.preview.rowDescription
import com.novelrealm.mobile.feature.messages.preview.sharedTitle

private val RowHeight = NrSocialGeometry.conversationHeight

internal data class MailboxRowSpec(val chat: DirectConversationResponse, val folder: Mailbox, val day: LocalDay,
    val typing: Boolean = false, val answering: Boolean = false, val refused: Boolean = false)

internal data class MailboxRowEvents(
    val open: () -> Unit,
    val change: (MailboxCommand) -> Unit,
    val markRead: () -> Unit,
    val profile: () -> Unit,
    val delete: () -> Unit,
    val answer: (Boolean) -> Unit,
    val report: () -> Unit,
    val block: () -> Unit,
)

/** A conversation of a list: a swipe mutes or archives, a long press lifts it with its actions. */
@Composable
internal fun MailboxRow(row: MailboxRowSpec, events: MailboxRowEvents, modifier: Modifier = Modifier) {
    var menu by remember(row.chat.id) { mutableStateOf(false) }
    val chat = row.chat
    val mute = MailboxCommand.Mute
    val archive = MailboxCommand.Archive
    val swipes = row.folder != Mailbox.Requests
    val openLabel = stringResource(R.string.messages_mailbox_open_description)
    val actionsLabel = stringResource(R.string.messages_mailbox_actions_description)

    NrSwipeRow(NrSwipeSpec(chat.id,
        start = NrSwipeCommand(stringResource(mute.label(chat)), if (chat.muted) Icons.Outlined.Notifications
            else Icons.Outlined.NotificationsOff) { events.change(mute) },
        end = NrSwipeCommand(stringResource(archive.label(chat)), if (chat.archived) Icons.Outlined.Unarchive
            else Icons.Outlined.Archive) { events.change(archive) },
        enabled = swipes, hasActionMenu = true), modifier) {
        NrFocusMenu(NrFocusMenuSpec(menu, rowActions(row, events)), { menu = false }) {
            RowBody(row, Modifier.nrPress(NrPressActions(
                openLabel, events.open, actionsLabel) { menu = true }))
        }
    }
}

@Composable
private fun RowBody(row: MailboxRowSpec, modifier: Modifier = Modifier) {
    val chat = row.chat
    val time = chat.lastMessage?.let { chatListTime(it.createdAt, row.day) }?.resolve().orEmpty()
    val description = rowDescription(row, time)

    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).then(modifier)
        .heightIn(min = RowHeight).padding(horizontal = NrSpace.lg, vertical = NrSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(chat.member.avatar(), NrAvatarSize.chat)

        Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = description },
            verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
            NameLine(chat, time)
            PreviewLine(row)
        }
    }
}

/** The name, a pin when the conversation is pinned, and the time at the end, in the accent while it waits. */
@Composable
private fun NameLine(chat: DirectConversationResponse, time: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        PinnedName(chat)

        if (time.isNotEmpty()) RowTime(time, loud = chat.unreadCount > 0 && !chat.muted)
    }
}

@Composable
private fun RowScope.PinnedName(chat: DirectConversationResponse) {
    val colors = MaterialTheme.colorScheme

    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(NrSpace.xs),
        verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.Body, chat.member.avatar().displayName(), Modifier.weight(1f, fill = false),
            NrTextOptions(color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = if (chat.unreadCount > 0) FontWeight.Bold else FontWeight.Medium))

        if (chat.pinned) NrIcon(NrIconSpec(Icons.Outlined.PushPin, null), Modifier.size(NrSize.iconMeta),
            tint = colors.onSurfaceVariant)
    }
}

@Composable
private fun RowTime(time: String, loud: Boolean) {
    val colors = MaterialTheme.colorScheme

    NrText(NrTextRole.Meta, time,
        options = NrTextOptions(color = if (loud) colors.primary else colors.onSurfaceVariant, maxLines = 1,
            fontWeight = if (loud) FontWeight.Medium else FontWeight.Normal))
}

/**
 * « Non envoyé » while a message to this member was refused, else the last message, or what a shared novel is called
 * after a book; the unread count or the muted bell at the end.
 */
@Composable
private fun PreviewLine(row: MailboxRowSpec) {
    val chat = row.chat
    val colors = MaterialTheme.colorScheme
    val unread = chat.unreadCount > 0
    val ink = if (unread) colors.onSurface else colors.onSurfaceVariant
    val shared = chat.sharedTitle()

    Row(horizontalArrangement = Arrangement.spacedBy(NrSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(NrSpace.xs + NrSpace.hair),
            verticalAlignment = Alignment.CenterVertically) {
            when {
                row.refused -> PreviewText(stringResource(R.string.messages_status_unsent), colors.error)
                row.typing -> PreviewText(stringResource(R.string.messages_conversation_typing_state), colors.primary)
                shared != null -> {
                    chat.ownPrefix()?.resolve()?.let { PreviewText(it, ink, weighted = false) }

                    NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.MenuBook, null), Modifier.size(NrSize.iconMeta),
                        tint = ink)
                    PreviewText(shared, ink)
                }
                else -> PreviewText(chat.previewLine().resolveText().messageExcerpt(), ink)
            }
        }

        UnreadMark(row)
    }
}

@Composable
private fun RowScope.PreviewText(text: String, ink: Color, weighted: Boolean = true) {
    NrText(NrTextRole.Secondary, text, if (weighted) Modifier.weight(1f, fill = false) else Modifier,
        NrTextOptions(color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis))
}

/** A request shows a dot; a conversation its count, in the accent or grey with a crossed bell when muted. */
@Composable
private fun UnreadMark(row: MailboxRowSpec) {
    val chat = row.chat
    val colors = MaterialTheme.colorScheme

    if (chat.muted) NrIcon(NrIconSpec(Icons.Outlined.NotificationsOff, null), Modifier.size(NrSize.iconMeta),
        tint = colors.onSurfaceVariant)

    when {
        chat.unreadCount <= 0 -> Unit
        row.folder == Mailbox.Requests -> NrBadge(NrBadgeSpec.Dot())
        else -> NrBadgeSpec.Count(chat.unreadCount).display()?.let { CountPill(it, chat.muted) }
    }
}

@Composable
private fun CountPill(count: String, muted: Boolean) {
    val colors = MaterialTheme.colorScheme

    Box(Modifier.sizeIn(minWidth = NrSize.iconInline, minHeight = NrSize.iconInline).clip(NrShape.pill)
        .background(if (muted) colors.outlineVariant else colors.primary)
        .padding(horizontal = NrSpace.sm - NrSpace.hair), contentAlignment = Alignment.Center) {
        NrText(NrTextRole.Meta, count, options = NrTextOptions(color = if (muted) colors.onSurface
            else colors.onPrimary, fontWeight = FontWeight.Bold, maxLines = 1))
    }
}

/** The long press of a row: each action only where it applies, none asking for a confirmation. */
@Composable
private fun rowActions(row: MailboxRowSpec, events: MailboxRowEvents): List<NrMenuItemSpec> {
    val chat = row.chat

    if (row.folder == Mailbox.Requests) return listOfNotNull(
        NrMenuItemSpec(stringResource(R.string.messages_mailbox_accept_label), { events.answer(true) },
            Icons.Outlined.Check).takeUnless { chat.readOnly },
        NrMenuItemSpec(stringResource(R.string.messages_mailbox_decline_label), { events.answer(false) },
            Icons.Outlined.Close),
        NrMenuItemSpec(stringResource(R.string.messages_mailbox_report_label), events.report,
            Icons.Outlined.OutlinedFlag),
        NrMenuItemSpec(stringResource(R.string.messages_mailbox_block_label), events.block, Icons.Outlined.Block,
            destructive = true).takeUnless { chat.readOnly },
    )

    return listOfNotNull(
        NrMenuItemSpec(stringResource(R.string.messages_mailbox_mark_read_label), events.markRead,
            Icons.Outlined.DoneAll).takeIf { chat.unreadCount > 0 },
        NrMenuItemSpec(stringResource(MailboxCommand.Pin.label(chat)),
            { events.change(MailboxCommand.Pin) },
            Icons.Outlined.PushPin),
        NrMenuItemSpec(stringResource(MailboxCommand.Mute.label(chat)),
            { events.change(MailboxCommand.Mute) },
            if (chat.muted) Icons.Outlined.Notifications else Icons.Outlined.NotificationsOff),
        NrMenuItemSpec(stringResource(MailboxCommand.Archive.label(chat)),
            { events.change(MailboxCommand.Archive) },
            if (chat.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive),
        NrMenuItemSpec(stringResource(R.string.messages_mailbox_view_profile_label), events.profile,
            Icons.Outlined.Person).takeUnless { chat.readOnly },
        NrMenuItemSpec(stringResource(R.string.messages_mailbox_delete_label), events.delete,
            Icons.Outlined.DeleteOutline, destructive = true),
    )
}
