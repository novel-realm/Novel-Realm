package com.novelrealm.mobile.feature.socialfeed.hidden

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText

/**
 * A post that could not come back: why, and whether another try may bring it. [attempt] tells the failures of a post
 * apart: a snackbar whose id already ended would not show again.
 */
internal data class FailedReturn(val post: SocialPostResponse, val attempt: Int, val reason: UiText,
    val retriable: Boolean) {
    val noticeId: String get() = "return-${post.id}-$attempt"
}

internal data class HiddenPostsUiState(
    val hidden: List<SocialPostResponse> = emptyList(),
    val failed: List<FailedReturn> = emptyList(),
) {
    val notices: List<NrNotice> get() = failed.map { failure ->
        NrNotice(failure.noticeId, failure.reason,
            UiText.Resource(R.string.common_retry).takeIf { failure.retriable })
    } + hidden.map { post ->
        NrNotice("$HIDDEN${post.id}", UiText.Resource(R.string.feed_post_hidden_message),
            UiText.Resource(R.string.common_undo))
    }

    fun postOf(id: String): SocialPostResponse? = hidden.firstOrNull { "$HIDDEN${it.id}" == id }
        ?: failed.firstOrNull { it.noticeId == id }?.post

    private companion object {
        const val HIDDEN = "hidden-"
    }
}

internal sealed interface HiddenPostsAction {
    data class NoticeEnded(val id: String, val result: NrNoticeResult) : HiddenPostsAction
}
