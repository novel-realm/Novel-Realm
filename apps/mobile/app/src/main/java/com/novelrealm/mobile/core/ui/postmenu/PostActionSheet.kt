package com.novelrealm.mobile.core.ui.postmenu

import android.content.ClipData
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.passage.printedQuote
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetActions
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import kotlinx.coroutines.launch

internal val SocialPostResponse.editable: Boolean
    get() = mine && !deleted && !takenDown && !spoilerHidden && content != null

internal class AuthorOptions(val edit: () -> Unit, val delete: () -> Unit,
    val media: List<NrMenuItemSpec> = emptyList())

@Composable
internal fun AuthorPostSheet(post: SocialPostResponse, options: AuthorOptions, exit: NrSheetExit) {
    val edit = NrMenuItemSpec(stringResource(R.string.common_edit), options.edit, Icons.Outlined.Edit)
    val delete = NrMenuItemSpec(stringResource(R.string.common_delete), options.delete, Icons.Outlined.Delete,
        destructive = true)
    val rows = listOfNotNull(edit.takeIf { post.editable }) + options.media + listOfNotNull(copyOption(post), delete)

    PostActionSheet(rows, exit)
}

@Composable
internal fun copyOption(post: SocialPostResponse): NrMenuItemSpec? {
    val text = post.content?.run { text ?: post.printedQuote ?: reviewText }
        ?.takeIf { it.isNotBlank() } ?: return null
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val clipLabel = stringResource(R.string.common_post_label)

    return NrMenuItemSpec(stringResource(R.string.feed_copy_text_label), {
        scope.launch { clipboard.setClipEntry(ClipData.newPlainText(clipLabel, text).toClipEntry()) }
    }, Icons.Outlined.ContentCopy)
}

@Composable
internal fun PostActionSheet(rows: List<NrMenuItemSpec>, exit: NrSheetExit) {
    NrSheet(NrSheetSpec(stringResource(R.string.feed_post_actions_description), titled = false), exit) {
        NrSheetActions(rows, exit.close)
    }
}
