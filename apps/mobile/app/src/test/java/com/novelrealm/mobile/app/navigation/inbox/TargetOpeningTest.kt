package com.novelrealm.mobile.app.navigation.inbox

import androidx.navigation3.runtime.NavKey
import com.novelrealm.mobile.app.shell.SHELL_PLACE
import com.novelrealm.mobile.app.shell.ShellPlace
import com.novelrealm.mobile.app.shell.ShellRoute
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.feature.download.queue.DownloadQueueRoute
import com.novelrealm.mobile.feature.inbox.overview.InboxRoute
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRoute
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.reader.chapter.ReaderRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute
import org.junit.Assert.assertEquals
import org.junit.Test

class TargetOpeningTest {
    private fun opened(shown: NavKey, target: NavKey): List<NavKey> {
        val stack = RouteStack(mutableListOf(ShellRoute, shown), EntryHandles())
        stack.openFromNotification(target)

        return stack.routes.drop(1)
    }

    @Test
    fun aPageAlreadyShownIsNotStackedEvenWhenAnotherRouteOpenedIt() {
        val same = listOf(
            ConversationRoute(conversationId = 5) to ConversationRoute(5, memberId = 14),
            ConversationRoute(memberId = 14) to ConversationRoute(5, memberId = 14),
            PublicProfileRoute(14, fromConversation = true) to PublicProfileRoute(14),
            InboxRoute to InboxRoute,
            MailboxRoute() to MailboxRoute(),
            DownloadQueueRoute to DownloadQueueRoute,
        )

        assertEquals(same.map { listOf(it.first) }, same.map { opened(it.first, it.second) })
    }

    @Test
    fun anotherPageOpensOverTheOneShown() {
        val others = listOf(
            ConversationRoute(conversationId = 5) to ConversationRoute(6, memberId = 15),
            PostRoute(7) to PostRoute(8),
            PublicProfileRoute(14, preview = true) to PublicProfileRoute(14),
            ReaderRoute(10) to ReaderRoute(10),
        )

        assertEquals(others.map { listOf(it.first, it.second) }, others.map { opened(it.first, it.second) })
    }

    @Test
    fun aPostOrAProfileAlreadyShownIsAskedToReadItselfAgain() {
        val shown = listOf(
            PostRoute(7, revealed = true) to PostRoute(7),
            PublicProfileRoute(14, fromConversation = true) to PublicProfileRoute(14),
        )

        val asked = shown.map { (page, target) ->
            val stack = RouteStack(mutableListOf(ShellRoute, page), EntryHandles())
            stack.openFromNotification(target)

            stack.handleOf(1).get<Boolean>(READ_AGAIN)
        }

        assertEquals(listOf(true, true), asked)
    }

    @Test
    fun aPageAlreadyShownIsAskedForTheItemOfTheNotification() {
        val shown = listOf(
            PostRoute(7) to PostRoute(7, replyId = 15),
            ConversationRoute(memberId = 14) to ConversationRoute(5, memberId = 14, messageId = 130),
            PostRoute(7, replyId = 15) to PostRoute(7),
        )

        val asked = shown.map { (page, target) ->
            val stack = RouteStack(mutableListOf(ShellRoute, page), EntryHandles())
            stack.openFromNotification(target)

            stack.handleOf(1).get<Long>(ARRIVAL)
        }

        assertEquals(listOf(15L, 130L, null), asked)
    }

    @Test
    fun aListOfATabShowsOnceTheScreensOverTheShellAreClosed() {
        val stack = RouteStack(mutableListOf(ShellRoute, PostRoute(7), ReaderRoute(10)), EntryHandles())

        stack.showInShell(ShellPlace.NewChapters)

        assertEquals(listOf<NavKey>(ShellRoute), stack.routes)
        assertEquals(ShellPlace.NewChapters.name, stack.handleOf(0).get<String>(SHELL_PLACE))
    }
}
