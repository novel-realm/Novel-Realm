package com.novelrealm.mobile.core.ui.postmenu

import android.content.ClipData
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.menu.NrMenuItemSpec
import com.novelrealm.mobile.core.designsystem.menu.NrMenuRow
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetHandle
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import kotlinx.coroutines.launch

internal val SocialPostResponse.editable: Boolean
    get() = mine && !deleted && !takenDown && !spoilerHidden && content != null

internal class AuthorOptions(val edit: () -> Unit, val delete: () -> Unit,
    val media: List<NrMenuItemSpec> = emptyList())

@Composable
internal fun AuthorPostSheet(post: SocialPostResponse, options: AuthorOptions, close: () -> Unit) {
    val edit = NrMenuItemSpec(stringResource(R.string.common_edit), options.edit, Icons.Outlined.Edit)
    val delete = NrMenuItemSpec(stringResource(R.string.common_delete), options.delete, Icons.Outlined.Delete,
        destructive = true)
    val rows = listOfNotNull(edit.takeIf { post.editable }) + options.media + listOfNotNull(copyOption(post), delete)

    PostActionSheet(rows, close)
}

@Composable
internal fun copyOption(post: SocialPostResponse): NrMenuItemSpec? {
    val text = post.content?.run { text ?: quotedText ?: reviewText }?.takeIf { it.isNotBlank() } ?: return null
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val clipLabel = stringResource(R.string.common_post_label)

    return NrMenuItemSpec(stringResource(R.string.feed_copy_text_label), {
        scope.launch { clipboard.setClipEntry(ClipData.newPlainText(clipLabel, text).toClipEntry()) }
    }, Icons.Outlined.ContentCopy)
}

@Composable
internal fun PostActionSheet(rows: List<NrMenuItemSpec>, close: () -> Unit) {
    NrSheet(NrSheetSpec(stringResource(R.string.feed_post_actions_description), titled = false), close) {
        NrSheetHandle()
        Column(Modifier.verticalScroll(rememberScrollState())) {
            val item = Modifier.fillMaxWidth().heightIn(min = NrSize.row).padding(horizontal = NrSpace.lg)

            rows.forEach { row -> NrMenuRow(row.copy(labelRole = NrTextRole.Body), close, item) }

            Spacer(Modifier.navigationBarsPadding().height(NrSpace.sm))
        }
    }
}
