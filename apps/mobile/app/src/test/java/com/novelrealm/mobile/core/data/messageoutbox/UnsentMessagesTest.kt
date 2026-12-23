package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.mobile.core.network.ApiResult
import java.net.HttpURLConnection.HTTP_CONFLICT
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHAT = 8L

@OptIn(ExperimentalCoroutinesApi::class)
class UnsentMessagesTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = FakeMessageServer()

    @Test
    fun aMessageTakenOutComesBackInItsPlace() = runTest {
        val outbox = fixture().outbox()
        outbox.write("Un")

        val taken = checkNotNull(outbox.takeOut(CHAT, outbox.unsent.value.of(CHAT).pending.single().key))
        outbox.write("Deux")
        server.received.clear()
        server.open()
        outbox.putBack(taken)

        assertEquals(listOf("Un", "Deux"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aMessageIsTakenOutAloneUnlessItIsLeaving() = runTest {
        val outbox = fixture().outbox()
        outbox.write("Un")
        outbox.write("Deux")

        val first = outbox.unsent.value.of(CHAT).pending.first()
        val taken = outbox.takeOut(CHAT, first.key)
        val gate = CompletableDeferred<Unit>()
        server.received.clear()
        server.answer = { gate.await(); it.stored(1) }
        outbox.online()

        val leaving = outbox.unsent.value.of(CHAT).pending.single()
        assertEquals(first, taken?.message)
        assertNull(outbox.takeOut(CHAT, leaving.key))

        gate.complete(Unit)
        assertEquals(listOf("Deux"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aMessageLeavingAsItsConversationGoesArrivesOnceAndTheNextOnesStay() = runTest {
        val app = fixture()
        val outbox = app.outbox()
        val gate = CompletableDeferred<Unit>()
        server.answer = { gate.await(); it.stored(1) }
        outbox.write("Parti")
        outbox.write("Retenu")

        outbox.change(CHAT) { it.copy(removing = true) }
        gate.complete(Unit)
        outbox.online()

        assertEquals(listOf("Parti"), server.texts)
        assertEquals(listOf("Retenu"), app.outbox().unsent.value.of(CHAT).pending.map { it.draft.text })
    }

    @Test
    fun wordsHeldBehindARequestFollowTheDraftUnlessTheFieldHoldsAnEdit() {
        val message = PendingMessage.from(MessageDraft("Encore un mot"))
        val held = SendOutcome.Refused(CHAT, ApiResult.Error(HTTP_CONFLICT, "", reason = "REQUEST_NOT_ACCEPTED"))
        val writing = UnsentMessages(MessageDraft("Bonjour"), pending = listOf(message))
        val editing = writing.copy(draft = MessageDraft("Bonjour", editingId = 1))

        assertEquals(UnsentMessages(MessageDraft("Bonjour\nEncore un mot")), writing.settled(message.key, held))
        assertEquals(editing.draft to true,
            editing.settled(message.key, held).let { it.draft to it.pending.single().failed })
    }

    @Test
    fun whatWasTakenOutNeverComesBackUnderAnotherAccount() = runTest {
        val app = fixture()
        val outbox = app.outbox()
        outbox.write("De A")

        val taken = checkNotNull(outbox.takeOut(CHAT, outbox.unsent.value.of(CHAT).pending.single().key))
        app.account = 2
        outbox.onSessionEnded()
        server.open()
        server.received.clear()
        outbox.putBack(taken)

        assertTrue(outbox.unsent.value.isEmpty())
        assertTrue(server.received.isEmpty())
    }

    private fun TestScope.fixture() = outboxFixture(folder.root, server)

    private fun MessageOutboxRepository.write(text: String) = write(text, CHAT)
}
