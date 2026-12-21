package com.novelrealm.mobile.feature.socialfeed.composer

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeleton
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonBlock
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.feature.socialfeed.composertools.ChapterChoices
import com.novelrealm.mobile.feature.socialfeed.composertools.ChapterPicker
import com.novelrealm.mobile.feature.socialfeed.composertools.NovelLinkChoices
import com.novelrealm.mobile.feature.socialfeed.composertools.NovelLinkEvents
import com.novelrealm.mobile.feature.socialfeed.composertools.NovelLinkPicker

@Composable
internal fun ComposerSheets(state: ComposerUiState, navigation: ComposerNavigation, send: (ComposerAction) -> Unit) {
    val close = { send(ComposerAction.Open(null)) }

    when (state.sheet) {
        ComposerSheet.Book -> NrSheet(NrSheetSpec(
            stringResource(com.novelrealm.mobile.R.string.feed_link_novel_title), initiallyExpanded = true,
        ), close) {
            NovelLinkPicker(NovelLinkChoices(state.recent, state.linkable), NovelLinkEvents(
                { send(ComposerAction.SearchNovels(it)) }, { send(ComposerAction.PickBook(it)) }))
        }
        ComposerSheet.Chapter -> NrSheet(NrSheetSpec(
            stringResource(com.novelrealm.mobile.R.string.feed_linked_chapter_title), initiallyExpanded = true,
        ), close) {
            val book = state.draft.book

            ChapterPicker(ChapterChoices(state.chapters, book?.veilingChapterId),
                { send(ComposerAction.PickChapter(it)) })
        }
        ComposerSheet.Cards -> NrSheet(NrSheetSpec(
            stringResource(com.novelrealm.mobile.R.string.feed_my_quotes_title), initiallyExpanded = true,
        ), close) {
            CardPicker(state.quotes, navigation) { send(ComposerAction.PickCard(it)) }
        }
        null -> Unit
    }
}

/** The member's quotes not published yet, as the tiles of their profile; a tap attaches the card. */
@Composable
private fun CardPicker(quotes: List<QuoteResponse>?, navigation: ComposerNavigation, pick: (QuoteResponse) -> Unit) {
    when {
        quotes == null -> NrSkeleton(NrSkeletonPattern.MediaGrid)
        quotes.isEmpty() -> NrText(NrTextRole.Secondary,
            stringResource(com.novelrealm.mobile.R.string.feed_quote_picker_empty),
            Modifier.padding(NrSpace.lg))
        else -> LazyVerticalGrid(GridCells.Fixed(COLUMNS), Modifier.padding(horizontal = NrSpace.lg),
            horizontalArrangement = Arrangement.spacedBy(NrSpace.sm),
            verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            items(quotes, key = { it.id }) { quote -> CardTile(quote, navigation) { pick(quote) } }
        }
    }
}

@Composable
private fun CardTile(quote: QuoteResponse, navigation: ComposerNavigation, pick: () -> Unit) {
    val printed by produceState<ImageBitmap?>(null, quote.id) {
        value = navigation.printCard(CardPassage.from(quote), quote.id, TILE_WIDTH_PX)?.asImageBitmap()
    }

    val tile = Modifier.fillMaxWidth().aspectRatio(TILE_RATIO).clip(NrShape.small)
        .clickable(onClickLabel = stringResource(com.novelrealm.mobile.R.string.feed_attach_card_description),
            onClick = pick)
    val image = printed

    if (image == null) NrSkeletonBlock(tile)
    else Image(image, quote.quotedText, tile, contentScale = ContentScale.Crop)
}

private const val COLUMNS = 3
private const val TILE_WIDTH_PX = 360
private const val TILE_RATIO = 4f / 5f
