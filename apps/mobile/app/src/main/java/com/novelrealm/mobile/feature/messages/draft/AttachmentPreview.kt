package com.novelrealm.mobile.feature.messages.draft

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.attachment.line.Attachment
import com.novelrealm.mobile.core.ui.attachment.line.AttachmentLine
import com.novelrealm.mobile.core.ui.attachment.line.AttachmentPlace
import com.novelrealm.mobile.core.ui.attachment.line.attachedQuote
import com.novelrealm.mobile.core.ui.bookcard.displayNumber
import com.novelrealm.mobile.core.ui.bookcard.heading
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.preview.avatar

@Composable
internal fun AttachmentPreview(draft: MessageDraft, events: ComposerEvents, modifier: Modifier = Modifier) {
    val motion = materialAppearance().motion
    val size = if (motion.decorated) Modifier.animateContentSize(motion.effect()) else Modifier

    Column(modifier.then(size)) {
        val share = draft.share
        val gif = draft.gif
        val item = when {
            draft.editingId != null -> null
            draft.post != null -> Attachment.Post(draft.post.author?.avatar())
            gif != null -> Attachment.Gif(gif.url, gif.previewUrl)
            share != null && draft.kind == MessageKind.QUOTE -> key(share, events.cards.printQuote) {
                attachedQuote(share.novelTitle, share.displayNumber) { events.cards.printQuote(share, true, null, it) }
            }

            share != null -> Attachment.Book(share.heading(null, short = true, localNumber = draft.book?.number),
                events.chapter.takeIf { draft.book != null })
            else -> null
        }

        if (item != null) AttachmentLine(item, AttachmentPlace.Message,
            { events.send(ConversationAction.ClearAttachment) }, Modifier.padding(bottom = NrSpace.sm))
    }
}
