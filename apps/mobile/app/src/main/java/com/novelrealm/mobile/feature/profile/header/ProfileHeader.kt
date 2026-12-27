package com.novelrealm.mobile.feature.profile.header

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.MemberAction
import com.novelrealm.client.model.MemberAudience
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Curve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.ui.profilecard.ProfileHeader as HeroPictures
import com.novelrealm.mobile.core.ui.profilecard.ProfileHero
import com.novelrealm.mobile.core.ui.profilecard.ProfileHeroStyle
import com.novelrealm.mobile.core.ui.profilecard.ProfilePhotoViewer
import com.novelrealm.mobile.feature.profile.overview.ProfileAction
import com.novelrealm.mobile.feature.profile.overview.ProfileNavigation
import com.novelrealm.mobile.feature.profile.overview.ProfileUiState
import com.novelrealm.mobile.feature.profile.overview.memberSinceLabel
import com.novelrealm.mobile.feature.profile.similar.ProfileSimilarArgs
import com.novelrealm.mobile.feature.profile.similar.ProfileSimilarPanel
import java.time.ZoneId

private const val BIO_ALPHA = 0.78f
private const val BIO_LINES = 3

/** What the header's controls do: [onPublications] shows the tab of the member's publications. */
internal data class ProfileHeaderActions(
    val navigation: ProfileNavigation,
    val onPublications: () -> Unit,
    val onAction: (ProfileAction) -> Unit,
)

/** [topInset] is the status bar the banner grows under; [scrolled] how far the header has scrolled away. */
internal data class ProfileHeaderMotion(val topInset: Dp, val scrolled: () -> Float)

@Composable
internal fun ProfileHeader(state: ProfileUiState, actions: ProfileHeaderActions, motion: ProfileHeaderMotion,
    tinted: Boolean = false) {
    val profile = state.profile ?: return
    val member = profile.member
    val readable = profile.audience != MemberAudience.LIMITED
    var viewing by rememberSaveable { mutableStateOf(false) }
    val edits = MemberAction.EDIT in profile.actions && !state.preview
    val tint = MaterialTheme.colorScheme.primary
    val badge: (@Composable BoxScope.() -> Unit)? =
        if (edits) ({ AvatarEditBadge(tint, actions.navigation.onCustomize) }) else null
    val style = ProfileHeroStyle(profile.accent, motion.topInset, motion.scrolled, onAvatar = { viewing = true },
        avatarBadge = badge, actions = { ProfileButtons(state, actions) })

    ProfileHero(HeroPictures(member.pseudo, profile.bannerUrl, member.avatarUrl), style) {
        NrText(NrTextRole.Subhead, member.pseudo, Modifier.padding(horizontal = NrSpace.lg).semantics { heading() },
            NrTextOptions(fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis))
        member.bio?.takeIf { it.isNotBlank() && readable }?.let { ProfileBio(it) }
        memberSinceLabel(profile.memberSince, ZoneId.systemDefault(), LocalConfiguration.current.locales[0])?.let {
            MemberSince(it)
        }

        if (readable) {
            ProfileCounters(state, actions, tinted)
            KnownFollowers(state, actions.navigation)
            ProfileFavorites(state, actions.navigation)
        }

        AnimatedVisibility(state.similar && !state.owner && !state.preview,
            enter = expandVertically(tween(Duration.enter, easing = Curve.standard)),
            exit = shrinkVertically(tween(Duration.exit, easing = Curve.standard))) {
            ProfileSimilarPanel(ProfileSimilarArgs(member.id, actions.navigation, actions.onAction))
        }

        Spacer(Modifier.height(NrSpace.lg))
    }

    member.avatarUrl?.takeIf { viewing }?.let { url ->
        ProfilePhotoViewer(url, stringResource(R.string.profile_photo_description, member.pseudo)) { viewing = false }
    }
}

@Composable
private fun ProfileBio(bio: String) {
    var expanded by rememberSaveable(bio) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    NrText(NrTextRole.Secondary, bio, Modifier.padding(start = NrSpace.lg, top = NrSpace.md, end = NrSpace.lg)
        .clickable(onClickLabel = stringResource(if (expanded) R.string.profile_collapse_bio_label
            else R.string.profile_expand_bio_label)) { expanded = !expanded },
        NrTextOptions(color = colors.onBackground.copy(alpha = BIO_ALPHA),
            overflow = TextOverflow.Ellipsis, maxLines = if (expanded) Int.MAX_VALUE else BIO_LINES))
}

/** The join date as X writes it: one quiet line with a calendar, above the counters. */
@Composable
private fun MemberSince(month: String) {
    val colors = MaterialTheme.colorScheme

    Row(Modifier.padding(start = NrSpace.lg, top = NrSpace.sm, end = NrSpace.lg),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        NrIcon(NrIconSpec(Icons.Outlined.CalendarMonth, null), Modifier.size(NrSize.iconMeta),
            tint = colors.onSurfaceVariant)
        NrText(NrTextRole.Secondary, stringResource(R.string.profile_member_since_message, month),
            options = NrTextOptions(color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis))
    }
}
