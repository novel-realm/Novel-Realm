package com.novelrealm.mobile.core.ui.attachment.quote

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.excerpt.onRunningLines
import com.novelrealm.mobile.core.designsystem.paging.NrLoadingFooter
import com.novelrealm.mobile.core.designsystem.paging.NrPageError
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSocialGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentRequest
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentSheet
import com.novelrealm.mobile.core.ui.attachment.drawer.DrawerEmpty
import com.novelrealm.mobile.core.ui.attachment.drawer.DrawerFilter
import com.novelrealm.mobile.core.ui.attachment.drawer.DrawerSearch
import com.novelrealm.mobile.core.ui.bookcard.displayChapterNumber
import com.novelrealm.mobile.core.ui.card.picture.CardFace
import com.novelrealm.mobile.core.ui.card.picture.CardPicture
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.date.calendarDay
import com.novelrealm.mobile.core.ui.date.relativeDayLabel
import com.novelrealm.mobile.core.ui.date.relativeTimeLabel
import com.novelrealm.mobile.core.ui.date.rememberLocalDay
import com.novelrealm.mobile.core.ui.novel.chapterNumberArgument
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect

@Composable
internal fun QuoteDrawer(state: QuoteDrawerState, request: AttachmentRequest.Quotes, exit: NrSheetExit) {
    var filters by rememberSaveable { mutableStateOf(false) }
    val filter = DrawerFilter(stringResource(R.string.ui_attachment_quote_filter_description),
        state.selection.novels.isNotEmpty()) { filters = true }

    val field = DrawerSearch(stringResource(R.string.common_search), state.selection.query, state::search, filter)

    AttachmentSheet(stringResource(R.string.ui_attachment_quotes_title), field, exit) {
        key(state.selection) { QuoteGrid(state, request) }
    }

    if (filters) {
        SideEffect(state) { state.filters() }
        QuoteFilters(state) { filters = false }
    }
}

@Composable
private fun QuoteGrid(state: QuoteDrawerState, request: AttachmentRequest.Quotes) {
    val grid = rememberLazyGridState()
    val day = rememberLocalDay()
    val quotes = remember(state.quotes, request.excluded) {
        if (request.excluded.isEmpty()) state.quotes else state.quotes.filterNot { it.id in request.excluded }
    }

    LoadMoreEffect(grid, quotes.size, state.nextPage, state::next)
    LazyVerticalGrid(GridCells.Fixed(1), Modifier.fillMaxSize(), state = grid) {
        items(quotes, key = { it.id }) { quote -> QuoteRow(quote, state.cards[quote.id], request, day) }

        val error = state.error

        when {
            state.loading -> item { NrLoadingFooter() }
            error != null -> item { NrPageError(error.resolve(), state::retry) }
            quotes.isEmpty() -> item { DrawerEmpty(stringResource(R.string.ui_attachment_quotes_empty)) }
        }
    }
}

@Composable
private fun QuoteRow(quote: QuoteResponse, card: CardFace?, request: AttachmentRequest.Quotes, day: LocalDay) {
    val age = remember(quote.createdAt, day) {
        when (calendarDay(quote.createdAt, day.zone)) {
            day.date -> relativeTimeLabel(quote.createdAt)
            day.date.minusDays(1) -> UiText.Resource(R.string.ui_attachment_quote_yesterday_label)
            else -> relativeDayLabel(quote.createdAt, day.copy(formatter = day.patterns.day))
        }
    }

    val words = remember(quote.quotedText) { quote.quotedText.onRunningLines() }
    val number = displayChapterNumber(quote.chapterRef, quote.chapterNumber)
    val metadata = if (number == null) UiText.Resource(R.string.ui_attachment_quote_book_label,
        listOf(quote.novelTitle, age)) else UiText.Resource(R.string.ui_attachment_quote_label,
        listOf(quote.novelTitle, chapterNumberArgument(number), age))

    Row(Modifier.fillMaxWidth().clickable(request.use.accepts(quote), stringResource(request.use.label)) {
        request.pick(quote)
    }.padding(horizontal = NrSpace.xl, vertical = NrSpace.sm + NrSpace.hair / 2),
        horizontalArrangement = Arrangement.spacedBy(NrLayout.resultPadding),
        verticalAlignment = Alignment.CenterVertically) {
        QuoteThumbnail(card, request.open?.let { open -> { open(quote) } })
        Column(verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
            NrText(NrTextRole.Body, words,
                options = NrTextOptions(maxLines = 3, overflow = TextOverflow.Ellipsis))
            NrText(NrTextRole.Detail, metadata.resolve(), options = NrTextOptions(
                MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis))

            if (quote.publishedPostId != null) NrText(NrTextRole.Meta,
                stringResource(R.string.ui_attachment_published_label),
                options = NrTextOptions(MaterialTheme.colorScheme.primary))
        }
    }
}

/** The card of a row: it opens in full where the drawer shows cards, and is part of the row where it picks one. */
@Composable
private fun QuoteThumbnail(card: CardFace?, open: (() -> Unit)?) {
    val frame = Modifier.width(NrSize.twoLineRow).aspectRatio(NrSocialGeometry.QUOTE_RATIO).clip(NrShape.medium)
    val touch = if (open == null) Modifier.clearAndSetSemantics {}
        else Modifier.clickable(onClickLabel = stringResource(R.string.ui_card_open_description), onClick = open)

    if (card == null) Spacer(frame) else CardPicture(card, frame.then(touch), ratio = NrSocialGeometry.QUOTE_RATIO)
}
