package com.novelrealm.mobile.app.navigation.inbox

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.app.shell.ShellPlace
import com.novelrealm.mobile.core.data.account.MemberListTab
import com.novelrealm.mobile.core.data.inbox.NoticeKind
import com.novelrealm.mobile.core.data.inbox.noticeKind
import com.novelrealm.mobile.core.data.inbox.notificationDestination
import com.novelrealm.mobile.core.data.inbox.standaloneReview
import com.novelrealm.mobile.core.data.shade.AlertPlace
import com.novelrealm.mobile.core.data.shade.PushTarget
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.feature.download.queue.DownloadQueueRoute
import com.novelrealm.mobile.feature.inbox.overview.InboxNavigation
import com.novelrealm.mobile.feature.inbox.overview.InboxRoute
import com.novelrealm.mobile.feature.inbox.overview.InboxScreen
import com.novelrealm.mobile.feature.member.lists.MemberListsRoute
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.review.overview.ReviewsRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute

internal fun EntryProviderScope<NavKey>.inboxDestinations(stack: RouteStack, open: (PushTarget) -> Unit) {
    screen<InboxRoute>(stack) { nav ->
        InboxScreen(InboxNavigation(
            onBack = nav.back,
            onOpenMember = { nav.navigate(PublicProfileRoute(it)) },
            onOpen = { tap ->
                open(PushTarget.notice(tap.notice.id, null, tap.ids, notificationDestination(tap.notice)))
            },
        ))
    }
}

/**
 * Where [target] leads: a chapter to find on the phone, a list of the shell, or a route. A tap of the inbox
 * and one of the shade both arrive with a fresh row of the server, including its current locators, or with the chapter
 * their row named when no network could bring one.
 */
internal fun destinationOf(target: PushTarget): Any? {
    val conversation = target.conversationId
    val novel = target.novelId

    return when {
        conversation != null -> conversationRoute(conversation, target.peerId)
        target.profile != null && novel != null ->
            target.chapterId?.let(::ReaderRoute) ?: NovelRoute(novel, fromSource = false)
        target.place != null -> placeRoute(target.place)
        else -> target.notice?.let { noticeRoute(target, it) } ?: target.chapter
    }
}

private fun placeRoute(place: AlertPlace): Any = when (place) {
    AlertPlace.Bell -> InboxRoute
    AlertPlace.Messages -> MailboxRoute()
    AlertPlace.NewChapters -> ShellPlace.NewChapters
    AlertPlace.DownloadQueue -> DownloadQueueRoute
    AlertPlace.Extensions -> ShellPlace.Extensions
}

/** Names the [member] too: the conversation may already be open from their profile, which knows them alone. */
private fun conversationRoute(id: Long, member: Long?, message: Long? = null) =
    ConversationRoute(id, member ?: 0, message)

private fun noticeRoute(target: PushTarget, notice: SocialNoticeResponse): Any? {
    val viewer = target.recipientId
    val actor = notice.actorId?.takeUnless { notice.actorDeleted }

    return when (notice.noticeKind) {
        NoticeKind.NEW_FOLLOWER -> if (target.grouped.size > 1 && viewer != null) {
            MemberListsRoute(viewer, tab = MemberListTab.Followers, owner = true, fresh = target.grouped.size)
        } else actor?.let { PublicProfileRoute(it) }
        NoticeKind.FOLLOW_REQUEST_ACCEPTED -> actor?.let { PublicProfileRoute(it) }
        NoticeKind.FOLLOW_REQUEST ->
            viewer?.let { MemberListsRoute(it, tab = MemberListTab.Received, owner = true) }
        NoticeKind.FOLLOWED_POST, NoticeKind.POST_LIKE, NoticeKind.POST_REPLY, NoticeKind.POST_MENTION,
        NoticeKind.FOLLOWED_REPLY, NoticeKind.POST_COMMENT_REPLY, NoticeKind.POST_COMMENT_MENTION,
        NoticeKind.POST_COMMENT_REACTION -> notice.publicationRoute()
        NoticeKind.DM_REACTION, NoticeKind.DM_ACCEPTED ->
            notice.conversationId?.let { conversationRoute(it, actor, notice.messageId) }
        NoticeKind.MENTION, NoticeKind.REACTION, NoticeKind.COMMENT_REPLY, NoticeKind.DM_REQUEST,
        NoticeKind.DIRECT_MESSAGE, NoticeKind.UNKNOWN ->
            notice.publicationRoute() ?: notificationDestination(notice)
    }
}

private fun SocialNoticeResponse.publicationRoute(): NavKey? = if (standaloneReview) {
    novelId?.let { ReviewsRoute(it, reviewId, novelRef?.title ?: novelTitle, novelRef?.cover) }
} else {
    postId?.let { PostRoute(it, replyId = replyId) }
}
