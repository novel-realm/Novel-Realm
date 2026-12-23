package com.novelrealm.mobile.feature.messages.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.messages.Mailbox
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.avatar.displayName
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRowSpec

/** The row's spoken description, including its message, unread state, and conversation settings. */
@Composable
internal fun rowDescription(row: MailboxRowSpec, time: String): String {
    val chat = row.chat
    val unread = when {
        chat.unreadCount <= 0 -> null
        row.folder == Mailbox.Requests -> stringResource(R.string.messages_mailbox_unread_request_state)
        else -> pluralStringResource(R.plurals.messages_mailbox_unread_count, chat.unreadCount.toInt(),
            chat.unreadCount)
    }

    val message = when {
        row.refused -> stringResource(R.string.messages_status_unsent)
        row.typing -> stringResource(R.string.messages_conversation_typing_state)
        else -> chat.previewLine().resolveText().messageExcerpt().ifEmpty { null }
    }

    val pinned = stringResource(R.string.messages_mailbox_pinned_state).takeIf { chat.pinned }
    val muted = stringResource(R.string.messages_mailbox_muted_state).takeIf { chat.muted }
    val parts = listOfNotNull(chat.member.avatar().displayName(), unread, time.ifEmpty { null }, message, pinned, muted)

    return parts.joinToString(", ")
}

@Composable
internal fun List<UiText>.resolveText(): String {
    val resolved = mutableListOf<String>()

    for (part in this) resolved += part.resolve()

    return resolved.joinToString(" · ")
}
