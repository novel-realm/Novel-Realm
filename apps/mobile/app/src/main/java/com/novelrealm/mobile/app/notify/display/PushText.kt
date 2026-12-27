package com.novelrealm.mobile.app.notify.display

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.inbox.noticeHeadline
import com.novelrealm.mobile.core.data.inbox.chapterLabel
import com.novelrealm.mobile.core.data.inbox.publicationPreview
import com.novelrealm.mobile.core.designsystem.text.UiText

data class PushText(val title: UiText, val body: UiText?)

internal fun pushTextOf(message: PushMessage): PushText {
    val row = message.notice
    val actor = if (row.actorDeleted) UiText.Resource(R.string.common_deleted_account_label)
        else row.actorPseudo?.takeIf(String::isNotBlank)?.let(UiText::Raw)
    val title = row.noticeHeadline(listOfNotNull(actor), row.eventCount)

    return PushText(title.text, row.publicationPreview() ?: placeOf(row))
}

/** Keeps the novel title as content while localizing the chapter label. */
private fun placeOf(message: SocialNoticeResponse): UiText? {
    val title = message.novelTitle?.let(UiText::Raw)
    val chapter = message.chapterLabel()

    return when {
        title != null && chapter != null -> UiText.Resource(R.string.notification_place_message, listOf(title, chapter))
        title != null -> title
        else -> chapter
    }
}
