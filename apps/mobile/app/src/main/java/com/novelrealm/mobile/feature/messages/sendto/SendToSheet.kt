package com.novelrealm.mobile.feature.messages.sendto

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.mobile.core.data.messageoutbox.MESSAGE_LIMIT
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrSearchEvents
import com.novelrealm.mobile.core.designsystem.field.NrSearchField
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.icon.NrIcon
import com.novelrealm.mobile.core.designsystem.icon.NrIconSpec
import com.novelrealm.mobile.core.designsystem.shape.NrShape
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.spacing.NrLayout
import com.novelrealm.mobile.core.designsystem.spacing.NrSize
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.network.resolveImageUrl
import com.novelrealm.mobile.core.ui.composer.LengthBudget
import com.novelrealm.mobile.core.ui.sendto.SendItem
import com.novelrealm.mobile.feature.messages.bubble.PostShareCard

private const val GRID_HEIGHT_CELLS = 3

/**
 * « Envoyer », Instagram's sheet: the item on top, a search, the faces to check, then the note and the button once
 * someone is picked. The grid keeps a fixed height, so the sheet does not jump when its people arrive.
 */
@Composable
internal fun SendToSheet(state: SendToUiState, onAction: (SendToAction) -> Unit, onDismiss: () -> Unit) {
    val item = state.item ?: return
    val place = Modifier.padding(horizontal = NrSpace.lg, vertical = NrSpace.xs)

    val sendLabel = stringResource(com.novelrealm.mobile.R.string.messages_send_label)
    NrSheet(NrSheetSpec(sendLabel, initiallyExpanded = true, allowPartial = false), onDismiss) {
        when (item) {
            is SendItem.Share -> SharePreview(item.card, place)
            is SendItem.Post -> PostShareCard(item.post, place.fillMaxWidth())
        }

        RecipientSearch(state.query) { onAction(SendToAction.Search(it)) }
        RecipientGrid(state, onAction, Modifier.weight(1f, fill = false).height(NrSize.gridMin * GRID_HEIGHT_CELLS))

        if (state.picked.isNotEmpty()) SendFooter(state, onAction)
    }
}

/** The item as it will arrive: the cover and the title, « Chapitre 12 », or the words of the quote. */
@Composable
private fun SharePreview(card: MessageShareResponse, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val quote = card.quoteText?.takeIf { card.quoteId != null }
    val detail = when {
        quote != null -> card.novelTitle
        card.chapterNumber != null -> stringResource(
            com.novelrealm.mobile.R.string.messages_share_chapter_number_label, card.chapterNumber)
        else -> stringResource(com.novelrealm.mobile.R.string.messages_share_novel_label)
    }

    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(NrSpace.md), Alignment.CenterVertically) {
        Box(Modifier.width(NrSize.iconState + NrSpace.sm).aspectRatio(NrLayout.coverRatio).clip(NrShape.small)
            .background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
            NrIcon(NrIconSpec(Icons.AutoMirrored.Outlined.MenuBook, null), Modifier.size(NrSize.iconInline),
                tint = colors.onSurfaceVariant)
            card.coverUrl?.let {
                AsyncImage(resolveImageUrl(it), null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
            }
        }

    val quotePreview = if (quote == null) null else stringResource(
        com.novelrealm.mobile.R.string.messages_send_quote_preview, quote)
        Column(Modifier.weight(1f)) {
            NrText(NrTextRole.Item, quotePreview ?: card.novelTitle,
                options = NrTextOptions(color = colors.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    fontStyle = if (quote != null) FontStyle.Italic else null))
            NrText(NrTextRole.Secondary, detail,
                options = NrTextOptions(color = colors.onSurfaceVariant, maxLines = 1,
                    overflow = TextOverflow.Ellipsis))
        }
    }
}

@Composable
private fun RecipientSearch(query: String, search: (String) -> Unit) {
    val field = rememberDraftFieldState(query)

    NrSearchField(field.value, NrSearchEvents(
        stringResource(com.novelrealm.mobile.R.string.messages_mailbox_search_description),
        { field.edit(it)?.let(search) }),
        Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.sm))
}

/** The note, what the people picked will meet, and « Envoyer ». */
@Composable
private fun SendFooter(state: SendToUiState, onAction: (SendToAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val note = rememberDraftFieldState(state.note)
    val reachLine = state.reachLine()?.resolve()
    val noteLine = state.noteLine()?.resolve()
    val lines = listOfNotNull(reachLine, noteLine)
    val failureLine = state.failureLine()?.resolve()
    val status = when {
        state.sending -> NrButtonStatus.Loading
        state.noteFits -> NrButtonStatus.Ready
        else -> NrButtonStatus.Disabled
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.sm),
        verticalArrangement = Arrangement.spacedBy(NrSpace.sm)) {
        NrTextField(NrFieldModel(note.value,
            stringResource(com.novelrealm.mobile.R.string.messages_send_note_hint), imeAction = ImeAction.Done,
            enabled = !state.sending, sentences = true), NrFieldEvents({ edited ->
            note.edit(edited)?.let { onAction(SendToAction.Note(it)) }
        }))

        LengthBudget(state.note.length, MESSAGE_LIMIT, Modifier.align(Alignment.End))

        lines.forEach { NrText(NrTextRole.Detail, it, options = NrTextOptions(color = colors.onSurfaceVariant)) }

        if (failureLine != null) {
            NrText(NrTextRole.Detail, failureLine, Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                NrTextOptions(color = colors.error))
        }

        NrButton(NrButtonSpec(state.buttonLabel().resolve(), state = status), { onAction(SendToAction.Send) },
            Modifier.fillMaxWidth())
    }
}
