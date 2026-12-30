package com.novelrealm.mobile.feature.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Book
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSize
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.core.ui.avatar.profileLink
import com.novelrealm.mobile.core.ui.date.relativeDayLabel

/** Back, who quoted the passage and when, and the way to the passage itself. */
@Composable
internal fun CardHeader(card: ShownCard, opening: Boolean, events: CardEvents, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.statusBarsPadding()) {
        val narrow = maxWidth / LocalDensity.current.fontScale < NrSocialGeometry.previewWidth
        val pill = NrPillSpec(stringResource(R.string.common_open_novel), NrPillStyle.Glass, opening,
            size = NrPillSize.Bar, icon = Icons.Outlined.Book)

        Row(Modifier.fillMaxWidth().heightIn(min = NrSize.row).padding(start = NrSpace.xs, end = NrSpace.md),
            Arrangement.spacedBy(NrSpace.xs), Alignment.CenterVertically) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.common_back),
                Icons.AutoMirrored.Outlined.ArrowBack), events.navigation.onBack)
            CardSigner(card, events.navigation.onMember, Modifier.weight(1f))
            NrPillButton(pill, { events.onAction(CardAction.OpenNovel) },
                if (narrow) Modifier.widthIn(max = NrPillSize.Bar.height) else Modifier)
        }
    }
}

/** The member's own card says so, without their face. */
@Composable
private fun CardSigner(card: ShownCard, onMember: (Long) -> Unit, modifier: Modifier = Modifier) {
    val author = card.author?.run { AvatarIdentity.of(id, pseudo, avatarUrl, deleted) }
    val link = if (author == null) modifier else modifier.profileLink(author) { author.userId?.let(onMember) }

    Row(link.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        author?.let { UserAvatar(it, NrSocialGeometry.rootAvatar, Modifier.clearAndSetSemantics {}) }

        Column(Modifier.padding(start = if (author == null) NrSpace.sm else NrSpace.md)) {
            val name = author?.displayName() ?: stringResource(R.string.ui_card_mine_label)

            SignerLine(NrTextRole.Section, name)
            card.date?.let { SignerLine(NrTextRole.PostMeta, relativeDayLabel(it).resolve()) }
        }
    }
}

@Composable
private fun SignerLine(role: NrTextRole, text: String) = NrText(role, text, options = NrTextOptions(maxLines = 1,
    overflow = TextOverflow.Ellipsis, color = if (role == NrTextRole.Section) materialColors().ink
        else materialColors().inkMuted))
