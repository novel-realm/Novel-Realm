package com.novelrealm.mobile.feature.messages.sharing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.GifBox
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrGlyphs
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.row.NrListRow
import com.novelrealm.mobile.core.designsystem.row.NrRowSpec
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.spacing.NrSize

/** What « + » attaches: a novel, a quote, or a GIF, which [onPick] receives as null. */
@Composable
internal fun AttachSheet(gifs: Boolean, onPick: (MessageKind?) -> Unit, exit: NrSheetExit) {
    val title = stringResource(R.string.messages_attachment_add_description)

    NrSheet(NrSheetSpec(title, allowPartial = false), exit) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            AttachRow(stringResource(R.string.messages_preview_novel_label),
                NrGlyphs.Novel) { onPick(MessageKind.NOVEL) }
            AttachRow(stringResource(R.string.messages_preview_quote_label),
                Icons.Outlined.FormatQuote) { onPick(MessageKind.QUOTE) }

            if (gifs) AttachRow(stringResource(R.string.messages_preview_gif_label),
                Icons.Outlined.GifBox) { onPick(null) }
        }
    }
}

@Composable
private fun AttachRow(title: String, icon: ImageVector, onClick: () -> Unit) {
    NrListRow(NrRowSpec(title, onClick = onClick), leading = {
        NrIcon(NrIconSpec(icon, null), Modifier.size(NrSize.iconAction),
            tint = MaterialTheme.colorScheme.onSurfaceVariant)
    })
}
