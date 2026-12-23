package com.novelrealm.mobile.feature.profile.quotes.panel

import android.content.ActivityNotFoundException
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.designsystem.lift.NrLiftMenu
import com.novelrealm.mobile.core.designsystem.lift.NrLiftMenuSpec
import com.novelrealm.mobile.core.designsystem.lift.NrLiftState
import com.novelrealm.mobile.core.designsystem.lift.rememberNrLiftState
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.ui.noticequeue.removalNotices
import com.novelrealm.mobile.feature.profile.content.ProfileContentNavigation
import com.novelrealm.mobile.feature.profile.content.ProfileTabKey
import com.novelrealm.mobile.feature.profile.content.TabSignals
import com.novelrealm.mobile.feature.profile.pager.ProfileTabArgs
import com.novelrealm.mobile.feature.profile.pager.ProfileTabRefresh
import com.novelrealm.mobile.feature.profile.paging.reading
import com.novelrealm.mobile.feature.profile.quotes.actions.QuoteCommand
import com.novelrealm.mobile.feature.profile.quotes.actions.QuoteSelection
import com.novelrealm.mobile.feature.profile.quotes.actions.QuoteSelectionBar
import com.novelrealm.mobile.feature.profile.quotes.actions.menuItem
import com.novelrealm.mobile.feature.profile.quotes.actions.quoteCommands
import com.novelrealm.mobile.feature.profile.quotes.grid.LiftedQuote
import com.novelrealm.mobile.feature.profile.quotes.grid.TileLook
import kotlin.math.roundToInt

private const val GALLERY_REACH = 30

/**
 * The "Quotes" tab of a profile. The owner lifts a card with a long press to act on it, and picks several from its
 * menu, with a bar of the selection over the profile's at the top of the screen. While the profile's header shows, the
 * tab runs below the screen: its snackbar rises by the part hidden, so that Undo stays in sight.
 */
@Composable
fun ProfileQuotesPanel(args: ProfileTabArgs, modifier: Modifier = Modifier,
    viewModel: ProfileQuotesViewModel = viewModel(key = ProfileTabKey.viewModelKey("quotes", args.member),
        factory = ProfileQuotesViewModel.factory(ProfileTabKey.of(args.member)))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val grid = rememberLazyGridState()
    val lift = rememberNrLiftState()
    var current by remember { mutableStateOf(true) }
    var below by remember { mutableFloatStateOf(0f) }
    val bottom = Modifier.padding(bottom = args.contentPadding.calculateBottomPadding()).fillMaxWidth()
        .offset { IntOffset(0, -below.roundToInt()) }
    val onAction: (ProfileQuotesAction) -> Unit = { action ->
        when {
            action is ProfileQuotesAction.Open -> open(args, state, action.tile)
            action is ProfileQuotesAction.Command && action.command == QuoteCommand.Publish ->
                compose(args, action.tile)
            action is ProfileQuotesAction.Command && action.command == QuoteCommand.Send -> send(args, action.tile)
            else -> viewModel.onAction(action)
        }
    }

    TabSignals(args, { grid.animateScrollToItem(0) }, { why ->
        val pulled = why == ProfileTabRefresh.Pulled

        viewModel.onAction(if (pulled) ProfileQuotesAction.Load(true) else ProfileQuotesAction.Returned)
    }, state.page.reading)

    BackHandler(state.selecting) { viewModel.onAction(ProfileQuotesAction.ClearSelection) }
    QuoteEffects(args, state, current, viewModel::onAction)

    Box(modifier.fillMaxSize().onGloballyPositioned {
        val shown = it.boundsInWindow()

        current = shown.width * 2 >= it.size.width
        below = (it.localToWindow(Offset(0f, it.size.height.toFloat())).y - shown.bottom).coerceAtLeast(0f)
    }) {
        ProfileQuotesTab(state, onAction, QuoteGridHolds(args.contentPadding, grid, lift))
        NrSnackbarHost(removalNotices(state.removals,
            state.message, { viewModel.onAction(ProfileQuotesAction.MessageShown) }) { id, undo ->
            viewModel.onAction(ProfileQuotesAction.Resolve(id, undo))
        }, bottom.align(Alignment.BottomCenter))
    }

    QuoteSelectionBar(QuoteSelection(state.selection.size, state.selected.any { it.postId != null },
        { onAction(ProfileQuotesAction.Withdraw) }, { onAction(ProfileQuotesAction.Delete) },
        { onAction(ProfileQuotesAction.ClearSelection) }), visible = state.selecting && current)
    QuoteLiftMenu(state, lift, onAction)
}

/**
 * What the panel follows beside its grid: the pin the profile reports, the profile read again once its counts
 * changed, the share sheet of a card, and a selection left behind when the pager shows another tab.
 */
@Composable
private fun QuoteEffects(args: ProfileTabArgs, state: ProfileQuotesUiState, current: Boolean,
    onAction: (ProfileQuotesAction) -> Unit) {
    val context = LocalContext.current
    val act by rememberUpdatedState(onAction)
    val changed by rememberUpdatedState(args.navigation.onChanged)

    SideEffect(args.member.pinnedPostId) { act(ProfileQuotesAction.PinnedChanged(args.member.pinnedPostId)) }
    SideEffect(state.edits) { if (state.edits > 0) changed() }
    SideEffect(current) { if (!current) act(ProfileQuotesAction.ClearSelection) }
    SideEffect(state.send) {
        val intent = state.send ?: return@SideEffect

        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Unit
        }

        act(ProfileQuotesAction.ShareStarted)
    }
}

/**
 * The menu of the card lifted: its tile is kept while the card leaves, as an action may take it out of the grid at
 * once.
 */
@Composable
private fun QuoteLiftMenu(state: ProfileQuotesUiState, lift: NrLiftState, onAction: (ProfileQuotesAction) -> Unit) {
    val key = lift.lifted?.key ?: return
    val found = state.ordered.firstOrNull { cardKey(it, it == state.pinned) == key }
    var held by remember(key) { mutableStateOf(found) }

    if (found != null) held = found

    val tile = held ?: return
    val pinned = cardKey(tile, pinned = true) == key
    val items = mutableListOf<com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec>()

    for (command in quoteCommands(tile.facts(pinned))) {
        items += command.menuItem { onAction(ProfileQuotesAction.Command(tile, it, pinned)) }
    }

    NrLiftMenu(lift, NrLiftMenuSpec(items, stringResource(R.string.profile_quote_actions_title))) {
        LiftedQuote(tile, TileLook(state.card(tile, pinned), pinned = pinned))
    }
}

/** “Publish” opens the composer on the quote's card, as the Forge does. */
private fun compose(args: ProfileTabArgs, tile: QuoteTile) {
    val quote = tile.quoteId ?: return

    args.navigation.open(ProfileContentNavigation.Compose(quote, tile.passage))
}

/** “Send in a message” opens the sheet of the root on the quote's card. */
private fun send(args: ProfileTabArgs, tile: QuoteTile) {
    val quote = tile.quoteId ?: return

    args.navigation.open(ProfileContentNavigation.SendTo(tile.passage.messageShare(quote)))
}

/**
 * A tap opens the cards of the grid full screen, in its order, from the one tapped: the owner may share and change
 * them, a visitor reaches their publications. The cards hidden as spoilers stay out until revealed. The cards travel
 * in the route, which the back stack saves with the activity: past [GALLERY_REACH] cards on either side of the one
 * tapped, a long grid would outgrow what Android lets an activity save.
 */
private fun open(args: ProfileTabArgs, state: ProfileQuotesUiState, tile: QuoteTile) {
    val tiles = state.ordered.filterNot { state.veil(it) != null }
    val tapped = tiles.indexOf(tile).takeIf { it >= 0 } ?: return
    val from = (tapped - GALLERY_REACH).coerceAtLeast(0)
    val member = args.member
    val cards = tiles.subList(from, (tapped + GALLERY_REACH + 1).coerceAtMost(tiles.size))
        .map { CardSource(it.passage, it.quoteId, it.postId, design = it.design, photoUrl = it.photoUrl) }

    args.navigation.open(ProfileContentNavigation.QuoteGallery(cards, tapped - from,
        member.memberId.takeIf { member.owner }, member.pseudo))
}
