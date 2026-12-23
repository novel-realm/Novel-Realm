package com.novelrealm.mobile.feature.profile.quotes.panel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.chip.NrFilterPills
import com.novelrealm.mobile.core.designsystem.choice.NrChoice
import com.novelrealm.mobile.core.designsystem.choice.NrChoiceGroup
import com.novelrealm.mobile.core.designsystem.lift.NrLiftState
import com.novelrealm.mobile.core.designsystem.lift.NrLiftTarget
import com.novelrealm.mobile.core.designsystem.lift.rememberNrLiftState
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.feature.profile.content.TabPlaceholder
import com.novelrealm.mobile.feature.profile.paging.ProfilePageFooter
import com.novelrealm.mobile.feature.profile.quotes.actions.QuoteCommand
import com.novelrealm.mobile.feature.profile.quotes.actions.accessibilityAction
import com.novelrealm.mobile.feature.profile.quotes.actions.quoteCommands
import com.novelrealm.mobile.feature.profile.quotes.grid.QuoteCard
import com.novelrealm.mobile.feature.profile.quotes.grid.QuoteCardTile
import com.novelrealm.mobile.feature.profile.quotes.grid.QuoteTileSkeleton
import com.novelrealm.mobile.feature.profile.quotes.grid.TileEvents
import com.novelrealm.mobile.feature.profile.quotes.grid.TileLift
import com.novelrealm.mobile.feature.profile.quotes.grid.TileLook

/** Two tiles side by side on a phone, down to a 360 dp one, more on a wider screen. */
private val TileMinWidth = NrSocialGeometry.quoteTile

/** Three rows of two tiles, a phone's screen below the header. */
private const val SKELETON_TILES = 6

/**
 * What the panel holds for the grid: its padding, its scroll, which the panel brings back to the top, and the lifted
 * card, whose menu the panel draws over the screen.
 */
internal data class QuoteGridHolds(
    val contentPadding: PaddingValues,
    val grid: LazyGridState,
    val lift: NrLiftState,
)

/**
 * The quotes of a profile as a grid of their cards, every one in the same shape: the pinned one first, marked with its
 * pin, then the others.
 */
@Composable
internal fun ProfileQuotesTab(state: ProfileQuotesUiState, onAction: (ProfileQuotesAction) -> Unit,
    holds: QuoteGridHolds = QuoteGridHolds(PaddingValues(), rememberLazyGridState(), rememberNrLiftState())) {
    val contentPadding = holds.contentPadding
    val grid = holds.grid
    val direction = LocalLayoutDirection.current
    val segments = listOf(NrChoice(QuoteSegment.All, stringResource(R.string.profile_quotes_all_label)),
        NrChoice(QuoteSegment.Published, stringResource(R.string.profile_quotes_published_label)))
    val padding = PaddingValues(start = NrSpace.lg + contentPadding.calculateStartPadding(direction),
        end = NrSpace.lg + contentPadding.calculateEndPadding(direction), top = NrSpace.sm,
        bottom = NrSpace.hero + contentPadding.calculateBottomPadding())

    LazyVerticalGrid(GridCells.Adaptive(TileMinWidth), Modifier.fillMaxSize(), grid, padding,
        verticalArrangement = Arrangement.spacedBy(NrSpace.md),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md)) {
        if (state.owner) {
            fullWidth("segments") {
                NrFilterPills(NrChoiceGroup(segments, state.segment),
                    { onAction(ProfileQuotesAction.SelectSegment(it)) })
            }
        }

        quoteCards(state, onAction, holds.lift)

        if (state.empty) {
            fullWidth("empty") { TabPlaceholder(Icons.Outlined.FormatQuote, stringResource(state.emptyMessage)) }
        }

        pageEnd(state, onAction)
    }
}

/**
 * Cards of the tiles' shape while the first page loads, where a list would show rows; then the footer of the pages.
 * Both unkeyed: a keyed item would hold the scroll on itself when the first page arrives above it.
 */
private fun LazyGridScope.pageEnd(state: ProfileQuotesUiState, onAction: (ProfileQuotesAction) -> Unit) {
    if (state.firstPageLoading) {
        items(SKELETON_TILES, contentType = { "skeleton" }) { QuoteTileSkeleton() }

        return
    }

    item(span = { GridItemSpan(maxLineSpan) }) {
        ProfilePageFooter(state.page) { onAction(ProfileQuotesAction.Load(it)) }
    }
}

private fun LazyGridScope.quoteCards(state: ProfileQuotesUiState, onAction: (ProfileQuotesAction) -> Unit,
    lift: NrLiftState) {
    items(state.ordered, key = { cardKey(it, it == state.pinned) }) { tile ->
        val pinned = tile == state.pinned
        val look = TileLook(state.card(tile, pinned), tile.key in state.selection, pinned, state.veil(tile),
            state.page.revealErrors[tile.id])
        val events = tileEvents(TileContext(tile, pinned, lift), state, onAction)

        QuoteCardTile(tile, look, events)
    }
}

private data class TileContext(val tile: QuoteTile, val pinned: Boolean, val lift: NrLiftState)

/**
 * A tap opens the card, reveals a hidden one, or picks it during a selection. The owner lifts a card with a long press,
 * outside a selection, and TalkBack finds the actions of its menu on the tile itself.
 */
@Composable
private fun tileEvents(context: TileContext, state: ProfileQuotesUiState,
    onAction: (ProfileQuotesAction) -> Unit): TileEvents {
    val (tile, pinned) = context
    val click = when {
        state.selecting && state.owner -> ProfileQuotesAction.Toggle(tile)
        state.veil(tile) != null -> ProfileQuotesAction.Reveal(tile)
        else -> ProfileQuotesAction.Open(tile)
    }

    val pick = { command: QuoteCommand -> onAction(ProfileQuotesAction.Command(tile, command, pinned)) }
    val actions = mutableListOf<CustomAccessibilityAction>()
    quoteCommands(tile.facts(pinned)).forEach { actions += it.accessibilityAction(pick) }

    val target = NrLiftTarget(cardKey(tile, pinned), stringResource(R.string.profile_quote_open_description),
        { onAction(click) }, stringResource(R.string.profile_quote_actions_description), actions)

    return TileEvents(
        onPrint = { onAction(ProfileQuotesAction.Print(tile, it, pinned)) },
        onForget = { onAction(ProfileQuotesAction.Forget(tile, pinned)) },
        onClick = { onAction(click) },
        lift = TileLift(context.lift, target).takeIf { state.owner && !state.selecting },
    )
}

internal fun ProfileQuotesUiState.card(tile: QuoteTile, pinned: Boolean): QuoteCard {
    val key = cardKey(tile, pinned)

    return QuoteCard(cards[key], key in unprinted)
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) =
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
