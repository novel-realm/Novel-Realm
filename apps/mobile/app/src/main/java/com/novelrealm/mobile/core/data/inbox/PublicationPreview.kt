package com.novelrealm.mobile.core.data.inbox

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.bookcard.displayChapterNumber
import com.novelrealm.mobile.core.ui.novel.chapterReference
import com.novelrealm.mobile.core.ui.novel.veiledChapterLine

internal val SocialNoticeResponse.standaloneReview: Boolean
    get() = noticeKind == NoticeKind.FOLLOWED_POST && postId == null && reviewId != null

internal val SocialNoticeResponse.publication: Boolean
    get() = noticeKind in publicationKinds

internal fun SocialNoticeResponse.publicationPreview(): UiText? = when {
    standaloneReview -> novelTitle?.takeIf(String::isNotBlank)?.let(UiText::Raw)
    postId == null || !publication -> null
    excerpt == null -> UiText.Resource(R.string.ui_preview_spoiler_hidden)
    else -> excerpt.takeIf(String::isNotBlank)?.let(UiText::Raw)
}

internal fun SocialNoticeResponse.chapterLabel(): UiText? {
    if (chapterRef == null && chapterNumber == null) return null

    val number = displayChapterNumber(chapterRef, chapterNumber)
    val title = chapterRef?.title.orEmpty()

    return if (title.isBlank() && excerpt.isNullOrBlank()) veiledChapterLine(number, short = true)
        else chapterReference(title, number)
}

private val publicationKinds = setOf(NoticeKind.FOLLOWED_POST, NoticeKind.FOLLOWED_REPLY, NoticeKind.POST_MENTION,
    NoticeKind.POST_REPLY, NoticeKind.POST_COMMENT_REPLY, NoticeKind.POST_COMMENT_MENTION,
    NoticeKind.POST_COMMENT_REACTION)
