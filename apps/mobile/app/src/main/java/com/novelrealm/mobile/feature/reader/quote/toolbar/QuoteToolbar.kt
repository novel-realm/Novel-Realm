package com.novelrealm.mobile.feature.reader.quote.toolbar

import android.content.ClipData
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.round
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.spacing.NrReadingGeometry
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.feature.reader.quote.creation.ChapterQuoteAction
import com.novelrealm.mobile.feature.reader.quote.handles.SelectionViewportState
import com.novelrealm.mobile.feature.reader.quote.selection.MAX_QUOTE_LENGTH
import com.novelrealm.mobile.feature.reader.quote.selection.QuoteBoundary
import com.novelrealm.mobile.feature.reader.quote.selection.shows
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

private val ToolbarGap = NrSpace.xs
private val ToolbarEdgeMargin = NrSpace.md

private const val HIDDEN_SCALE = 0.8f

private val GrowUpwards = TransformOrigin(0.5f, 1f)
private val GrowDownwards = TransformOrigin(0.5f, 0f)

@Composable
internal fun QuoteToolbar(viewport: SelectionViewportState, showComments: Boolean, onComment: (Int) -> Unit) {
    val quote = viewport.quote

    val range = quote.drawn?.takeIf { quote.sentenceDrag == null } ?: return
    val text = remember(range, quote) { range.textIn(quote.blocks) }
    val length = text.trim(Character::isWhitespace).length
    val visible = quote.active && viewport.drag == null
    val policy = quote.motion.level
    val motion = remember { ToolbarMotion() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val spacing = with(LocalDensity.current) {
        ToolbarSpacing(ToolbarGap.toPx(), NrReadingGeometry.selectionBarDrop.toPx(), ToolbarEdgeMargin.toPx())
    }

    LaunchedEffect(visible, policy) { motion.show(visible, policy) }
    LaunchedEffect(viewport, spacing, policy) {
        val placements = snapshotFlow { viewport.placement(size, spacing) }.filterNotNull()
        motion.follow(placements, policy)
    }

    if (!visible) return

    // The place is one on screen, which a right-to-left layout does not mirror.
    Box(
        Modifier
            .fillMaxSize()
            .padding(horizontal = ToolbarEdgeMargin)
            .wrapContentSize(AbsoluteAlignment.TopLeft)
            .absoluteOffset { (motion.position.value - Offset(spacing.edgeMargin, viewport.shift)).round() }
            .onSizeChanged { size = it }
            .graphicsLayer {
                val shown = motion.appearance.value
                alpha = shown.coerceIn(0f, 1f)
                scaleX = HIDDEN_SCALE + (1f - HIDDEN_SCALE) * shown
                scaleY = scaleX
                transformOrigin = if (motion.above) GrowUpwards else GrowDownwards
            },
    ) {
        ToolbarPill(
            actions = toolbarActions(viewport, text, showComments, onComment),
            notice = toolbarNotice(quote.uiState.error, length),
        )
    }
}

@Composable
private fun toolbarActions(
    viewport: SelectionViewportState,
    text: String,
    showComments: Boolean,
    onComment: (Int) -> Unit,
): ToolbarActions {
    val quote = viewport.quote
    val range = quote.drawn
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val passageLabel = stringResource(R.string.reader_quote_toolbar_passage_label)
    val length = text.trim(Character::isWhitespace).length
    val block = range?.start?.block?.takeIf { showComments && it == range.end.block }

    return ToolbarActions(
        canCite = length in 1..MAX_QUOTE_LENGTH,
        onCite = { quote.onAction(ChapterQuoteAction.Save) },
        onComment = block?.let { { onComment(it) } },
        onCopy = {
            scope.launch {
                clipboard.setClipEntry(ClipData.newPlainText(passageLabel, text).toClipEntry())
                quote.clear()
            }
        },
    )
}

private fun SelectionViewportState.placement(size: IntSize, spacing: ToolbarSpacing): ToolbarPlacement? {
    val passage = quote.drawn

    if (passage == null || quote.layout.geometry?.shows(passage) != true) return null

    // Offscreen paragraphs have no layout, but their selection continues to the edge.
    val start = handle(QuoteBoundary.START)?.caret ?: Rect.Zero
    val end = handle(QuoteBoundary.END)?.caret ?: Rect(Offset(bounds.width, bounds.height), Size.Zero)
    val place = spacing.place(start, end, bounds.size, size)

    return place.copy(offset = place.offset + Offset(0f, shift))
}
