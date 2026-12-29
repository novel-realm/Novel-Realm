package com.novelrealm.mobile.core.ui.sendto

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarCell
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarMark
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Opacity
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar

@Composable
internal fun RecipientCell(person: Recipient, mark: NrAvatarMark, onClick: () -> Unit) {
    val cell = Modifier.clip(NrShape.medium).alpha(if (person.enabled) 1f else Opacity.disabledInk)
    val target = if (mark == NrAvatarMark.Action) {
        val reason = if (person.enabled) null else stringResource(person.stateLabel(mark))

        cell.clickable(enabled = person.enabled, role = Role.Button, onClick = onClick)
            .semantics { if (reason != null) stateDescription = reason }
    } else {
        val state = stringResource(person.stateLabel(mark))

        cell.toggleable(mark != NrAvatarMark.None, enabled = person.canToggle(mark), role = Role.Checkbox) {
            onClick()
        }.semantics { stateDescription = state }
    }

    NrAvatarCell(person.pseudo, target, mark) {
        UserAvatar(AvatarIdentity(person.id, person.pseudo, person.avatarUrl), NrAvatarSize.card)
    }
}

internal fun Recipient.canToggle(mark: NrAvatarMark): Boolean =
    enabled && mark != NrAvatarMark.Sent && mark != NrAvatarMark.Waiting

internal fun Recipient.stateLabel(mark: NrAvatarMark): Int = when (mark) {
    NrAvatarMark.None, NrAvatarMark.Action -> when {
        enabled -> R.string.messages_send_not_selected_state
        pending -> R.string.messages_compose_request_pending_state
        else -> R.string.messages_compose_cannot_receive_state
    }
    NrAvatarMark.Picked -> R.string.messages_send_selected_state
    NrAvatarMark.Sent -> R.string.messages_status_sent
    NrAvatarMark.Waiting -> R.string.messages_status_waiting
    NrAvatarMark.Failed -> R.string.messages_send_failed_state
}
