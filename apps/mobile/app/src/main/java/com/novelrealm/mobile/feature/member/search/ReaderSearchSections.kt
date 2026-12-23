package com.novelrealm.mobile.feature.member.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.MemberSuggestionResponse
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.readersearch.RecentReader
import com.novelrealm.mobile.core.designsystem.avatar.NrAvatarSize
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonKind
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageState
import com.novelrealm.mobile.core.designsystem.gesture.NrPressActions
import com.novelrealm.mobile.core.designsystem.gesture.nrPress
import com.novelrealm.mobile.core.designsystem.refresh.PullRefresh
import com.novelrealm.mobile.core.designsystem.refresh.PullRefreshSpec
import com.novelrealm.mobile.core.designsystem.row.ListGroupHeader
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.avatar.UserAvatar
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.person.MemberMenuHost
import com.novelrealm.mobile.core.ui.person.MemberMenuItem
import com.novelrealm.mobile.core.ui.person.MemberMenuSpec
import com.novelrealm.mobile.core.ui.person.MemberRow
import com.novelrealm.mobile.core.ui.person.MemberRowLook
import com.novelrealm.mobile.core.ui.person.PersonIdentity
import com.novelrealm.mobile.core.ui.person.PersonRowEvents
import com.novelrealm.mobile.core.ui.person.PersonSkeletonList
import com.novelrealm.mobile.core.ui.person.identity
import com.novelrealm.mobile.core.ui.person.suggestionMenu
import com.novelrealm.mobile.core.ui.person.toPersonReason
import com.novelrealm.mobile.core.ui.person.toPersonRow
import com.novelrealm.mobile.feature.member.rows.PeopleFailure
import com.novelrealm.mobile.feature.member.rows.nextPageItem
import com.novelrealm.mobile.feature.member.rows.rowMotion

private const val RECENTS_SHOWN = 5
private const val SUGGESTION_SKELETONS = 6
private val StateHeight = NrSocialGeometry.emptyPanelHeight
private val RecentWidth = NrSocialGeometry.identityTile

internal data class ReaderSearchEvents(val send: (ReaderSearchAction) -> Unit, val navigation: ReaderSearchNavigation) {
    fun open(person: PersonIdentity) {
        send(ReaderSearchAction.Opened(person))
        navigation.onProfile(person.id)
    }

    fun pick(person: PersonIdentity, item: MemberMenuItem) {
        when (item) {
            MemberMenuItem.Message -> navigation.onMessage(person.id)
            MemberMenuItem.Report -> navigation.onReport(person.id, person.pseudo)
            MemberMenuItem.ForgetRecent -> send(ReaderSearchAction.ForgetRecent(person.id))
            else -> Unit
        }
    }
}

@Composable
internal fun ReaderSearchBody(state: ReaderSearchUiState, events: ReaderSearchEvents) {
    val list = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    val more = if (state.idle) state.suggestions else state.results

    SideEffect(list.isScrollInProgress) {
        if (list.isScrollInProgress) {
            keyboard?.hide()
            focus.clearFocus()
        }
    }

    LaunchedEffect(state.idle) { list.scrollToItem(0) }

    if (more.cursor != null && !more.pageError) LoadMoreEffect(list) { events.send(ReaderSearchAction.More) }

    PullRefresh(PullRefreshSpec(state.refreshing, true, { events.send(ReaderSearchAction.Refresh) })) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = NrSpace.lg)) {
            if (state.idle) idleItems(state, events) else resultItems(state, events)
        }
    }
}

private fun LazyListScope.idleItems(state: ReaderSearchUiState, events: ReaderSearchEvents) {
    val recents = state.recents.take(RECENTS_SHOWN)

    if (recents.isNotEmpty()) {
        item(key = "recents") { RecentsHeader { events.send(ReaderSearchAction.ClearRecents) } }
        item(key = "recents/faces") { RecentFaces(recents, events) }
    }

    item(key = "suggestions") { ListGroupHeader(stringResource(R.string.member_suggestions_for_you_title)) }

    val page = state.suggestions
    val error = page.error
    val retry = { events.send(ReaderSearchAction.Retry) }

    when {
        page.firstLoad -> item(key = "suggestions/loading") { PersonSkeletonList(rows = SUGGESTION_SKELETONS) }
        page.rows.isEmpty() && error != null -> item(key = "suggestions/error") {
            PeopleFailure(error, stringResource(R.string.member_suggestions_load_error), retry,
                Modifier.fillMaxWidth().height(StateHeight))
        }
        page.rows.isEmpty() -> item(key = "suggestions/empty") { NoSuggestion() }
        else -> {
            items(page.rows, key = { "suggestion/${it.member.id}" }) {
                SuggestionRow(it, state, events, Modifier.rowMotion(this))
            }

            nextPageItem(page, "suggestions/next") { events.send(ReaderSearchAction.More) }
        }
    }
}

private fun LazyListScope.resultItems(state: ReaderSearchUiState, events: ReaderSearchEvents) {
    val page = state.results
    val error = page.error

    when {
        page.firstLoad -> item(key = "results/loading") { PersonSkeletonList() }
        page.rows.isEmpty() && error != null -> item(key = "results/error") {
            PeopleFailure(error, stringResource(R.string.member_search_error),
                { events.send(ReaderSearchAction.Retry) },
                Modifier.fillParentMaxSize())
        }
        page.rows.isEmpty() -> item(key = "results/empty") {
            NrMessageState(NrMessage(stringResource(R.string.member_no_reader_for_query, state.query.trim()), ""),
                Icons.Outlined.PersonSearch,
                Modifier.fillParentMaxSize())
        }
        else -> {
            items(page.rows, key = { "result/${it.id}" }) { ResultRow(it, state, events, Modifier.rowMotion(this)) }

            nextPageItem(page, "results/next") { events.send(ReaderSearchAction.More) }
        }
    }
}

@Composable
private fun RecentsHeader(clear: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(end = NrSpace.sm), verticalAlignment = Alignment.CenterVertically) {
        ListGroupHeader(stringResource(R.string.member_recent_readers_title), Modifier.weight(1f))
        NrButton(NrButtonSpec(stringResource(R.string.member_clear_recent_readers_label), NrButtonKind.Text), clear)
    }
}

/** The readers opened lately, as Instagram lists its recent searches: a face and a name each, side by side. */
@Composable
private fun RecentFaces(recents: List<RecentReader>, events: ReaderSearchEvents) {
    LazyRow(contentPadding = PaddingValues(horizontal = NrSpace.lg),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.lg)) {
        items(recents, key = { it.id }) { reader -> RecentFace(reader, events, Modifier.animateItem()) }
    }
}

/** A recent reader: a tap opens the profile, a long press offers to forget them. */
@Composable
private fun RecentFace(reader: RecentReader, events: ReaderSearchEvents, modifier: Modifier = Modifier) {
    val person = PersonIdentity(reader.id, reader.pseudo, reader.avatarUrl)
    val menu = MemberMenuSpec(listOf(MemberMenuItem.ForgetRecent)) { events.pick(person, it) }

    MemberMenuHost(person.pseudo, menu, modifier) { hold ->
        Column(Modifier.width(RecentWidth).clip(NrShape.medium)
            .nrPress(NrPressActions(stringResource(R.string.member_open_reader_profile_description, person.pseudo),
                { events.open(person) }, stringResource(R.string.common_more_options_description),
                hold)).padding(vertical = NrSpace.xs), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(NrSpace.sm - NrSpace.hair)) {
            UserAvatar(AvatarIdentity(person.id, person.pseudo, person.avatarUrl), NrAvatarSize.feature)
            NrText(NrTextRole.Meta, person.pseudo,
                options = NrTextOptions(color = MaterialTheme.colorScheme.onSurface, maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
        }
    }
}

@Composable
private fun NoSuggestion() {
    val message = NrMessage(stringResource(R.string.member_no_suggestions_empty),
        stringResource(R.string.member_no_suggestions_help))

    Box(Modifier.fillMaxWidth().height(StateHeight)) {
        NrMessageState(message, Icons.Outlined.PeopleOutline)
    }
}

@Composable
private fun SuggestionRow(suggestion: MemberSuggestionResponse, state: ReaderSearchUiState,
    events: ReaderSearchEvents, modifier: Modifier = Modifier) {
    val member = suggestion.member
    val look = MemberRowLook(member.id in state.busy, suggestion.reason?.toPersonReason())
    val menu = suggestionMenu(member.identity(), events.navigation.onMessage) {
        events.send(ReaderSearchAction.Dismiss(it))
    }

    MemberRow(member.toPersonRow(look), personEvents(member, events), menu, modifier)
}

@Composable
private fun ResultRow(member: MemberSummaryResponse, state: ReaderSearchUiState, events: ReaderSearchEvents,
    modifier: Modifier = Modifier) {
    val items = listOf(MemberMenuItem.Message, MemberMenuItem.Report)

    MemberRow(member.toPersonRow(MemberRowLook(member.id in state.busy)), personEvents(member, events),
        MemberMenuSpec(items) { events.pick(member.identity(), it) }, modifier)
}

private fun personEvents(member: MemberSummaryResponse, events: ReaderSearchEvents) =
    PersonRowEvents({ events.open(member.identity()) }, follow = { events.send(ReaderSearchAction.Follow(member.id)) })
