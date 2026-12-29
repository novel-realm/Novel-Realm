package com.novelrealm.mobile.feature.reader.quote.card

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import com.novelrealm.mobile.core.designsystem.motion.NrBarEdge
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.NrSharedTokens.Duration
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.chapter.ReaderUiState
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.kept.OpenQuoteCard
import com.novelrealm.mobile.feature.reader.quote.kept.QuoteDestination
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteSelectionState

@Composable
internal fun BoxScope.QuoteCardPanel(screen: ReaderScreenState, uiState: ReaderUiState, motion: NrMotion,
    onAction: (ReaderAction) -> Unit) {
    val card = screen.quoteCard
    val transition = updateTransition(card, label = "quote card")
    val height = screen.quoteCardHeight
    val entry = with(LocalDensity.current) { NrSpace.xxl.roundToPx() }
    val clearance = with(LocalDensity.current) { NrReadingGeometry.quoteClearance.roundToPx() }

    BackHandler(enabled = card != null, onBack = screen.quote::closeCard)
    QuoteCardEffect(screen, onAction)
    RevealQuoteEffect(screen, height, motion)

    transition.AnimatedVisibility(
        visible = { it != null },
        modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { screen.quoteCardHeight = it.height }
            .navigationBarsPadding().padding(horizontal = NrSpace.md).padding(bottom = NrSpace.xxl)
            // Around the fade, whose layer cuts whatever the finger moved out of its bounds.
            .pullQuoteCard(motion, card != null, screen.quote::closeCard),
        enter = if (!motion.decorated) EnterTransition.None else
            slideInVertically(motion.effect(Duration.enter)) { entry } + fadeIn(motion.effect(Duration.enter)),
        exit = NrBarEdge.Bottom.exit(motion, maxOf(clearance, height)),
    ) {
        // The card that closed stays the current one until it is out of sight.
        val shown = transition.targetState ?: transition.currentState ?: return@AnimatedVisibility

        val content = QuoteCardContent(uiState.novel?.cover, shown.quote.text, shown.fresh) {
            transition.currentState != null && !transition.isRunning
        }

        ReaderQuoteCard(content, screen.quote.actionsOf(shown))
    }
}

private fun QuoteSelectionState.actionsOf(card: OpenQuoteCard) = QuoteCardActions(
    remove = { onAction(ChapterQuoteAction.Remove(card.quote.id, card.fresh)) },
    customize = { onAction(ChapterQuoteAction.RequestDestination(QuoteDestination.Customize)) },
    share = { onAction(ChapterQuoteAction.RequestDestination(QuoteDestination.Share)) },
    close = ::closeCard,
)

@Composable
private fun QuoteCardEffect(screen: ReaderScreenState, onAction: (ReaderAction) -> Unit) {
    val card = screen.quoteCard

    SideEffect(card) {
        if (card == null) return@SideEffect

        screen.chrome.hideBars()

        val target = card.destination ?: return@SideEffect
        val source = card.quote.source() ?: return@SideEffect

        screen.quote.closeCard()
        onAction(when (target) {
            QuoteDestination.Customize -> ReaderAction.CreateCard(source)
            QuoteDestination.Share -> ReaderAction.ShareQuote(source)
        })
    }
}
