package com.novelrealm.mobile.feature.card

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.card.prints.media.CardMediaRepository
import com.novelrealm.mobile.core.data.card.shown.face
import com.novelrealm.mobile.core.designsystem.button.NrPillButton
import com.novelrealm.mobile.core.designsystem.button.NrPillSize
import com.novelrealm.mobile.core.designsystem.button.NrPillSpec
import com.novelrealm.mobile.core.designsystem.button.NrPillStyle
import com.novelrealm.mobile.core.designsystem.haptics.rememberNrHaptics
import com.novelrealm.mobile.core.designsystem.icon.NrGlyphs
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrSnackbarHost
import com.novelrealm.mobile.core.designsystem.scaffold.ScaffoldBars
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.card.alone.CardAlone
import com.novelrealm.mobile.core.ui.card.alone.CardExits
import com.novelrealm.mobile.core.ui.card.alone.CardFoot
import com.novelrealm.mobile.core.ui.card.flight.CardFlight
import com.novelrealm.mobile.core.ui.card.flight.rememberCardFlight
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.core.ui.viewer.rememberDismiss
import com.novelrealm.mobile.core.ui.viewer.rememberDownload

/** A card of anyone in full: whose it is, the way to its passage, and what a reader does with it. */
@Composable
internal fun CardScreen(navigation: CardNavigation, modifier: Modifier = Modifier,
    viewModel: CardViewModel = viewModel(factory = CardViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pager = rememberPagerState(state.index) { state.cards.size }
    val flight = rememberCardFlight(state.current?.source?.passage?.original.orEmpty(), navigation.covered)

    SideEffect(pager.currentPage) {
        viewModel.onAction(CardAction.Show(pager.currentPage))
        navigation.onPage(pager.currentPage)
    }

    CardEffects(state, navigation, viewModel::onAction)
    CardContent(state, CardStage(pager, flight), CardEvents(navigation, viewModel::onAction), modifier)
}

/** Leaves for the passage once it is found, and lets the finger feel what is kept or refused. */
@Composable
private fun CardEffects(state: CardUiState, navigation: CardNavigation, onAction: (CardAction) -> Unit) {
    val haptics = rememberNrHaptics()

    MoveWhenResumed(state.novel != null) {
        state.novel?.let(navigation.onOpenNovel)
        onAction(CardAction.NovelOpened)
    }

    SideEffect(state.notice) { if (state.notice != null) haptics.reject() }
    SideEffect(state.done) { if (state.done > 0) haptics.confirm() }
}

/** How the cards stand on the screen: the [pager] they turn in, and their [flight] to it and back. */
internal class CardStage(val pager: PagerState, val flight: CardFlight)

/** Where the screen leads, and what its ViewModel does. */
internal class CardEvents(val navigation: CardNavigation, val onAction: (CardAction) -> Unit)

@Composable
internal fun CardContent(state: CardUiState, stage: CardStage, events: CardEvents, modifier: Modifier = Modifier) {
    val card = state.current ?: return
    val flight = stage.flight
    val drop = rememberDismiss(enabled = true, materialAppearance().motion, flight::shown, events.navigation.onBack)
    val around = Modifier.graphicsLayer { alpha = flight.bars * (1f - drop.progress()) }
    val bars = ScaffoldBars(
        topBar = { CardHeader(card, state.task == CardTask.OPEN, events, around) },
        bottomBar = { CardActions(state, events, around) },
        snackbarHost = {
            val notice = state.notice?.let { NrNotice("card-${it.id}", it.message) }

            NrSnackbarHost(NrNoticeQueue(listOfNotNull(notice)) { _, _ -> events.onAction(CardAction.NoticeShown) })
        },
    )

    CardAlone({
        CardGrounds(state.cards, stage.pager, Modifier.graphicsLayer { alpha = flight.shown * (1f - drop.progress()) })
    }, bars, modifier) { room -> CardPages(state.cards, stage, room, drop.modifier) }
}

@Composable
private fun CardActions(state: CardUiState, events: CardEvents, modifier: Modifier = Modifier) {
    val card = state.current ?: return
    val filename = { CardMediaRepository.filename(card.source.passage.chapter) }
    val download = rememberDownload(filename) { events.onAction(CardAction.Download(it)) }
    val share = { events.navigation.onShare(card) }
    val exits = CardExits(share, download, downloading = state.task == CardTask.DOWNLOAD,
        downloaded = card.source.face in state.downloaded)
    val middle = state.middle

    Box(modifier.fillMaxWidth(), Alignment.Center) {
        CardFoot(exits, first = middle?.let { offer ->
            { place ->
                NrPillButton(offer.pill(state.task == CardTask.KEEP), {
                    if (offer == CardMiddle.CUSTOMIZE) events.navigation.onCustomize(card.source)
                    else events.onAction(CardAction.KeepStyle)
                }, place)
            }
        })
    }
}

@Composable
private fun CardMiddle.pill(busy: Boolean): NrPillSpec {
    val label = when (this) {
        CardMiddle.CUSTOMIZE -> R.string.ui_card_customize_label
        CardMiddle.KEEP -> R.string.ui_card_keep_style_label
        CardMiddle.KEPT -> R.string.ui_card_style_kept_label
    }

    return NrPillSpec(stringResource(label), NrPillStyle.Glass, busy, size = NrPillSize.Action,
        icon = if (this == CardMiddle.KEPT) Icons.Outlined.Check else NrGlyphs.QuoteCard,
        done = this == CardMiddle.KEPT)
}
