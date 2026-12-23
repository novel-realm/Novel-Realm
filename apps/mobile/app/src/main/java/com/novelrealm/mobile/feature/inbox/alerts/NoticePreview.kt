package com.novelrealm.mobile.feature.inbox.alerts

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.novel.unnumberedChapterLine

/** What a row shows under its headline: the text acted on, the spoiler line in its place, or nothing. */
internal sealed interface NoticePreview {
    data class Text(val text: UiText) : NoticePreview
    data object Masked : NoticePreview
    data object None : NoticePreview
}

/** Only a comment is ever hidden as a spoiler: the reply under a post reaches the member who wrote the post. */
internal fun SocialNoticeResponse.preview(): NoticePreview = when {
    !noticeKind.onComment && noticeKind != NoticeKind.POST_REPLY -> NoticePreview.None
    excerpt.isNullOrBlank() -> if (chapterId != null) NoticePreview.Masked else NoticePreview.None
    else -> NoticePreview.Text(UiText.Raw(excerpt))
}

/** Independent place and time parts; the short chapter label is localized at composition. */
internal fun SocialNoticeResponse.metaLine(time: String): List<UiText> = buildList {
    if (noticeKind.onComment) {
        novelTitle?.takeIf(String::isNotBlank)?.let { add(UiText.Raw(it)) }

        val unnumbered = unnumberedChapterLine(chapterRef, veiled = preview() == NoticePreview.Masked)

        (unnumbered ?: chapterNumber?.let { UiText.Resource(R.string.inbox_notice_chapter_short, listOf(it)) })
            ?.let(::add)
    }

    time.takeIf(String::isNotBlank)?.let { add(UiText.Raw(it)) }
}
