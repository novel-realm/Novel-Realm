package com.novelrealm.mobile.core.ui.person

import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import com.novelrealm.client.model.MemberSuggestionResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.motion.rememberReducedMotion
import com.novelrealm.mobile.core.designsystem.row.ListGroupHeader
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Curve
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.core.ui.noticequeue.MemberFeedback
import com.novelrealm.mobile.core.ui.report.reporting

private const val CAROUSEL_MIN = 4

/**
 * Readers suggested to the viewer, or close to a profile. [loaded] says the list arrived, even empty; [failed] that it
 * could not; [touched] holds the suggestions followed or dismissed; [notices] the follows and dismissals that failed.
 */
data class SuggestedReaders(
    val rows: List<MemberSuggestionResponse> = emptyList(),
    val loaded: Boolean = false,
    val failed: Boolean = false,
    val busy: Set<Long> = emptySet(),
    val touched: Set<Long> = emptySet(),
    val notices: List<MemberFeedback> = emptyList(),
) {
    /** A carousel starts with four readers or more, and folds away once each was followed or dismissed. */
    val carouselShown: Boolean
        get() = loaded && !failed && (rows.size >= CAROUSEL_MIN || touched.isNotEmpty()) &&
            rows.any { it.member.id !in touched }
}

/**
 * What a suggestion leads to: the reader's profile, a [message] to them, and the full list. [failed] says on the screen
 * why a follow or a dismissal did not go through, and takes the failure off the list.
 */
data class SuggestionEvents(
    val open: (PersonIdentity) -> Unit,
    val follow: (Long) -> Unit,
    val dismiss: (Long) -> Unit,
    val message: (Long) -> Unit,
    val seeAll: () -> Unit,
    val failed: (MemberFeedback) -> Unit,
)

/** The one menu of a suggested reader, whatever list or carousel shows them. */
@Composable
@ReadOnlyComposable
fun suggestionMenu(person: PersonIdentity, message: (Long) -> Unit, dismiss: (Long) -> Unit): MemberMenuSpec {
    val reports = reporting()

    return MemberMenuSpec(SuggestionMenuItems) { item ->
        when (item) {
            MemberMenuItem.Message -> message(person.id)
            MemberMenuItem.Report -> reports.member(person.id, person.pseudo)
            else -> dismiss(person.id)
        }
    }
}

private val SuggestionMenuItems =
    listOf(MemberMenuItem.Message, MemberMenuItem.StopSuggesting, MemberMenuItem.Report)

private val SeeAllWidth = NrSocialGeometry.suggestionsWidth

private fun MemberSuggestionResponse.spec(readers: SuggestedReaders) =
    member.toPersonRow(MemberRowLook(member.id in readers.busy, reason?.toPersonReason()))

private fun SuggestionEvents.of(suggestion: MemberSuggestionResponse): PersonRowEvents {
    val member = suggestion.member

    return PersonRowEvents({ open(member.identity()) }, follow = { follow(member.id) })
}

@Composable
private fun FailureEffect(readers: SuggestedReaders, events: SuggestionEvents) {
    val failure = readers.notices.firstOrNull() ?: return

    SideEffect(failure.id) { events.failed(failure) }
}

/** « Suggestions pour vous » in a column: [shown] full rows at most with their reason, then « Voir tout ». */
@Composable
fun SuggestionsSection(readers: SuggestedReaders, shown: Int, events: SuggestionEvents,
    modifier: Modifier = Modifier) {
    FailureEffect(readers, events)

    Column(modifier.fillMaxWidth()) {
        ListGroupHeader(stringResource(R.string.ui_person_suggestions_title))

        if (!readers.loaded) {
            PersonSkeletonList(rows = shown)
        } else {
            readers.rows.take(shown).forEach { suggestion ->
                key(suggestion.member.id) {
                    MemberRow(suggestion.spec(readers), events.of(suggestion),
                        suggestionMenu(suggestion.member.identity(), events.message, events.dismiss))
                }
            }
        }

        NrButton(NrButtonSpec(stringResource(R.string.ui_person_see_all_label), NrButtonKind.Text), events.seeAll,
            Modifier.padding(start = NrSpace.sm))
    }
}

/**
 * « Suggestions pour vous » as a row of cards that snaps from one to the next, ending on a « Voir tout » tile; a
 * profile closes it with [close] rather than opening the full list. It shows by the rule of [SuggestedReaders].
 */
@Composable
fun PersonCarousel(readers: SuggestedReaders, events: SuggestionEvents, modifier: Modifier = Modifier,
    close: (() -> Unit)? = null) {
    FailureEffect(readers, events)

    if (readers.carouselShown) ReaderCards(readers, events, modifier, close)
}

@Composable
private fun ReaderCards(readers: SuggestedReaders, events: SuggestionEvents, modifier: Modifier = Modifier,
    close: (() -> Unit)? = null) {
    val list = rememberLazyListState()
    val reduced = rememberReducedMotion()

    Column(modifier.fillMaxWidth()) {
        CarouselHeader(events.seeAll, close)
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = NrSpace.lg, vertical = NrSpace.sm),
            horizontalArrangement = Arrangement.spacedBy(NrLayout.rowGap),
            flingBehavior = rememberSnapFlingBehavior(list)) {
            items(readers.rows, key = { it.member.id }) { suggestion ->
                val motion = if (reduced) Modifier else Modifier.animateItem(fadeInSpec = null,
                    placementSpec = tween(Duration.enter, easing = Curve.standard), fadeOutSpec = tween(Duration.exit))
                val person = suggestion.member.identity()
                val menu = suggestionMenu(person, events.message, events.dismiss)

                MemberMenuHost(person.pseudo, menu, motion) { open ->
                    val card = PersonCardEvents(events.of(suggestion).copy(hold = open)) { events.dismiss(person.id) }
                    PersonCard(suggestion.spec(readers), card)
                }
            }

            item(key = "see-all") { SeeAllTile(events.seeAll) }
        }
    }
}

@Composable
private fun CarouselHeader(seeAll: () -> Unit, close: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = NrSpace.lg, end = NrSpace.sm, top = NrSpace.md, bottom = NrSpace.xs),
        verticalAlignment = Alignment.CenterVertically) {
        NrText(NrTextRole.Section, stringResource(R.string.ui_person_suggestions_title), Modifier.weight(1f),
            NrTextOptions(fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface))

        if (close != null) {
            NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Outlined.Close), close)
        } else {
            NrButton(NrButtonSpec(stringResource(R.string.ui_person_see_all_label), NrButtonKind.Text), seeAll)
        }
    }
}

@Composable
private fun SeeAllTile(seeAll: () -> Unit) {
    Column(Modifier.size(SeeAllWidth, PersonCardHeight).clickable(role = Role.Button, onClick = seeAll),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.ArrowForward, null), Modifier.size(NrSize.iconAction))
        NrText(NrTextRole.Label, stringResource(R.string.ui_person_see_all_label),
            Modifier.padding(top = NrSpace.sm))
    }
}
