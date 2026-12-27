package com.novelrealm.mobile.feature.quote.gallery.chrome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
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
import com.novelrealm.mobile.core.ui.novel.chapterLine
import com.novelrealm.mobile.core.ui.novel.chapterNumberArgument
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryAction
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryCommand
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryItem
import com.novelrealm.mobile.feature.quote.gallery.viewer.GalleryUiState

/**
 * Close, what the item shown is, the post of a profile's card, and where the item stands among the others. A card
 * names its novel and its chapter; an image its author, and its book or its date.
 */
@Composable
internal fun GalleryTopBar(state: GalleryUiState, onAction: (GalleryAction) -> Unit) {
    val item = state.current ?: return
    val (title, detail) = item.titles()

    Row(Modifier.fillMaxSize().padding(horizontal = NrSpace.xs), Arrangement.spacedBy(NrSpace.xs),
        Alignment.CenterVertically) {
        NrIconButton(NrIconButtonSpec(stringResource(R.string.common_close), Icons.Outlined.Close),
            { onAction(GalleryAction.Close) })
        Column(Modifier.weight(1f)) {
            NrText(NrTextRole.Item, title, options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))
            CompositionLocalProvider(LocalContentColor provides materialAppearance().colors.inkMuted) {
                NrText(NrTextRole.Meta, detail,
                    options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))
            }
        }

        if (GalleryCommand.POST in state.commands) {
            NrDestination(NrDestinationSpec(stringResource(R.string.common_post_label),
                Icons.AutoMirrored.Outlined.OpenInNew, compact = true),
                { onAction(GalleryAction.Run(GalleryCommand.POST)) })
        }

        if (state.items.size > 1) {
            NrText(NrTextRole.Meta, stringResource(R.string.quote_gallery_position_label,
                state.index + 1, state.items.size), Modifier.padding(end = NrSpace.md))
        }
    }
}

/**
 * What anyone can do with the item shown, and what its author can: at most five, spread across the row. Only a quote
 * its owner still has goes in a message, as the server allows.
 */
@Composable
internal fun GalleryActions(state: GalleryUiState, onAction: (GalleryAction) -> Unit) {
    Row(Modifier.fillMaxSize().padding(horizontal = NrSpace.lg), Arrangement.SpaceEvenly,
        Alignment.CenterVertically) {
        state.commands.filter { it != GalleryCommand.POST }.forEach { command ->
            NrDestination(destination(command, state.busy), { onAction(GalleryAction.Run(command)) })
        }
    }
}

@Composable
private fun destination(command: GalleryCommand, busy: GalleryCommand?): NrDestinationSpec = when (command) {
    GalleryCommand.SHARE -> NrDestinationSpec(stringResource(R.string.common_share), Icons.Outlined.Share,
        busy = busy == command)
    GalleryCommand.SEND -> NrDestinationSpec(stringResource(R.string.common_send), Icons.AutoMirrored.Outlined.Send)
    GalleryCommand.SAVE -> NrDestinationSpec(stringResource(R.string.common_download), Icons.Outlined.Download,
        busy = busy == command)
    GalleryCommand.NOVEL -> NrDestinationSpec(stringResource(R.string.common_open_novel),
        Icons.AutoMirrored.Outlined.MenuBook)
    GalleryCommand.EDIT, GalleryCommand.POST -> NrDestinationSpec(stringResource(R.string.common_edit),
        Icons.Outlined.Edit)
}

@Composable
private fun GalleryItem.titles(): Pair<String, String> = when (this) {
    is GalleryItem.Card -> passage.novel to chapterLine(passage.chapterTitle, passage.sourceNumber).resolve()
    is GalleryItem.Image -> (author ?: stringResource(R.string.common_deleted_account_label)) to when {
        bookLabel != null && chapterNumber != null -> UiText.Resource(R.string.quote_gallery_book_chapter_label,
            listOf(bookLabel, chapterNumberArgument(chapterNumber))).resolve()
        bookLabel != null -> bookLabel
        else -> relativeTimeLabel(publishedAt).resolve()
    }
}
