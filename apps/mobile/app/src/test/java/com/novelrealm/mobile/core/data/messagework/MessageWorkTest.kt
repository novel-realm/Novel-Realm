package com.novelrealm.mobile.core.data.messagework

import com.novelrealm.mobile.core.data.messageoutbox.AUTHOR
import com.novelrealm.mobile.core.data.messageoutbox.FakeMessageServer
import com.novelrealm.mobile.core.data.messageoutbox.MessageOutboxRepository
import com.novelrealm.mobile.core.data.messageoutbox.deliverAll
import com.novelrealm.mobile.core.data.messageoutbox.outboxFixture
import com.novelrealm.mobile.core.data.messageoutbox.stored
import com.novelrealm.mobile.core.data.messageoutbox.write
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHAT = 8L

@OptIn(ExperimentalCoroutinesApi::class)
class MessageWorkTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = FakeMessageServer()

    @Test
    fun aMessageAsksThePhoneToSendItUnderItsAccountUntilTheServerHasIt() = runTest {
        val app = fixture()
        app.outbox().write("Hors ligne")
        assertEquals(listOf("renew $AUTHOR", "ensure $AUTHOR"), app.work.asked)

        app.work.asked.clear()
        app.outbox()
        assertEquals(listOf("ensure $AUTHOR"), app.work.asked)

        app.work.asked.clear()
        app.account = null
        app.outbox()
        assertEquals(emptyList<String>(), app.work.asked)
    }

    @Test
    fun theWorkOfThePhoneComesBackWhileAMessageWaitsAndSendsItOnce() = runTest {
        val app = fixture()
        app.outbox().write("Hors ligne")

        val closed = app.outbox()
        assertFalse(closed.deliverAll(AUTHOR))

        server.received.clear()
        server.open()
        assertTrue(closed.deliverAll(AUTHOR))
        assertTrue(closed.deliverAll(AUTHOR))

        assertEquals(listOf("Hors ligne"), server.texts)
    }

    @Test
    fun theWorkOfThePhoneWaitsForTheAnswersToTheMessagesAlreadyLeaving() = runTest {
        val outbox = fixture().outbox()
        val gate = CompletableDeferred<Unit>()
        server.answer = { gate.await(); it.stored(1) }
        outbox.write("Lent")

        val work = async { outbox.deliverAll(AUTHOR) }
        runCurrent()
        assertFalse(work.isCompleted)

        gate.complete(Unit)
        assertTrue(work.await())
        assertEquals(1, server.received.size)
    }

    @Test
    fun theWorkOfAnAccountSendsNothingOnceAnotherIsSignedIn() = runTest {
        val app = fixture()
        val outbox = app.outbox()
        outbox.write("De A")

        app.account = 2
        outbox.onSessionEnded()
        server.open()
        server.received.clear()

        assertTrue(outbox.deliverAll(AUTHOR))
        assertTrue(server.received.isEmpty())

        app.account = AUTHOR
        assertTrue(outbox.deliverAll(AUTHOR))
        assertEquals(listOf("De A"), server.texts)
    }

    private fun TestScope.fixture() = outboxFixture(folder.root, server)

    private fun MessageOutboxRepository.write(text: String) = write(text, CHAT)
}
