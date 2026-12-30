package com.novelrealm.mobile.feature.gallery.chrome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.editor.NrDestination
import com.novelrealm.mobile.core.designsystem.editor.NrDestinationSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.date.relativeTimeLabel
import com.novelrealm.mobile.core.ui.novel.chapterNumberArgument
import com.novelrealm.mobile.feature.gallery.viewer.GalleryAction
import com.novelrealm.mobile.feature.gallery.viewer.GalleryEvents
import com.novelrealm.mobile.feature.gallery.viewer.GalleryItem
import com.novelrealm.mobile.feature.gallery.viewer.GalleryTask
import com.novelrealm.mobile.feature.gallery.viewer.GalleryUiState

/** Close, whose image it is, its book or its date, and where it stands among the others. */
@Composable
internal fun GalleryTopBar(state: GalleryUiState, onClose: () -> Unit) {
    val item = state.current ?: return

    Row(Modifier.fillMaxSize().padding(horizontal = NrSpace.xs), Arrangement.spacedBy(NrSpace.xs),
        Alignment.CenterVertically) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Outlined.Close), onClose)
        Column(Modifier.weight(1f)) {
            NrText(NrTextRole.Item, item.author ?: stringResource(R.string.common_deleted_account_label),
                options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))
            CompositionLocalProvider(LocalContentColor provides materialAppearance().colors.inkMuted) {
                NrText(NrTextRole.Meta, item.detail(),
                    options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))
            }
        }

        if (state.items.size > 1) {
            NrText(NrTextRole.Meta, stringResource(R.string.gallery_position_label,
                state.index + 1, state.items.size), Modifier.padding(end = NrSpace.md))
        }
    }
}

/** What anyone can do with the image shown: share it, download it, and reach the novel of its post. */
@Composable
internal fun GalleryActions(state: GalleryUiState, events: GalleryEvents) {
    val novel = state.current?.novel

    Row(Modifier.fillMaxSize().padding(horizontal = NrSpace.lg), Arrangement.SpaceEvenly,
        Alignment.CenterVertically) {
        NrDestination(NrDestinationSpec(stringResource(R.string.common_share), Icons.Outlined.Share,
            busy = state.busy == GalleryTask.SHARE), { events.onAction(GalleryAction.Share) })
        NrDestination(NrDestinationSpec(stringResource(R.string.common_download), Icons.Outlined.Download,
            busy = state.busy == GalleryTask.SAVE), events.save)

        if (novel != null) NrDestination(NrDestinationSpec(stringResource(R.string.common_open_novel),
            Icons.AutoMirrored.Outlined.MenuBook), { events.navigation.onOpenNovel(novel) })
    }
}

@Composable
private fun GalleryItem.detail(): String = when {
    bookLabel != null && chapterNumber != null -> UiText.Resource(R.string.gallery_book_chapter_label,
        listOf(bookLabel, chapterNumberArgument(chapterNumber))).resolve()
    bookLabel != null -> bookLabel
    else -> relativeTimeLabel(publishedAt).resolve()
}
