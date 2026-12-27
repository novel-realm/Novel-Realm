package com.novelrealm.mobile.feature.inbox.alerts

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.inbox.chapterLabel
import com.novelrealm.mobile.core.data.inbox.publicationPreview
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.designsystem.text.UiText

/** What a row shows under its headline: the text acted on, the spoiler line in its place, or nothing. */
internal sealed interface NoticePreview {
    data class Text(val text: UiText) : NoticePreview
    data object Masked : NoticePreview
    data object None : NoticePreview
}

internal fun SocialNoticeResponse.preview(): NoticePreview = when {
    !noticeKind.onComment -> publicationPreview()?.let(NoticePreview::Text) ?: NoticePreview.None
    excerpt.isNullOrBlank() -> if (chapterId != null) NoticePreview.Masked else NoticePreview.None
    else -> NoticePreview.Text(UiText.Raw(excerpt))
}

/** Independent place and time parts; the short chapter label is localized at composition. */
internal fun SocialNoticeResponse.metaLine(time: String): List<UiText> = buildList {
    if (noticeKind.onComment) {
        novelTitle?.takeIf(String::isNotBlank)?.let { add(UiText.Raw(it)) }
        chapterLabel()?.let(::add)
    }

    time.takeIf(String::isNotBlank)?.let { add(UiText.Raw(it)) }
}
