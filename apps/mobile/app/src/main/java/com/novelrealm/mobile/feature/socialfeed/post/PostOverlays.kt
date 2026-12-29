package com.novelrealm.mobile.feature.socialfeed.post

import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetPresence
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
import com.novelrealm.mobile.core.ui.block.BlockMemberDialog
import com.novelrealm.mobile.core.ui.block.BlockPrompt
import com.novelrealm.mobile.feature.socialfeed.menu.PostMenuEvents
import com.novelrealm.mobile.feature.socialfeed.menu.PostMenuSheet
import com.novelrealm.mobile.core.designsystem.report.NrReportSheet

/** What opens over a post's page: the post's sheet, the report's reasons, or « Bloquer ». */
@Composable
internal fun PostOverlays(post: SocialPostResponse, page: PostUiState, hooks: PostHooks, send: (PostAction) -> Unit) {
    val local = hooks.local
    val close = { local.overlay = null }

    NrSheetPresence(PostOverlay.Menu.takeIf { it == local.overlay }, close) { _, exit ->
        PostMenuSheet(post, page.veil, postMenu(post, hooks, send), exit)
    }

    when (local.overlay) {
        PostOverlay.Report -> NrReportSheet(close) { reason ->
            close()
            send(PostAction.Moderate(post, PostModeration.Report, reason.toApiReason()))
        }
        PostOverlay.Block -> {
            val refused = (page.failed as? PostAction.Moderate)?.command == PostModeration.Block
            val prompt = BlockPrompt(post.author.id, post.author.pseudo, page.busy, page.error.takeIf { refused })

            BlockMemberDialog(prompt, { send(PostAction.Moderate(post, PostModeration.Block)) }) {
                close()

                if (refused) send(PostAction.ClearError)
            }
        }
        PostOverlay.Menu, null -> Unit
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
        pin = { send(PostAction.Moderate(post, PostModeration.Pin)) },
        edit = { hooks.links.navigation.editPost(post) },
        download = { hooks.links.sharing.save(post) },
    )
}

/** A pending deletion takes priority over an error so its undo remains accessible. */
internal fun postNotices(page: PostUiState, local: PostPageState,
    send: (PostAction) -> Unit): NrNoticeQueue? {
    val said = local.said ?: page.notice
    val withdrawals = page.deleting.notices()

    return when {
        withdrawals.isNotEmpty() -> NrNoticeQueue(withdrawals) { id, result ->
            send(PostAction.ResolveWithdrawal(id, result == NrNoticeResult.Performed))
        }

        said != null -> NrNoticeQueue(listOf(NrNotice("said-${said.hashCode()}", said))) { _, _ ->
            local.said = null
            send(PostAction.ClearNotice)
        }
        else -> null
    }
}
