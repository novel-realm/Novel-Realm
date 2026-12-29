package com.novelrealm.mobile.feature.reader.quote.selection

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.novelrealm.mobile.feature.reader.quote.highlight.selectionHighlight
import com.novelrealm.mobile.feature.reader.style.ReaderStyle

/**
 * The text of a paragraph, with no callback of its own: plain text takes the fast path of `BasicText`, and the page
 * measures the same layout itself when a selection or a position needs it.
 */
@Composable
internal fun SelectableBlockText(
    text: String,
    selection: ParagraphSelection,
    style: ReaderStyle,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = text,
        style = style.textStyle.copy(color = style.foreground),
        modifier = modifier.selectionHighlight(selection.highlight, style.selection),
    )
}
