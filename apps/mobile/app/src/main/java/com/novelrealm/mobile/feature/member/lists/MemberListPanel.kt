package com.novelrealm.mobile.feature.member.lists

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.MemberRelationStatus
import com.novelrealm.client.model.MemberSummaryResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.MemberListTab
import com.novelrealm.mobile.core.data.readersearch.SuggestedReaders
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageState
import com.novelrealm.mobile.core.designsystem.highlight.rememberArrivalFlash
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.refresh.PullRefresh
import com.novelrealm.mobile.core.designsystem.refresh.PullRefreshSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.noticequeue.memberNotice
import com.novelrealm.mobile.core.ui.noticequeue.memberNotices
import com.novelrealm.mobile.core.ui.noticequeue.notices
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.person.MemberMenuItem
import com.novelrealm.mobile.core.ui.person.MemberMenuSpec
import com.novelrealm.mobile.core.ui.person.MemberRow
import com.novelrealm.mobile.core.ui.person.MemberRowLook
import com.novelrealm.mobile.core.ui.person.PersonCarousel
import com.novelrealm.mobile.core.ui.person.PersonIdentity
import com.novelrealm.mobile.core.ui.person.PersonRowEvents
import com.novelrealm.mobile.core.ui.person.PersonSkeletonList
import com.novelrealm.mobile.core.ui.person.PersonTrailing
import com.novelrealm.mobile.core.ui.person.SuggestionEvents
import com.novelrealm.mobile.core.ui.person.SuggestionsSection
import com.novelrealm.mobile.core.ui.person.SuggestionsView
import com.novelrealm.mobile.core.ui.person.identity
import com.novelrealm.mobile.core.ui.person.toPersonRow
import com.novelrealm.mobile.feature.member.rows.MemberTabLook
import com.novelrealm.mobile.feature.member.rows.PeopleFailure
import com.novelrealm.mobile.feature.member.rows.RequestsRow
import com.novelrealm.mobile.feature.member.rows.memberTabLook
import com.novelrealm.mobile.feature.member.rows.nextPageItem
import com.novelrealm.mobile.feature.member.rows.rowMotion

private const val FLASH_ALPHA = 0.14f
private const val SHORT_LIST = 10
private const val EMPTY_SUGGESTIONS = 5
private const val CAROUSEL_MIN = 4
private val EmptyHeight = NrSocialGeometry.emptyPanelHeight

/** What a page receives from its screen: the filter of the bar, the new followers to flash and the member's pseudo. */
internal data class MemberListArgs(val query: String, val fresh: Int, val pseudo: String,
    val navigation: MemberListsNavigation)

private data class MemberListEvents(val page: MemberListPage, val send: (MemberListAction) -> Unit,
    val navigation: MemberListsNavigation) {
    fun pick(person: PersonIdentity, item: MemberMenuItem) {
        when (item) {
            MemberMenuItem.Message -> navigation.onMessage(person.id)
            MemberMenuItem.Report -> navigation.onReport(person.id, person.pseudo)
            MemberMenuItem.RemoveFollower -> send(MemberListAction.RemoveFollower(person.id))
            MemberMenuItem.Mute -> send(MemberListAction.Mute(person.id))
            MemberMenuItem.Unmute -> send(MemberListAction.Mute(person.id, muted = false))
            MemberMenuItem.StopSuggesting -> send(MemberListAction.DismissSuggestion(person.id))
            MemberMenuItem.ForgetRecent -> Unit
        }
    }

    fun row(member: MemberSummaryResponse) = PersonRowEvents({ navigation.onProfile(member.id) },
        follow = { send(MemberListAction.Follow(member.id)) },
        answer = { send(MemberListAction.Answer(member.id, it)) })
}

/**
 * One tab of the member lists: skeletons until the first page arrives, then the rows newest first, the requests row
 * on top of the owner's Followers tab, and suggestions under the owner's Following tab when it is empty or short.
 */
@Composable
internal fun MemberListPanel(page: MemberListPage, args: MemberListArgs, modifier: Modifier = Modifier,
    viewModel: MemberListViewModel = viewModel(key = page.key, factory = MemberListViewModel.factory(page))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val send = viewModel::onAction
    val events = MemberListEvents(page, send, args.navigation)
    val notices = state.removals.notices() + state.notices.map { memberNotice(it) }
    val suggested = state.suggestions?.notices.orEmpty().map { memberNotice(it) }

    SideEffect(args.query) { send(MemberListAction.Filter(args.query)) }

    if (page.owner && page.tab == MemberListTab.Followers) {
        ReloadEffect { send(MemberListAction.RefreshSummary) }
    }

    Box(modifier.fillMaxSize()) {
        MemberListContent(state, args, events)
        NrSnackbarHost(memberNotices(notices + suggested) { id, undo ->
            if (notices.any { it.id == id }) send(MemberListAction.NoticeHandled(id, undo))
            else send(MemberListAction.SuggestionNoticeHandled(id))
        }, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun MemberListContent(state: MemberListUiState, args: MemberListArgs, events: MemberListEvents) {
    val list = rememberLazyListState()
    val pageState = state.page
    val error = pageState.error
    val look = memberTabLook(events.page.tab, events.page.owner, args.pseudo)
    val requests = state.requestsShown(events.page)

    if (pageState.cursor != null && !pageState.pageError) LoadMoreEffect(list) { events.send(MemberListAction.More) }

    // The requests row arrives after the first rows: the list would keep the first row in place and open past it.
    LaunchedEffect(requests) {
        if (requests && list.firstVisibleItemIndex <= 1 && list.firstVisibleItemScrollOffset == 0) list.scrollToItem(0)
    }

    when {
        state.privateList -> NrMessageState(
            NrMessage(stringResource(R.string.member_private_profile_title),
                stringResource(R.string.member_private_profile_follow_message, args.pseudo)), Icons.Outlined.Lock,
            Modifier.fillMaxSize())
        pageState.firstLoad -> PersonSkeletonList()
        state.rows.isEmpty() && error != null -> PeopleFailure(error, stringResource(R.string.member_list_load_error),
            { events.send(MemberListAction.Retry) }, Modifier.fillMaxSize())
        else -> PullRefresh(PullRefreshSpec(state.refreshing, true, { events.send(MemberListAction.Refresh) })) {
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = NrSpace.lg)) {
                listItems(state, args, look, events)
            }
        }
    }
}

private fun LazyListScope.listItems(state: MemberListUiState, args: MemberListArgs, look: MemberTabLook,
    events: MemberListEvents) {
    val page = events.page
    val summary = state.summary

    if (summary != null && state.requestsShown(page)) {
        val tab = if (summary.received > 0) MemberListTab.Received else MemberListTab.Sent
        item(key = "requests") {
            RequestsRow(summary, {
                events.navigation.onLists(MemberListsRoute(page.memberId, tab = tab, owner = true))
            })
        }
    }

    itemsIndexed(state.rows, key = { _, member -> member.id }) { index, member ->
        ListRow(member, ListRowLook(look, member.id in state.busy, index < args.fresh), events,
            Modifier.rowMotion(this))
    }

    nextPageItem(state.page, "next") { events.send(MemberListAction.More) }

    if (state.rows.isEmpty()) item(key = "empty") { EmptyTab(state, look, Modifier.fillParentMaxWidth()) }
    suggestionItems(state, events)
}

@Composable
private fun EmptyTab(state: MemberListUiState, look: MemberTabLook, modifier: Modifier = Modifier) {
    val query = state.query.trim()
    val message = if (query.isEmpty()) look.empty else NrMessage(
        stringResource(R.string.member_no_reader_for_query, query), "")
    val icon = if (query.isEmpty()) Icons.Outlined.PeopleOutline else Icons.Outlined.PersonSearch

    NrMessageState(message, icon, modifier.height(EmptyHeight))
}

private data class ListRowLook(val tab: MemberTabLook, val busy: Boolean, val fresh: Boolean)

@Composable
private fun ListRow(member: MemberSummaryResponse, look: ListRowLook, events: MemberListEvents,
    modifier: Modifier = Modifier) {
    var flashed by rememberSaveable { mutableStateOf(!look.fresh) }
    val flash = rememberArrivalFlash(if (flashed) null else ({ flashed = true }))
    val accent = MaterialTheme.colorScheme.primary
    val self = member.relation == MemberRelationStatus.SELF
    val spec = member.toPersonRow(MemberRowLook(look.busy, followsYouMark = look.tab.followsYouMark)).let {
        if (events.page.tab == MemberListTab.Received) it.copy(trailing = PersonTrailing.Answers(look.busy)) else it
    }

    val items = if (self) emptyList() else look.tab.menu(member.muted)
    val menu = MemberMenuSpec(items) { events.pick(member.identity(), it) }

    MemberRow(spec, events.row(member), menu,
        modifier.then(flash.modifier).drawBehind { drawRect(accent.copy(alpha = FLASH_ALPHA * flash.level)) })
}

/** Under an empty Following tab, five suggestions in rows; under a short one, the carousel while cards are left. */
private fun LazyListScope.suggestionItems(state: MemberListUiState, events: MemberListEvents) {
    val suggested = state.suggestions ?: return
    val rows = state.rows

    if (suggested.failed || state.query.isNotBlank() || state.page.cursor != null) return

    val menu = listOf(MemberMenuItem.Message, MemberMenuItem.StopSuggesting, MemberMenuItem.Report)
    val actions = SuggestionEvents({ events.navigation.onProfile(it.id) },
        { events.send(MemberListAction.FollowSuggestion(it)) }, { events.send(MemberListAction.DismissSuggestion(it)) },
        events.navigation.onSearch, menu, events::pick)

    when {
        rows.isEmpty() && !(suggested.loaded && suggested.rows.isEmpty()) -> item(key = "suggestions") {
            val first = suggested.rows.take(EMPTY_SUGGESTIONS)
            SuggestionsSection(SuggestionsView(first, suggested.busy, !suggested.loaded, EMPTY_SUGGESTIONS), actions)
        }
        rows.isNotEmpty() && rows.size < SHORT_LIST && suggested.carouselShown() -> item(key = "carousel") {
            PersonCarousel(SuggestionsView(suggested.rows, suggested.busy), actions,
                Modifier.padding(top = NrLayout.sectionGap))
        }
    }
}

/** The owner's Followers tab opens on the Follow requests row while requests wait, received or sent. */
private fun MemberListUiState.requestsShown(page: MemberListPage): Boolean =
    page.owner && page.tab == MemberListTab.Followers && summary != null && summary.received + summary.sent > 0

private fun SuggestedReaders.carouselShown(): Boolean =
    loaded && (rows.size >= CAROUSEL_MIN || touched.isNotEmpty()) && rows.any { it.member.id !in touched }
