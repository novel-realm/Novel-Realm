package com.novelrealm.mobile.app.navigation.messages

import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.mobile.app.navigation.inbox.ARRIVAL
import com.novelrealm.mobile.core.ui.backstack.EntryHandles
import com.novelrealm.mobile.core.ui.backstack.RouteStack
import com.novelrealm.mobile.core.ui.backstack.rememberRouteStack
import com.novelrealm.mobile.feature.messages.conversation.ConversationRoute
import com.novelrealm.mobile.feature.messages.mailbox.MailboxRoute
import com.novelrealm.mobile.testing.SCREENSHOT_SDK
import com.novelrealm.mobile.testing.ScreenshotApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [SCREENSHOT_SDK], application = ScreenshotApplication::class)
class MessageDestinationsTest {
    @get:Rule val compose = createComposeRule()

    private val peer = DirectMemberResponse(avatarUrl = "/avatar.jpg", id = 2, pseudo = "Margaux")
    private lateinit var stack: RouteStack

    @Test
    fun theInboxConversationKeepsItsEntryAndConsumedArrivalAfterProcessDeath() {
        val restoration = StateRestorationTester(compose)

        restoration.setContent { stack = rememberRouteStack(MailboxRoute()) }
        compose.runOnIdle {
            stack.openFromMailbox(8, peer)
            stack.handleOf(1)[ARRIVAL] = null
        }

        val original = stack
        val key = original.places.last().contentKey
        restoration.emulateSavedInstanceStateRestore()

        compose.runOnIdle {
            assertNotSame(original, stack)
            assertEquals(key, stack.places.last().contentKey)
            assertTrue(stack.handleOf(1).contains(ARRIVAL))
            assertEquals(peer, stack.handleOf(1).inboxMember())
        }
    }

    @Test
    fun openingTheSameConversationAfterAShareKeepsTheInboxEntry() {
        val routes = RouteStack(mutableListOf(MailboxRoute()), EntryHandles())
        routes.openFromMailbox(8, peer)

        val opened = routes.top

        routes.pushSingleTop(ConversationRoute(conversationId = 8))

        assertSame(opened, routes.top)
    }

    @Test
    fun openingTheSameConversationByIdDoesNotStackItTwice() {
        val routes = RouteStack(mutableListOf(MailboxRoute()), EntryHandles())
        routes.openFromMailbox(8, peer)
        routes.pushOnce(ConversationRoute(conversationId = 8))

        assertEquals(listOf(MailboxRoute(), ConversationRoute(conversationId = 8)), routes.routes)
    }
}
