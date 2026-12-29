package com.novelrealm.mobile.feature.reader.quote.toolbar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.actionpill.NrActionPill
import com.novelrealm.mobile.core.designsystem.actionpill.NrPillItem
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.feature.reader.quote.selection.MAX_QUOTE_LENGTH

/** What the toolbar does with a passage; without [onComment], it does not offer to comment on it. */
internal class ToolbarActions(
    val canCite: Boolean,
    val onCite: () -> Unit,
    val onComment: (() -> Unit)?,
    val onCopy: () -> Unit,
)

internal data class ToolbarNotice(val text: UiText, val count: UiText?)

internal fun toolbarNotice(error: UiText?, length: Int): ToolbarNotice? = when {
    error != null -> ToolbarNotice(error, count = null)
    length > MAX_QUOTE_LENGTH -> ToolbarNotice(UiText.Resource(R.string.reader_quote_too_long_error),
        UiText.Resource(R.string.reader_quote_length_count, listOf(length, MAX_QUOTE_LENGTH)))
    else -> null
}

@Composable
internal fun ToolbarPill(actions: ToolbarActions, notice: ToolbarNotice?) {
    val cite = NrPillItem(stringResource(R.string.reader_quote_cite_label), Icons.Rounded.FormatQuote,
        actions.onCite, actions.canCite, highlighted = true)
    val comment = actions.onComment?.let {
        NrPillItem(stringResource(R.string.reader_quote_comment_label), Icons.Outlined.ChatBubbleOutline, it)
    }

    val copy = NrPillItem(stringResource(R.string.common_copy), Icons.Outlined.ContentCopy, actions.onCopy)

    NrActionPill(listOfNotNull(cite, comment, copy), note = notice?.let { { ToolbarNote(it) } })
}

@Composable
private fun ToolbarNote(notice: ToolbarNotice) {
    Column(Modifier.fillMaxWidth().padding(NrSpace.md).semantics(mergeDescendants = true) {
        liveRegion = LiveRegionMode.Polite
    }, verticalArrangement = Arrangement.spacedBy(NrSpace.xs)) {
        NrText(NrTextRole.Secondary, notice.text.resolve())
        notice.count?.let { NrText(NrTextRole.Meta, it.resolve()) }
    }
}
