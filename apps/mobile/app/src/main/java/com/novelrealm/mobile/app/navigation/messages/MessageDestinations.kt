package com.novelrealm.mobile.app.navigation.messages

import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.SavedStateHandle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.savedstate.SavedState
import androidx.savedstate.serialization.decodeFromSavedState
import androidx.savedstate.serialization.encodeToSavedState
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.app.navigation.book.openBook
import com.novelrealm.mobile.app.navigation.inbox.rememberArrival
import com.novelrealm.mobile.app.notify.delivery.PushComponentsOwner
import com.novelrealm.mobile.app.reaction.ReactionPalettePanel
import com.novelrealm.mobile.core.data.communitybook.CommunityBook
import com.novelrealm.mobile.core.ui.attachment.drawer.AttachmentPanel
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.navigation.screen
import com.novelrealm.mobile.feature.card.CardRoute
import com.novelrealm.mobile.feature.messages.compose.NewMessageNavigation
import com.novelrealm.mobile.feature.messages.compose.NewMessageRoute
import com.novelrealm.mobile.feature.messages.compose.NewMessageScreen
import com.novelrealm.mobile.feature.messages.conversation.ConversationNavigation
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.messages.conversation.ConversationScreen
import com.novelrealm.mobile.feature.messages.mailbox.MailboxNavigation
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRoute
import com.novelrealm.mobile.feature.messages.mailbox.MailboxScreen
import com.novelrealm.mobile.feature.messages.settings.MessageSettingsNavigation
import com.novelrealm.mobile.feature.messages.settings.MessageSettingsRoute
import com.novelrealm.mobile.feature.messages.settings.MessageSettingsScreen
import com.novelrealm.mobile.feature.profile.visit.PublicProfileRoute
import com.novelrealm.mobile.feature.socialfeed.post.PostRoute

private const val INBOX_MEMBER = "inboxMember"

/** The entry keeps the inbox preview so opening the same conversation by id reuses its route. */
internal fun RouteStack.openFromMailbox(id: Long, member: DirectMemberResponse) {
    val route = ConversationRoute(conversationId = id)
    pushOnce(route)

    if (top == route) handleOf(routes.lastIndex)[INBOX_MEMBER] = encodeToSavedState(member)
}

internal fun SavedStateHandle.inboxMember(): DirectMemberResponse? =
    get<SavedState>(INBOX_MEMBER)?.let { decodeFromSavedState<DirectMemberResponse>(it) }

/** The messages, whose shared books open through [books], resolved on the phone's database. */
internal fun EntryProviderScope<NavKey>.messageDestinations(stack: RouteStack, books: (CommunityBook) -> Unit,
    attachments: AttachmentPanel) {
    screen<MailboxRoute>(stack) { nav ->
        MailboxScreen(MailboxNavigation(nav.back, { chat ->
            nav.move { openFromMailbox(chat.id, chat.member) }
        },
            { nav.navigate(NewMessageRoute) }, { nav.navigate(MessageSettingsRoute) },
            { id -> nav.navigate(PublicProfileRoute(id)) }), nav.route<MailboxRoute>().folder)
    }

    screen<NewMessageRoute>(stack) { nav ->
        NewMessageScreen(NewMessageNavigation(nav.back, { conversation, member ->
            nav.move {
                popTo(NewMessageRoute::class, inclusive = true)
                push(ConversationRoute(conversation, member))
            }
        }))
    }

    screen<MessageSettingsRoute>(stack) { nav -> MessageSettingsScreen(MessageSettingsNavigation(nav.back)) }
    screen<ConversationRoute>(stack) { nav ->
        val route = nav.route<ConversationRoute>()
        val preview = remember(nav) { nav.handle.inboxMember() }
        val alerts = (LocalContext.current.applicationContext as? PushComponentsOwner)?.pushComponents
        ReactionPalettePanel { palette ->
            ConversationScreen(ConversationNavigation(nav.back, { id ->
                nav.navigate(PublicProfileRoute(id, fromConversation = true))
            },
                { novel -> nav.openBook(novel, books) }, { card -> nav.navigate(CardRoute.of(listOf(card))) },
                { id -> alerts?.enterConversation(id) },
                messageCards { nav.navigate(it) },
                palette = palette,
                onSettings = { nav.navigate(MessageSettingsRoute) },
                attachments = attachments,
                onPost = { post, revealed -> nav.navigate(PostRoute(post, revealed)) },
                onLeave = { id -> alerts?.leaveConversation(id) },
                onRequestViewed = { id, message -> alerts?.viewedRequest(id, message) },
                message = nav.rememberArrival(route.messageId), preview = preview))
        }
    }
}
