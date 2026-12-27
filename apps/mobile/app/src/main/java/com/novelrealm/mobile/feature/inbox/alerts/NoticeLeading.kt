package com.novelrealm.mobile.feature.inbox.alerts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Feed
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.Mail
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Accents
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar

private val NoticeLeadingSize = NrAvatarSize.list
private val StackedSize = NrSocialGeometry.compactAvatar
private val BadgeSize = NrSize.iconCompact
private val BadgeIconSize = NrSocialGeometry.badgeGlyph
private val BadgeRing = NrLayout.focusStroke

/**
 * The leading slot of a row: who acted, with the kind of the event on its corner. The
 * overlapping pieces are cut out of each other by a [ring] of the row's own background, which changes as it is read.
 */
@Composable
internal fun NoticeLeading(group: NoticeGroup, events: NoticeEvents, ring: Color) {
    Box(Modifier.size(NoticeLeadingSize)) {
        when {
            group.actors.size > 1 -> AvatarStack(group.actors, ring)
            else -> ActorAvatar(group.actors.firstOrNull(), events.openMember)
        }

        KindBadge(group.lead.noticeKind, ring)
    }
}

@Composable
private fun ActorAvatar(actor: AvatarIdentity?, openMember: (Long) -> Unit) {
    val member = actor?.userId
    val viewProfileLabel = stringResource(R.string.inbox_notice_open_profile_description)
    val open = if (member == null) Modifier else
        Modifier.clickable(role = Role.Button, onClickLabel = viewProfileLabel) { openMember(member) }

    UserAvatar(actor ?: AvatarIdentity(null, null, null), NoticeLeadingSize, open)
}

/** Two of the people, the latest in front, as Instagram stacks the likes of a post. */
@Composable
private fun BoxScope.AvatarStack(actors: List<AvatarIdentity>, ring: Color) {
    UserAvatar(actors[1], StackedSize, Modifier.align(Alignment.TopStart))
    UserAvatar(actors[0], StackedSize, Modifier.align(Alignment.BottomEnd).border(BadgeRing, ring, NrShape.circle))
}

@Composable
private fun BoxScope.KindBadge(kind: NoticeKind, ring: Color) {
    val (icon, fill) = badgeOf(kind)

    Box(Modifier.align(Alignment.BottomEnd).offset(NrSpace.xs, NrSpace.xs).size(BadgeSize)
        .border(BadgeRing, ring, NrShape.circle)
        .background(fill, NrShape.circle), contentAlignment = Alignment.Center) {
        NrIcon(NrIconSpec(icon, null), Modifier.size(BadgeIconSize), tint = materialColors().onMedia)
    }
}

private fun badgeOf(kind: NoticeKind): Pair<ImageVector, Color> = when (kind) {
    NoticeKind.FOLLOWED_POST -> Icons.Filled.Feed to Accents.azure.base
    NoticeKind.COMMENT_REPLY, NoticeKind.POST_REPLY, NoticeKind.POST_COMMENT_REPLY, NoticeKind.FOLLOWED_REPLY ->
        Icons.Filled.ChatBubble to Accents.violet.base
    NoticeKind.MENTION, NoticeKind.POST_MENTION, NoticeKind.POST_COMMENT_MENTION ->
        Icons.Filled.AlternateEmail to Accents.violet.base
    NoticeKind.REACTION, NoticeKind.POST_LIKE, NoticeKind.DM_REACTION, NoticeKind.POST_COMMENT_REACTION ->
        Icons.Filled.Favorite to Accents.crimson.base
    NoticeKind.NEW_FOLLOWER, NoticeKind.FOLLOW_REQUEST -> Icons.Filled.PersonAdd to Accents.azure.base
    NoticeKind.FOLLOW_REQUEST_ACCEPTED -> Icons.Filled.HowToReg to Accents.azure.base
    NoticeKind.DM_ACCEPTED, NoticeKind.DM_REQUEST, NoticeKind.DIRECT_MESSAGE ->
        Icons.Filled.Mail to Accents.azure.base
    NoticeKind.UNKNOWN -> Icons.Filled.Notifications to Accents.amber.base
}
