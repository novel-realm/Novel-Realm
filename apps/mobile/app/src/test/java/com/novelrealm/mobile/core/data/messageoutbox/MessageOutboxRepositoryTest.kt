package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.data.anchor.refusal
import java.io.IOException
import java.net.HttpURLConnection.HTTP_BAD_REQUEST
import java.net.HttpURLConnection.HTTP_UNAVAILABLE
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response

private const val CHAT = 8L
private const val OTHER_CHAT = 9L
private const val FIRST_RESEND_MILLIS = 5_001L
private const val TOO_MANY_REQUESTS = 429

/** Past the resends after 5, 15, 35, 75 and 155 seconds, and long before the next, at 315 seconds. */
private const val HELD_BACK_MILLIS = 200_000L

@OptIn(ExperimentalCoroutinesApi::class)
class MessageOutboxRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = FakeMessageServer()

    @Test
    fun aWaitingMessageAndADraftOutliveTheAppAndTheMessageLeavesAtTheNextOpeningUnderItsKey() = runTest {
        val app = fixture()
        val outbox = app.outbox()
        outbox.write("Premier")
        outbox.write("Second")
        outbox.change(CHAT) { it.copy(draft = MessageDraft("Un brouillon")) }

        val restarted = app.outbox()
        val restored = restarted.unsent.value.of(CHAT)
        server.received.clear()
        server.open()
        restarted.online()

        assertEquals(listOf(true, true), restored.pending.map { it.waiting })
        assertEquals("Un brouillon", restored.draft.text)
        assertEquals(restored.pending.map { it.clientId }, server.received.map { it.clientId })
        assertEquals(UnsentMessages(draft = MessageDraft("Un brouillon")), restarted.unsent.value.of(CHAT))
        assertEquals(emptyList<PendingMessage>(), app.outbox().unsent.value.of(CHAT).pending)
    }

    @Test
    fun aMessageWrittenAfterOneThatWaitsNeverOvertakesIt() = runTest {
        val outbox = fixture().outbox()
        server.answer = { throw refusal(HTTP_UNAVAILABLE, "") }
        outbox.write("Je lis Roman Beta")

        server.open()
        server.received.clear()
        outbox.write("Et toi ?")

        assertEquals(listOf("Je lis Roman Beta", "Et toi ?"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aMessageWaitingInOneConversationHoldsBackNoOther() = runTest {
        val outbox = fixture().outbox()
        val gate = CompletableDeferred<Unit>()
        server.answer = { request ->
            if (request.text == "Lent") gate.await()
            request.stored(1)
        }

        outbox.write("Lent")
        outbox.write("Rapide", OTHER_CHAT)

        assertEquals(listOf("Lent", "Rapide"), server.texts)
        assertEquals(setOf(CHAT), outbox.unsent.value.keys)
        gate.complete(Unit)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aServerFailingForNowLeavesTheMessagesWaitingAndTheyGoAgainOnTheirOwnInOrder() = runTest {
        val outbox = fixture().outbox()
        server.answer = { throw refusal(HTTP_UNAVAILABLE, "") }
        outbox.write("Un")
        outbox.write("Deux")

        val waiting = outbox.unsent.value.of(CHAT).pending
        server.received.clear()
        server.answer = { throw SerializationException("older contract") }
        advanceTimeBy(FIRST_RESEND_MILLIS)
        runCurrent()

        assertTrue(waiting.all { it.waiting })
        assertEquals(waiting.map { it.clientId }, server.received.map { it.clientId })
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aServerThatAsksToWaitHearsNothingBeforeThat() = runTest {
        val outbox = fixture().outbox()
        server.answer = { throw tooMany(seconds = 60) }
        outbox.write("Un")
        server.received.clear()
        server.open()

        advanceTimeBy(FIRST_RESEND_MILLIS * 3)
        outbox.online()
        runCurrent()
        assertEquals(emptyList<String>(), server.texts)

        advanceTimeBy(60_000L)
        runCurrent()
        assertEquals(listOf("Un"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aMessageDeliveredInOneConversationNeverCancelsTheResendOfAnother() = runTest {
        val outbox = fixture().outbox()
        server.answer = { if (it.text == "Retenu") throw refusal(HTTP_UNAVAILABLE, "") else it.stored(1) }

        outbox.write("Retenu")
        outbox.write("Reçu", OTHER_CHAT)
        server.open()
        advanceTimeBy(FIRST_RESEND_MILLIS)
        runCurrent()

        assertEquals(listOf("Retenu", "Reçu", "Retenu"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aConversationHeldBackForLongNeverSlowsTheResendOfAnother() = runTest {
        val outbox = fixture().outbox()
        server.answer = { throw refusal(HTTP_UNAVAILABLE, "") }
        outbox.write("Retenu")
        advanceTimeBy(HELD_BACK_MILLIS)

        outbox.write("Bref", OTHER_CHAT)
        server.answer = { if (it.text == "Retenu") throw refusal(HTTP_UNAVAILABLE, "") else it.stored(1) }
        server.received.clear()
        advanceTimeBy(FIRST_RESEND_MILLIS)

        assertEquals(listOf("Bref"), server.texts)
        assertEquals(setOf(CHAT), outbox.unsent.value.keys)
    }

    @Test
    fun aResendAndTheNetworkComingBackAtOnceSendEachWaitingMessageOnce() = runTest {
        val outbox = fixture().outbox()
        outbox.write("Un")
        outbox.write("Deux")

        val waiting = outbox.unsent.value.of(CHAT).pending.map { it.clientId }
        val gate = CompletableDeferred<Unit>()
        server.received.clear()
        server.answer = { gate.await(); it.stored(1) }
        outbox.online()
        outbox.online()
        advanceTimeBy(FIRST_RESEND_MILLIS)
        gate.complete(Unit)

        assertEquals(waiting, server.received.map { it.clientId })
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aRefusedMessageStaysForTheMemberAndHoldsBackNone() = runTest {
        val outbox = fixture().outbox()
        server.answer = { if (it.text == "Refusé") throw refusal(HTTP_BAD_REQUEST, "") else it.stored(1) }

        outbox.write("Refusé")
        outbox.write("Accepté")
        outbox.online()

        val left = outbox.unsent.value.of(CHAT).pending.single()
        assertEquals("Refusé" to true, left.draft.text to left.failed)
        assertEquals(listOf("Refusé", "Accepté"), server.texts)

        server.open()
        outbox.send(CHAT) { it.retried(left.key) }

        assertEquals(left.clientId, server.received.last().clientId)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun messagesAreNeitherShownNorSentUnderTheNextAccountAndLeaveOnceTheirAuthorIsBack() = runTest {
        val app = fixture()
        val outbox = app.outbox()
        outbox.write("De A")

        app.account = 2
        outbox.onSessionEnded()
        server.open()
        server.received.clear()
        outbox.online()

        assertTrue(outbox.unsent.value.isEmpty())
        assertTrue(server.received.isEmpty())

        app.account = AUTHOR
        outbox.online()

        assertEquals(listOf("De A"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun anAnswerThatArrivesAfterTheSignOutLeavesTheMessageToItsAuthor() = runTest {
        val app = fixture()
        val outbox = app.outbox()
        val gate = CompletableDeferred<Unit>()
        server.answer = { gate.await(); throw IOException("cut") }
        outbox.write("De A")

        app.account = null
        outbox.onSessionEnded()
        gate.complete(Unit)
        app.account = 2
        outbox.online()

        assertTrue(outbox.unsent.value.isEmpty())

        app.account = AUTHOR
        server.open()
        outbox.online()

        assertEquals(1, server.received.map { it.clientId }.distinct().size)
        assertEquals(2, server.received.size)
    }

    @Test
    fun theUnsentMessagesOfAnAccountAreErasedWithItsDrafts() = runTest {
        val app = fixture()
        val outbox = app.outbox()
        outbox.write("Privé")

        app.account = null
        outbox.onSessionEnded()
        app.drafts.erase(AUTHOR)
        app.account = AUTHOR

        assertTrue(app.outbox().unsent.value.isEmpty())
        assertEquals(emptyList<String>(), folder.root.list().orEmpty().toList())
    }

    @Test
    fun aNoteAlreadyQueuedByAnOlderAppIsRefusedWithItsCard() = runTest {
        val outbox = fixture().outbox()
        val card = PendingMessage.from(MessageDraft(kind = MessageKind.NOVEL))
        server.answer = { if (it.kind == MessageKind.NOVEL) throw refusal(HTTP_BAD_REQUEST, "") else it.stored(1) }

        val note = PendingMessage.from(MessageDraft("Lisez-le")).copy(follows = card.key)

        outbox.send(CHAT) { it.with(listOf(card, note)) }
        outbox.write("Et toi ?")

        val left = outbox.unsent.value.of(CHAT).pending
        assertEquals(listOf(MessageKind.NOVEL, MessageKind.TEXT), left.map { it.draft.kind })
        assertTrue(left.all { it.failed && it.refusal?.code == HTTP_BAD_REQUEST })
        assertEquals(listOf(null, "Et toi ?"), server.texts)
    }

    private fun tooMany(seconds: Int) = HttpException(Response.error<Unit>(TOO_MANY_REQUESTS,
        """{"code":"TOO_MANY_REQUESTS","message":"","args":{"retryAfterSeconds":"$seconds"}}""".toResponseBody()))

    private fun TestScope.fixture() = outboxFixture(folder.root, server)

    private fun MessageOutboxRepository.write(text: String) = write(text, CHAT)
}
