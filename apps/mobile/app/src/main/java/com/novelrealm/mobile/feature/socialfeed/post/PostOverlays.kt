package com.novelrealm.mobile.feature.socialfeed.post

import com.novelrealm.mobile.core.ui.report.toApiReason
import androidx.compose.runtime.Composable
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.designsystem.notice.NrNotice
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeQueue
import com.novelrealm.mobile.core.designsystem.notice.NrNoticeResult
import com.novelrealm.mobile.core.ui.noticequeue.notices
import com.novelrealm.mobile.feature.socialfeed.interaction.PostAction
import com.novelrealm.mobile.feature.socialfeed.interaction.PostModeration
import com.novelrealm.mobile.feature.socialfeed.interaction.PostUiState
import com.novelrealm.mobile.feature.socialfeed.menu.BlockDialog
import com.novelrealm.mobile.feature.socialfeed.menu.PostMenuEvents
import com.novelrealm.mobile.feature.socialfeed.menu.PostMenuSheet
import com.novelrealm.mobile.core.designsystem.report.NrReportSheet

/** What opens over a post's page: the post's sheet, the report's reasons, « Bloquer », or a reply's sheets. */
@Composable
internal fun PostOverlays(post: SocialPostResponse, page: PostUiState, hooks: PostHooks, send: (PostAction) -> Unit) {
    val local = hooks.local
    val close = { local.overlay = null }

    when (val overlay = local.overlay) {
        PostOverlay.Menu -> PostMenuSheet(post, postMenu(post, hooks, send), close)
        PostOverlay.Report -> NrReportSheet(close) { reason ->
            close()
            send(PostAction.Moderate(post, PostModeration.Report, reason.toApiReason()))
        }
        PostOverlay.Block -> BlockDialog(post, page.busy, { send(PostAction.Moderate(post, PostModeration.Block)) },
            close)
        is PostOverlay.Reply -> ReplyMenu(overlay.reply, close, ReplyMenuEvents(
            { send(PostAction.RemoveReply(overlay.reply)) }) { local.overlay = PostOverlay.ReplyReport(it) })
        is PostOverlay.ReplyReport -> NrReportSheet(close,
            com.novelrealm.mobile.R.string.feed_report_reply_title) { reason ->
            close()
            send(PostAction.ReportReply(post.id, overlay.reply, reason.toApiReason()))
        }
        null -> Unit
    }
}

/** The post's sheet on its page, with the same actions as in the Fil. */
private fun postMenu(post: SocialPostResponse, hooks: PostHooks, send: (PostAction) -> Unit): PostMenuEvents {
    val local = hooks.local

    return PostMenuEvents(
        delete = { send(PostAction.Withdraw(post)) },
        hide = { send(PostAction.Moderate(post, PostModeration.Hide)) },
        mute = { send(PostAction.Moderate(post, PostModeration.Mute)) },
        report = { local.overlay = PostOverlay.Report },
        block = { local.overlay = PostOverlay.Block },
        download = { hooks.sharing.save(post) },
    )
}

/** A pending deletion takes priority over an error so its undo remains accessible. */
internal fun postNotices(page: PostUiState, local: PostPageState,
    send: (PostAction) -> Unit): NrNoticeQueue? {
    val said = local.said ?: page.notice

    return when {
        page.deleting.isNotEmpty() -> NrNoticeQueue(page.deleting.notices()) { id, result ->
            send(PostAction.ResolveWithdrawal(id, result == NrNoticeResult.Performed))
        }

        page.removingReplies.isNotEmpty() -> NrNoticeQueue(page.removingReplies.notices()) { id, result ->
            send(PostAction.ReplyRemoval(id, result == NrNoticeResult.Performed))
        }

        said != null -> NrNoticeQueue(listOf(NrNotice("said-${said.hashCode()}", said))) { _, _ ->
            local.said = null
            send(PostAction.ClearNotice)
        }
        else -> null
    }
}
