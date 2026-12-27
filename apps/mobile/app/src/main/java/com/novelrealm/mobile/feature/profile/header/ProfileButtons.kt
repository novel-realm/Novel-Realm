package com.novelrealm.mobile.feature.profile.header

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.novelrealm.client.model.MemberAction
import com.novelrealm.client.model.MemberAudience
import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.MessagingReach
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberCommand
import com.novelrealm.mobile.core.data.account.followCommand
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrOutlinedIconButton
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceTint
import com.novelrealm.mobile.core.ui.profilecard.FollowPill
import com.novelrealm.mobile.core.ui.profilecard.FollowPillSpec
import com.novelrealm.mobile.core.ui.profilecard.FollowRelation
import com.novelrealm.mobile.feature.profile.alerts.ProfileBell
import com.novelrealm.mobile.feature.profile.overview.ProfileAction
import com.novelrealm.mobile.feature.profile.overview.ProfileUiState

private val followActions = setOf(MemberAction.FOLLOW, MemberAction.REQUEST_FOLLOW, MemberAction.UNFOLLOW,
    MemberAction.CANCEL_REQUEST)

@Composable
internal fun ProfileButtons(state: ProfileUiState, actions: ProfileHeaderActions) {
    val profile = state.profile ?: return

    if (state.preview || MemberAction.EDIT in profile.actions) return

    val command = profile.member.relation.followCommand()
    val writes = !profile.blocked && profile.audience != MemberAudience.LIMITED

    FlowRow(horizontalArrangement = Arrangement.spacedBy(NrSpace.xs, Alignment.End),
        itemVerticalAlignment = Alignment.CenterVertically) {
        if (writes && state.reach?.reach != MessagingReach.CLOSED) {
            NrOutlinedIconButton(
                NrIconButtonSpec(stringResource(R.string.profile_message_label), Icons.Outlined.MailOutline),
                { message(state, actions) })
        }

        if (command != null && profile.actions.any { it in followActions }) {
            ProfileBell(profile.member.pseudo, state.alerts, state.busy || state.savingAlerts) {
                actions.onAction(ProfileAction.Alerts(it))
            }

            FollowPill(FollowPillSpec(relation(profile, command), state.busy),
                { actions.onAction(ProfileAction.Change(command)) }, Modifier.padding(start = NrSpace.xs))
        }
    }
}

/** Back to the conversation the profile was opened from, else into the existing one, else a new one. */
private fun message(state: ProfileUiState, actions: ProfileHeaderActions) {
    val navigation = actions.navigation
    val id = state.profile?.member?.id ?: return
    val existing = state.reach?.conversationId
    val back = navigation.onBack

    when {
        state.fromConversation && back != null -> back()
        existing != null -> navigation.onConversation(existing)
        else -> navigation.onMessage(id)
    }
}

internal fun relation(profile: MemberProfileResponse, command: MemberCommand): FollowRelation = when {
    command == MemberCommand.Unfollow -> FollowRelation.Following
    command == MemberCommand.CancelRequest -> FollowRelation.Pending
    MemberAction.REQUEST_FOLLOW in profile.actions -> FollowRelation.Request
    else -> FollowRelation.None
}

/**
 * The pencil on the avatar's edge that opens the editor, in the profile's colour. It draws small, ringed with the
 * page as the avatar is, and keeps a full touch target centred on it.
 */
@Composable
internal fun AvatarEditBadge(tint: Color, onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val reach = (NrSize.touch - NrSize.iconState) / 2

    Box(Modifier.offset(x = reach, y = reach).size(NrSize.touch).clickable(
        role = Role.Button, onClickLabel = stringResource(R.string.profile_edit_label), onClick = onEdit),
        contentAlignment = Alignment.Center) {
        NrSurface(NrSurfaceSpec(shape = NrShape.circle, tint = NrSurfaceTint(tint, colors.onPrimary)),
            Modifier.size(NrSize.iconState).border(NrLayout.focusStroke, colors.background, NrShape.circle)) {
            Box(contentAlignment = Alignment.Center) {
                NrIcon(NrIconSpec(Icons.Outlined.Edit, stringResource(R.string.profile_edit_label), NrSize.iconMeta))
            }
        }
    }
}
