package com.novelrealm.mobile.app.notify.display

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.inbox.chapterLabel
import com.novelrealm.mobile.core.data.inbox.headlineOf
import com.novelrealm.mobile.core.data.inbox.publicationPreview
import com.novelrealm.mobile.core.designsystem.text.UiText

data class PushText(val title: UiText, val body: UiText?)

internal fun pushTextOf(message: PushMessage): PushText {
    val notice = message.notice

    return PushText(headlineOf(listOf(notice)).text, notice.publicationPreview() ?: placeOf(notice))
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
