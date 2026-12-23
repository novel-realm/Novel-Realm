package com.novelrealm.mobile.app.notify.display

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.inbox.noticeHeadline
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.novel.unnumberedChapterLine

data class PushText(val title: UiText, val body: UiText?)

internal fun pushTextOf(message: PushMessage): PushText {
    val row = message.notice
    val actor = row.actorPseudo?.takeIf(String::isNotBlank)?.let(UiText::Raw)
    val title = noticeHeadline(row.noticeKind, listOfNotNull(actor), row.eventCount)

    return PushText(title.text, placeOf(row))
}

/** Keeps the novel title as content while localizing the chapter label. */
private fun placeOf(message: SocialNoticeResponse): UiText? {
    val title = message.novelTitle?.let(UiText::Raw)
    val unnumbered = unnumberedChapterLine(message.chapterRef, veiled = message.excerpt.isNullOrBlank())
    val chapter = unnumbered ?: message.chapterNumber?.let {
        UiText.Resource(R.string.notification_chapter_number_short, listOf(UiText.Raw(it.toString())))
    }

    return when {
        title != null && chapter != null -> UiText.Resource(R.string.notification_place_message, listOf(title, chapter))
        title != null -> title
        else -> chapter
    }
}
