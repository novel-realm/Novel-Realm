package com.novelrealm.mobile.feature.reader.passage.thread

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetHeader
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.comment.discussion.commentsTitle
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction

/** The count of the thread, and the quote of its passage when the text still holds it ([quotable]). */
@Composable
internal fun ThreadSheetHeader(count: Long, quotable: Boolean, exit: NrSheetExit,
    onAction: (PassageSocialAction) -> Unit) {
    NrSheetHeader(commentsTitle(count).resolve()) {
        if (quotable) NrIconButton(NrIconButtonSpec(stringResource(R.string.reader_passage_quote_label),
            Icons.Outlined.FormatQuote), { exit.leave { onAction(PassageSocialAction.QuoteThreadBlock) } })
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Outlined.Close),
            { exit.leave() })
    }
}
