package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.MessageKind
import com.novelrealm.mobile.core.data.anchor.refusal
import com.novelrealm.mobile.core.data.card.prints.image.CardPrint
import com.novelrealm.mobile.core.data.card.recipe.CardRecipe
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.network.ApiResult
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MessageOutboxRepositoryPrintTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun aCardSentWhileTheServerIsUpdatingKeepsItsMessageUntilThePrintCanLeave() = runTest {
        val server = FakeMessageServer()
        val app = outboxFixture(temp.root, server)
        val share = CardPassage("Rain", 1, "Story", null, 3, "").messageShare(9)
        val draft = MessageDraft(kind = MessageKind.QUOTE, share = share, print = CardPrint(local = "file"))
        val message = PendingMessage.from(draft)

        app.outbox(cards = { _, _ ->
            ApiResult.Error(HTTP_NOT_FOUND, "", reason = "RESOURCE_NOT_FOUND")
        }).send(7) { it.with(listOf(message)) }

        assertTrue(server.received.isEmpty())

        app.outbox(cards = { _, _ -> ApiResult.Success(55L) }).online()

        assertEquals(55L, server.received.single().printId)
        assertEquals(message.clientId, server.received.single().clientId)
    }

    @Test
    fun aMessageRemovedWhileThePrintIsUploadingNeverLeavesThePhone() = runTest {
        val server = FakeMessageServer()
        val ready = CompletableDeferred<ApiResult<Long?>>()
        val outbox = outboxFixture(temp.root, server).outbox(cards = { _, _ -> ready.await() })
        val share = CardPassage("Rain", 1, "Story", null, 3, "").messageShare(9)
        val draft = MessageDraft(kind = MessageKind.QUOTE, share = share, print = CardPrint(local = "file"))
        val message = PendingMessage.from(draft)

        outbox.send(7) { it.with(listOf(message)) }
        outbox.change(7) { it.without(setOf(message.key)) }
        ready.complete(ApiResult.Success(55L))

        assertTrue(server.received.isEmpty())
    }

    @Test
    fun anExpiredPrintIsReplacedOnceAndTheNextAttemptUsesTheReplacement() = runTest {
        val server = FakeMessageServer()
        val app = outboxFixture(temp.root, server)
        val share = CardPassage("Rain", 1, "Story", null, 3, "").messageShare(9)
        val print = CardPrint(17, CardRecipe(), local = "file")
        val message = PendingMessage.from(MessageDraft(kind = MessageKind.QUOTE, share = share, print = print))

        server.answer = {
            if (it.printId == 17L) throw refusal(HTTP_NOT_FOUND, "QUOTE_PRINT_NOT_FOUND")

            throw java.io.IOException("Offline")
        }

        app.outbox(cards = { _, original ->
            assertEquals(print, original)

            ApiResult.Success(55L)
        }).send(7) { it.with(listOf(message)) }

        server.open()
        app.outbox().online()

        assertEquals(listOf(17L, 55L, 55L), server.received.map { it.printId })
        assertTrue(server.received.all { it.clientId == message.clientId })
    }

    @Test
    fun aRetryAfterALostMessageResponseKeepsThePrintAndTheSameClientKey() = runTest {
        val server = FakeMessageServer()
        val app = outboxFixture(temp.root, server)
        val share = CardPassage("Rain", 1, "Story", null, 3, "").messageShare(9)
        val draft = MessageDraft(kind = MessageKind.QUOTE, share = share, print = CardPrint(local = "file"))
        val message = PendingMessage.from(draft)

        app.outbox(cards = { _, _ -> ApiResult.Error(null, "offline") }).send(7) { it.with(listOf(message)) }

        assertTrue(server.received.isEmpty())
        app.outbox(cards = { _, _ -> ApiResult.Success(55L) }).online()
        assertEquals(55L, server.received.single().printId)

        server.open()
        app.outbox().online()

        assertEquals(listOf(55L, 55L), server.received.map { it.printId })
        assertTrue(server.received.all { it.clientId == message.clientId })
    }
}
