package com.novelrealm.mobile.feature.messages.draft

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.designsystem.button.NrIconButton
import com.novelrealm.mobile.core.designsystem.button.NrIconButtonSpec
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.feature.messages.preview.messageExcerpt

/** The card or GIF attached to the draft, above the field that stays editable for a comment. */
@Composable
internal fun AttachmentPreview(draft: MessageDraft, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    if (!draft.attached) return

    val colors = MaterialTheme.colorScheme
    val (title, detail) = draft.attachmentLines()

    Row(modifier.fillMaxWidth().clip(NrShape.medium).border(NrLayout.hairline, colors.outlineVariant, NrShape.medium)
        .padding(start = NrSpace.sm, top = NrSpace.sm, bottom = NrSpace.sm),
        horizontalArrangement = Arrangement.spacedBy(NrSpace.md), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(NrSize.iconState).aspectRatio(NrLayout.coverRatio).clip(NrShape.tiny)
            .background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
            NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.MenuBook, null), Modifier.size(NrSize.iconMeta),
                tint = colors.onSurfaceVariant)
            draft.thumbnail()?.let {
                AsyncImage(resolveImageUrl(it), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
        }

        Column(Modifier.weight(1f)) {
            NrText(NrTextRole.Label, title, options = NrTextOptions(maxLines = 1, overflow = TextOverflow.Ellipsis))
            NrText(NrTextRole.Meta, detail, options = NrTextOptions(color = colors.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
        }

        NrIconButton(NrIconButtonSpec(
            stringResource(com.novelrealm.mobile.R.string.messages_attachment_remove_label), Icons.Outlined.Close),
            onRemove)
    }
}

private fun MessageDraft.thumbnail(): String? = if (kind == MessageKind.GIF) gif?.previewUrl else share?.coverUrl

@Composable
private fun MessageDraft.attachmentLines(): Pair<String, String> {
    val card = share ?: return stringResource(com.novelrealm.mobile.R.string.messages_preview_gif_label) to
        stringResource(com.novelrealm.mobile.R.string.messages_attachment_gif_detail)

    return card.novelTitle to when (kind) {
        MessageKind.QUOTE -> card.quoteText.orEmpty().messageExcerpt()
        MessageKind.CHAPTER -> if (card.chapterNumber != null) {
            stringResource(com.novelrealm.mobile.R.string.messages_share_chapter_number_label, card.chapterNumber)
        } else stringResource(com.novelrealm.mobile.R.string.messages_preview_chapter_label)
        else -> stringResource(com.novelrealm.mobile.R.string.messages_preview_novel_label)
    }
}
