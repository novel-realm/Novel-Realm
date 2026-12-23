package com.novelrealm.mobile.feature.profile.header

import androidx.annotation.PluralsRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberListTab
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.spacing.WrappingRow
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.count.compactCount
import com.novelrealm.mobile.core.ui.person.FaceStack
import com.novelrealm.mobile.core.ui.person.PersonIdentity
import com.novelrealm.mobile.feature.profile.overview.ProfileNavigation
import com.novelrealm.mobile.feature.profile.overview.ProfileUiState
import com.novelrealm.mobile.feature.profile.overview.ReadersRequest

private data class ProfileCount(val value: Long, @PluralsRes val label: Int, val open: (() -> Unit)?)

@Composable
internal fun ProfileCounters(state: ProfileUiState, actions: ProfileHeaderActions, tinted: Boolean) {
    val profile = state.profile ?: return
    val id = profile.member.id
    val navigation = actions.navigation
    val interactive = !state.preview
    val known = profile.knownFollowerCount > 0
    val open = { tab: MemberListTab ->
        val request = ReadersRequest(id, profile.member.pseudo, tab, state.owner, known)
        val action: () -> Unit = { navigation.onReaders(request) }
        action.takeIf { interactive }
    }

    val counts = listOfNotNull(
        profile.postCount?.let { ProfileCount(it, R.plurals.profile_post_count, actions.onPublications) },
        profile.followerCount?.let {
            ProfileCount(it, R.plurals.profile_follower_count, open(MemberListTab.Followers))
        },
        profile.followingCount?.let {
            ProfileCount(it, R.plurals.profile_following_count, open(MemberListTab.Following))
        },
    )

    if (counts.isEmpty()) return

    val colors = MaterialTheme.colorScheme
    val figure = if (tinted) colors.primary else colors.onBackground

    WrappingRow(NrSpace.none, Modifier.padding(horizontal = NrSpace.sm, vertical = NrSpace.xs)) {
        counts.forEach { Counter(it, figure) }
    }
}

/** A count as X writes it, the figure in bold before its word, on one line; [figure] is in the profile's colour. */
@Composable
private fun Counter(count: ProfileCount, figure: Color) {
    val colors = MaterialTheme.colorScheme
    val input = count.open?.let { Modifier.clickable(role = Role.Button, onClick = it) } ?: Modifier
    val spoken = pluralStringResource(count.label, count.value.toInt(), count.value.toInt())
    val short = compactCount(count.value)
    val text = buildAnnotatedString {
        val number = count.value.toString()
        val start = spoken.indexOf(number)

        if (start < 0) {
            append(spoken)
        } else {
            append(spoken.take(start))
            withStyle(SpanStyle(figure, fontWeight = FontWeight.Bold)) { append(short) }
            append(spoken.drop(start + number.length))
        }
    }

    Box(Modifier.heightIn(min = NrSize.touch).clip(NrShape.small).then(input).clearAndSetSemantics {
        contentDescription = spoken
        count.open?.let { open -> onClick { open(); true } }
    }.padding(horizontal = NrSpace.sm), contentAlignment = Alignment.Center) {
        NrText(NrTextRole.Secondary, text, options = NrTextOptions(color = colors.onSurfaceVariant))
    }
}

private const val NAMED = 2

/** “You also follow Lea”, “You also follow Lea and Marc”, and “You also follow Lea, Marc and 3 others”. */
internal fun knownLine(names: List<String>, count: Long): UiText {
    val shown = names.take(NAMED)
    val others = count - shown.size

    return when {
        others > 0 -> {
            UiText.Plural(R.plurals.profile_known_followers_with_others, others.toInt(),
                listOf(shown.joinToString(", "), others.toInt()))
        }
        shown.size > 1 -> UiText.Resource(R.string.profile_known_followers_pair,
            listOf(shown.first(), shown.last()))
        else -> UiText.Resource(R.string.profile_known_followers_single, listOf(shown.joinToString()))
    }
}

/** The followers of a visited profile whom the viewer follows: their faces and names; a tap lists them all. */
@Composable
internal fun KnownFollowers(state: ProfileUiState, navigation: ProfileNavigation) {
    val profile = state.profile ?: return
    val count = profile.knownFollowerCount
    val faces = profile.knownFollowers
    val visiting = !state.owner && !state.preview

    if (!visiting || count == 0L || faces.isEmpty()) return

    val member = profile.member
    val open = { navigation.onReaders(ReadersRequest(member.id, member.pseudo, MemberListTab.Known, false, true)) }

    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = open)
        .padding(start = NrSpace.lg, top = NrSpace.xs, end = NrSpace.lg, bottom = NrSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        FaceStack(faces.take(NAMED + 1).map { PersonIdentity(it.id, it.pseudo, it.avatarUrl) })
        NrText(NrTextRole.Secondary, knownLine(faces.map { it.pseudo }, count).resolve(),
            options = NrTextOptions(color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                overflow = TextOverflow.Ellipsis))
    }
}
