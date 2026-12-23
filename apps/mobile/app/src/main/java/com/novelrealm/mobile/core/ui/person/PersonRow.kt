package com.novelrealm.mobile.core.ui.person

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.button.NrFixedPillWidth
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSize
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.gesture.NrPressActions
import com.novelrealm.mobile.core.designsystem.gesture.nrPress
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonBlock
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.profilecard.FollowPill
import com.novelrealm.mobile.core.ui.profilecard.FollowPillSpec

@Immutable
data class PersonIdentity(val id: Long, val pseudo: String, val avatarUrl: String?)

data class PersonMarks(val followsYou: Boolean = false, val privateProfile: Boolean = false, val self: Boolean = false)

/**
 * What ends a row: a follow pill, an outlined pill of one action such as « Débloquer », which the row's follow event
 * runs, a word for a compact row, or the two answers to a received request.
 */
sealed interface PersonTrailing {
    data object None : PersonTrailing
    data class Follow(val state: FollowPillSpec) : PersonTrailing
    data class Pill(val label: String, val clickLabel: String) : PersonTrailing
    data class Relation(val label: UiText) : PersonTrailing
    data class Answers(val busy: Boolean) : PersonTrailing
}

data class PersonRowSpec(val person: PersonIdentity, val bio: String? = null, val marks: PersonMarks = PersonMarks(),
    val reason: PersonReason? = null, val trailing: PersonTrailing = PersonTrailing.None)

data class PersonRowEvents(val open: () -> Unit, val hold: (() -> Unit)? = null, val follow: () -> Unit = {},
    val answer: (accept: Boolean) -> Unit = {}, val openLabel: String? = null)

/** The font scale from which a follow pill leaves the end of the row for a line of its own, under the text. */
private const val STACKED_SCALE = 1.5f

/**
 * One member, as Instagram lists the readers it suggests: the avatar, then two lines at most, the name and one muted
 * line that says the relation, the reason with its covers or faces, or else the bio; a follow pill of one width ends
 * the row, centred. A tap opens the profile, a long press the row's menu.
 */
@Composable
fun PersonRow(spec: PersonRowSpec, events: PersonRowEvents, modifier: Modifier = Modifier) {
    val person = spec.person
    val stacked = LocalDensity.current.fontScale >= STACKED_SCALE && spec.trailing is PersonTrailing.Follow
    val avatar = AvatarIdentity(person.id, person.pseudo, person.avatarUrl)

    Row(
        modifier.fillMaxWidth().nrPress(
            NrPressActions(events.openLabel ?: stringResource(R.string.ui_person_open_description), events.open,
                stringResource(R.string.ui_person_more_description), events.hold))
        .heightIn(min = NrSize.twoLineRow).padding(horizontal = NrSpace.lg, vertical = NrSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
        UserAvatar(avatar, NrAvatarSize.row)

        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
            Identity(spec)
            DetailLine(spec)

            if (stacked) Trailing(spec.trailing, events)

            if (spec.trailing is PersonTrailing.Answers) RequestAnswerPills(spec.trailing.busy, events.answer)
        }

        if (!stacked) Trailing(spec.trailing, events)
    }
}

@Composable
private fun Identity(spec: PersonRowSpec) {
    val colors = MaterialTheme.colorScheme

    Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.Body, spec.person.pseudo, Modifier.weight(1f, fill = false),
            NrTextOptions(fontWeight = FontWeight.Medium, color = colors.onSurface, maxLines = 1,
                overflow = TextOverflow.Ellipsis))

        if (spec.marks.privateProfile) {
            NrIcon(NrIconSpec(Icons.Outlined.Lock, stringResource(R.string.ui_person_private_description)),
                Modifier.padding(start = NrSpace.xs).size(NrSize.iconMeta), tint = colors.onSurfaceVariant)
        }
    }
}

/** The second line: the covers or faces of the reason, then what [detail] says. */
@Composable
private fun DetailLine(spec: PersonRowSpec) {
    val details = spec.detail() ?: return
    val parts = details.mapIndexed { index, text -> text.personDetail(index > 0 && text == spec.reason?.text()) }
    val text = parts.reduce { line, next -> line + AnnotatedString(" · ") + next }

    Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(NrSpace.sm - NrSpace.hair),
        Alignment.CenterVertically) {
        spec.reason?.let { ReasonFaces(it) }

        NrText(NrTextRole.Meta, text,
            options = NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
                overflow = TextOverflow.Ellipsis))
    }
}

/**
 * What the second line says: « Vous », « Vous suit » or the relation word of a compact row, then the reason, or the
 * bio when there is no reason; null when there is nothing to say.
 */
internal fun PersonRowSpec.detail(): List<UiText>? {
    val relation = (trailing as? PersonTrailing.Relation)?.label
    val lead = listOfNotNull(UiText.Resource(R.string.common_you).takeIf { marks.self },
        UiText.Resource(R.string.ui_person_follows_you_label).takeIf { marks.followsYou && !marks.self }, relation)
    val tail = reason?.text() ?: bio?.foldedBio()?.let { UiText.Raw(it) }

    return (lead.distinct() + listOfNotNull(tail)).takeIf { it.isNotEmpty() }
}

@Composable
private fun Trailing(trailing: PersonTrailing, events: PersonRowEvents) {
    when (trailing) {
        is PersonTrailing.Follow -> FollowPill(trailing.state.copy(size = NrPillSize.Fixed), events.follow)
        is PersonTrailing.Pill -> NrPillButton(NrPillSpec(trailing.label, NrPillStyle.Outlined,
            clickLabel = trailing.clickLabel, size = NrPillSize.Fixed), events.follow)
        else -> Unit
    }
}

/** « Accepter » and « Refuser » under the text of a received follow request; [answer] takes true to accept. */
@Composable
fun RequestAnswerPills(busy: Boolean, answer: (accept: Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.padding(top = NrSpace.sm), horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrPillButton(
            NrPillSpec(stringResource(R.string.common_accept), NrPillStyle.Filled, busy,
                clickLabel = stringResource(R.string.common_accept_request),
                size = NrPillSize.Dense), { answer(true) })
        NrPillButton(
            NrPillSpec(stringResource(R.string.common_decline), NrPillStyle.Outlined,
                clickLabel = stringResource(R.string.common_decline_request),
                size = NrPillSize.Dense), { if (!busy) answer(false) })
    }
}

private val Whitespace = Regex("\\s+")

/** A bio on the lines it is given: its runs of blanks, newlines included, fold into one space. */
internal fun String.foldedBio(): String? = trim().replace(Whitespace, " ").takeIf { it.isNotEmpty() }

private const val NAME_WIDTH = 0.6f
private const val LINE_WIDTH = 0.4f
private val NameHeight = NrSocialGeometry.nameHeight
private val LineGap = NrSocialGeometry.lineGap
private val LineHeight = NrSpace.md

/** A [PersonRow] being loaded: the avatar, the name, one line and the pill, in the row's geometry. */
@Composable
fun PersonRowSkeleton(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().heightIn(min = NrSize.twoLineRow)
        .padding(horizontal = NrSpace.lg, vertical = NrSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
        NrSkeletonBlock(Modifier.size(NrAvatarSize.row).clip(NrShape.circle))

        Column(Modifier.weight(1f)) {
            NrSkeletonBlock(Modifier.fillMaxWidth(NAME_WIDTH).height(NameHeight).clip(NrShape.tiny))
            NrSkeletonBlock(Modifier.padding(top = LineGap).fillMaxWidth(LINE_WIDTH).height(LineHeight)
                .clip(NrShape.tiny))
        }

        NrSkeletonBlock(Modifier.size(NrFixedPillWidth, NrPillSize.Fixed.height).clip(NrShape.pill))
    }
}

/** As many row skeletons as fill a screen, so a first load never shows one lone skeleton at the end of a list. */
@Composable
fun PersonSkeletonList(modifier: Modifier = Modifier, rows: Int = 8) {
    val loading = stringResource(R.string.kit_loading_state)

    Column(modifier.clearAndSetSemantics { contentDescription = loading }) {
        repeat(rows) { PersonRowSkeleton() }
    }
}
