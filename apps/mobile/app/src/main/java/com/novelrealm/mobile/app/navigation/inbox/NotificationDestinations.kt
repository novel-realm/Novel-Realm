package com.novelrealm.mobile.app.navigation.inbox

import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.core.data.inbox.notificationDestination
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import com.novelrealm.mobile.app.notify.display.PushTarget
import com.novelrealm.mobile.app.notify.display.noticeTarget
import com.novelrealm.mobile.core.data.account.MemberListTab
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.feature.inbox.overview.InboxNavigation
import com.novelrealm.mobile.feature.inbox.overview.InboxRoute
import com.novelrealm.mobile.feature.inbox.overview.InboxScreen
import com.novelrealm.mobile.feature.member.lists.MemberListsRoute
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.novel.overview.NovelRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute

internal fun EntryProviderScope<NavKey>.inboxDestinations(stack: RouteStack, open: (PushTarget) -> Unit) {
    screen<InboxRoute>(stack) { nav ->
        InboxScreen(InboxNavigation(
            onBack = nav.back,
            onOpenMember = { nav.navigate(PublicProfileRoute(it)) },
            onOpen = { tap ->
                val key = tap.notice.id
                open(noticeTarget(key, null, tap.ids))
            },
        ))
    }
}

/** Both inbox taps and FCM taps arrive with a fresh server row, including its current locators. */
internal fun destinationOf(target: PushTarget): Any? {
    val conversation = target.conversationId
    val novel = target.novelId

    return when {
        conversation != null -> ConversationRoute(conversationId = conversation)
        target.local && novel != null -> target.chapterId?.let(::ReaderRoute) ?: NovelRoute(novel, fromSource = false)
        target.notificationId == 0L -> InboxRoute
        else -> target.notice?.let { noticeRoute(target, it) }
    }
}

private fun noticeRoute(target: PushTarget, notice: com.novelrealm.client.model.SocialNoticeResponse): Any? {
    val viewer = target.recipientId
    val actor = notice.actorId?.takeUnless { notice.actorDeleted }

    return when (notice.kind) {
        "NEW_FOLLOWER" -> if (target.grouped.size > 1 && viewer != null) {
            MemberListsRoute(viewer, tab = MemberListTab.Followers, owner = true, fresh = target.grouped.size)
        } else actor?.let { PublicProfileRoute(it) }
        "FOLLOW_REQUEST_ACCEPTED" -> actor?.let { PublicProfileRoute(it) }
        "FOLLOW_REQUEST" -> viewer?.let { MemberListsRoute(it, tab = MemberListTab.Received, owner = true) }
        "POST_LIKE", "POST_REPLY" -> notice.postId?.let { PostRoute(it) }
        "DM_REACTION", "DM_ACCEPTED" -> notice.conversationId?.let { ConversationRoute(conversationId = it) }
        else -> notificationDestination(notice)
    }
}
