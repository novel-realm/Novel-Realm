package com.novelrealm.mobile.core.ui.noticequeue

import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.error.toUiText

internal fun memberNotice(feedback: MemberFeedback) = NrNotice(feedback.id, feedback.error.toUiText())

internal fun memberErrors(errors: List<MemberFeedback>, handled: (String) -> Unit) =
    NrNoticeQueue(errors.map(::memberNotice)) { id, _ -> handled(id) }

internal fun memberNotice(id: String, message: UiText, reversible: Boolean) =
    NrNotice(id, message, UiText.Resource(R.string.common_undo).takeIf { reversible })

internal fun memberNotices(notices: List<NrNotice>, handled: (String, Boolean) -> Unit) =
    NrNoticeQueue(notices) { id, result -> handled(id, result == NrNoticeResult.Performed) }

/** The notices of [pending] removals, then [error] once; [resolve] hears how a removal's notice ended. */
internal fun removalNotices(pending: List<PendingCommit<*>>, error: UiText?, errorShown: () -> Unit,
    resolve: (String, Boolean) -> Unit): NrNoticeQueue {
    val removals = pending.notices()

    return NrNoticeQueue(removals + listOfNotNull(error?.let { NrNotice("error/$it", it) })) { id, result ->
        if (removals.any { it.id == id }) resolve(id, result == NrNoticeResult.Performed) else errorShown()
    }
}
