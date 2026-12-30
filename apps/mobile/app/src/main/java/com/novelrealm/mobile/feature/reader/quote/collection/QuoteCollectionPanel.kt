package com.novelrealm.mobile.feature.reader.quote.collection

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.card.shown.ShownCard
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
import com.novelrealm.mobile.core.designsystem.theme.NrAppearance
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.drawer.QuoteUse
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.feature.reader.chapter.ReaderAction
import com.novelrealm.mobile.feature.reader.page.ReaderAdjacentLoading
import com.novelrealm.mobile.feature.reader.page.ReaderScreenState

/**
 * The member's quotes, of every novel, over the chapter. One the chapter holds opens in place; for any other, its own
 * chapter opens over this one.
 */
@Composable
internal fun NrAppearance.QuoteCollectionPanel(
    screen: ReaderScreenState,
    attachments: AttachmentPanel,
    onAction: (ReaderAction) -> Unit,
    viewModel: QuoteCollectionViewModel = viewModel(factory = QuoteCollectionViewModel.Factory),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    NrSheetPresence(Unit.takeIf { screen.chrome.quotesOpen }, screen.chrome::closeQuotes) { _, exit ->
        val kept = screen.keptQuotes
        // A page fetched during the undo window can outlive the deletion, even across rotation.
        val removed = retain(screen.keys) { kept.hidden }
        val excluded = remember(removed, kept.quotes) { removed.filterTo(mutableSetOf()) { kept.byId(it) == null } }

        val open: (QuoteResponse) -> Unit = { onAction(ReaderAction.OpenCard(ShownCard.of(it))) }

        attachments(AttachmentRequest.Quotes(QuoteUse.OPEN, excluded, open) { quote ->
            exit.close()

            if (screen.keptQuotes.byId(quote.id) != null) onAction(ReaderAction.OpenQuote(quote.id))
            else viewModel.onAction(QuoteCollectionAction.Locate(quote.id))
        }, exit)
    }

    BackHandler(enabled = uiState.locating) { viewModel.onAction(QuoteCollectionAction.Cancel) }

    if (uiState.locating) ReaderAdjacentLoading()

    MoveWhenResumed(uiState.chapter != null) {
        uiState.chapter?.let { onAction(ReaderAction.OpenChapter(it)) }
        viewModel.onAction(QuoteCollectionAction.ChapterOpened)
    }

    SideEffect(uiState.failure) {
        uiState.failure?.let {
            onAction(ReaderAction.Notify(it))
            viewModel.onAction(QuoteCollectionAction.FailureShown)
        }
    }
}
