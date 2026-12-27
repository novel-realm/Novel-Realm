package com.novelrealm.mobile.feature.reader.passage.text

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.feature.reader.passage.social.MovedPassage
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialAction
import com.novelrealm.mobile.feature.reader.passage.social.PassageSocialViewModel

/**
 * The comments whose passage left the text of the chapter, counted at its end. When the app placed them itself, a tap
 * opens them in one thread, apart from the text.
 */
@Composable
internal fun ColumnScope.OrphanedCommentsPanel(chapterId: Long, foreground: Color, modifier: Modifier = Modifier,
    viewModel: PassageSocialViewModel = viewModel(key = passagesKey(chapterId),
        factory = PassageSocialViewModel.factory(chapterId))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val count = state.withPendingRemovals().orphanedComments

    if (count == 0L) return

    val orphans = state.orphans
    val description = stringResource(R.string.reader_orphan_comments_description)
    val open = if (orphans.isEmpty()) Modifier else Modifier.clickable(onClickLabel = description) {
        viewModel.onAction(PassageSocialAction.OpenThread(NO_BLOCK, moved = MovedPassage(orphans)))
    }

    CompositionLocalProvider(LocalContentColor provides foreground) {
        Row(modifier.fillMaxWidth().then(open).padding(bottom = NrSpace.lg),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
            NrIcon(NrIconSpec(Icons.Outlined.LinkOff, size = NrSize.iconMeta))

            val label = pluralStringResource(R.plurals.reader_orphan_comment_count, count.toInt(), count)
            NrText(NrTextRole.Secondary, label)
        }
    }
}
