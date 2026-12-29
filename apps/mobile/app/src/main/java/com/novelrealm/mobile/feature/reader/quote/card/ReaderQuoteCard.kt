package com.novelrealm.mobile.feature.reader.quote.card

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Style
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.sp
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.cardprint.printing.spectralAsset
import com.novelrealm.mobile.core.designsystem.elevation.NrElevation
import com.novelrealm.mobile.core.designsystem.excerpt.onRunningLines
import com.novelrealm.mobile.core.designsystem.keyboard.nrOverlayFocus
import com.novelrealm.mobile.core.designsystem.keyboard.readWhenReady
import com.novelrealm.mobile.core.designsystem.row.NrActionCell
import com.novelrealm.mobile.core.designsystem.row.NrActionRow
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.surface.NrDivider
import com.novelrealm.mobile.core.designsystem.surface.NrSurface
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceRole
import com.novelrealm.mobile.core.designsystem.surface.NrSurfaceSpec
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.designsystem.theme.materialColors
import com.novelrealm.mobile.core.ui.bookcard.BookBackdrop
import com.novelrealm.mobile.core.ui.bookcard.BookSurface
import com.novelrealm.mobile.core.ui.bookcard.cacheBookRow
import com.novelrealm.mobile.core.ui.novel.CoverFrame
import com.novelrealm.mobile.core.ui.novel.NovelCover

private const val CUSTOMIZE_WEIGHT = 1.5f
private const val SHARE_WEIGHT = 1.2f
private const val QUOTE_LINES = 3
private val WordsSize = 18.sp
private val WordsHeight = 25.sp
private val WordsTracking = 0.25.sp

internal data class QuoteCardContent(val cover: String?, val text: String, val fresh: Boolean,
    val ready: () -> Boolean = { true })

internal data class QuoteCardActions(
    val remove: () -> Unit,
    val customize: () -> Unit,
    val share: () -> Unit,
    val close: () -> Unit,
)

@Composable
internal fun ReaderQuoteCard(content: QuoteCardContent, actions: QuoteCardActions, modifier: Modifier = Modifier) {
    val surface = NrSurfaceSpec(NrSurfaceRole.Raised, NrShape.large, NrElevation.bar, outlined = true)

    NrSurface(surface, modifier.widthIn(max = NrLayout.sheetWidth).nrOverlayFocus()) {
        BookBackdrop(content.cover, BookSurface.Quote, Modifier.padding(NrLayout.hairline).cacheBookRow()) {
            BoxWithConstraints {
                // Leave a line of the page above the actions even when the phone is on its side.
                val room = maxHeight - NrSize.twoLineRow - NrReadingGeometry.quoteLineGap - NrSize.touch * 2
                val cover = NrReadingGeometry.quoteCover / NrLayout.coverRatio + NrSpace.md * 2

                Column {
                    QuoteWords(content, actions.close, Modifier.heightIn(max = maxOf(cover, room)))
                    NrDivider()
                    QuoteActions(content.fresh, actions)
                }
            }
        }
    }
}

@Composable
private fun QuoteWords(content: QuoteCardContent, close: () -> Unit, modifier: Modifier = Modifier) {
    val assets = LocalContext.current.assets
    val style = remember(assets) {
        val weight = FontWeight.Medium
        val font = Font(spectralAsset(weight.weight, italic = false), assets, weight)

        TextStyle(fontFamily = FontFamily(font), fontWeight = weight, fontSize = WordsSize,
            lineHeight = WordsHeight, letterSpacing = WordsTracking)
    }

    val label = stringResource(R.string.common_close)
    val words = remember(content.text) { content.text.onRunningLines() }
    val focus = remember(words) { FocusRequester() }

    Row(modifier.padding(start = NrSpace.md, top = NrSpace.md, end = NrSpace.lg, bottom = NrSpace.md),
        horizontalArrangement = Arrangement.spacedBy(NrReadingGeometry.quoteGap),
        verticalAlignment = Alignment.CenterVertically) {
        NovelCover(content.cover, null, Modifier.width(NrReadingGeometry.quoteCover), CoverFrame(shape = NrShape.small))
        NrText(NrTextRole.Body, words, Modifier.weight(1f).readWhenReady(focus, content.ready).semantics {
            dismiss(label) { close(); true }
        }, NrTextOptions(style = style, maxLines = QUOTE_LINES, overflow = TextOverflow.Ellipsis))
    }
}

@Composable
private fun QuoteActions(fresh: Boolean, actions: QuoteCardActions) {
    val colors = materialColors()
    val remove = if (fresh) NrActionCell(stringResource(R.string.common_cancel), colors.inkMuted, actions.remove)
        else NrActionCell(stringResource(R.string.common_delete), colors.dangerInk, actions.remove)

    NrActionRow(listOf(
        remove,
        NrActionCell(stringResource(R.string.reader_quote_customize_label), colors.ink, actions.customize,
            Icons.Outlined.Style, CUSTOMIZE_WEIGHT),
        NrActionCell(stringResource(R.string.common_share), colors.accentInk, actions.share,
            Icons.Outlined.Share, SHARE_WEIGHT),
    ))
}

@Preview(widthDp = 387)
@Composable
private fun ReaderQuoteCardPreview() {
    NovelRealmTheme {
        ReaderQuoteCard(QuoteCardContent(null, "The train left at dusk.", fresh = true),
            QuoteCardActions({}, {}, {}, {}))
    }
}
