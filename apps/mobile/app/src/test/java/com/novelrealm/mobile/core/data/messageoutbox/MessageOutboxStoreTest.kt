package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.ChapterRefResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMentionResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessageShareResponse
import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val CHAT = 8L
private const val OTHER_CHAT = 9L

@OptIn(ExperimentalCoroutinesApi::class)
class MessageOutboxStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Margaux")
    private val reply = ReplyResponse("Et toi ?", 4, MessageKind.TEXT, false, member.id)
    private val plain = message("Je lis Roman Beta")
    private val mentioning = MessageDraft("Salut @Margaux", mentions = listOf(
        DirectMentionResponse(avatarUrl = null, handle = member.pseudo, id = member.id, pseudo = member.pseudo)))

    private fun TestScope.slowDisk(server: FakeMessageServer): MessageOutboxRepository {
        val app = outboxFixture(folder.root, server)
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { app.account }

        return app.outbox(MessageOutboxStore(drafts) { app.account })
    }

    @Test
    fun aSlowDiskRecordsTheRetryKeyBeforeTheServerCanReceiveTheMessage() = runTest {
        val server = FakeMessageServer()
        val outbox = slowDisk(server)

        outbox.change(CHAT) { it.copy(draft = MessageDraft("One copy")) }
        runCurrent()
        outbox.send(CHAT) { UnsentMessages(pending = listOf(PendingMessage.from(it.draft))) }

        assertTrue(server.received.isEmpty())
        runCurrent()

        val restored = store().load(AUTHOR).getValue(CHAT)
        assertTrue(restored.draft.blank)
        assertEquals(server.received.single().clientId, restored.pending.single().clientId)
    }

    @Test
    fun aBlockThatArrivesWhileTheRetryKeyIsBeingWrittenStopsTheSend() = runTest {
        val server = FakeMessageServer().apply { open() }
        val outbox = slowDisk(server)

        outbox.write("Stay here", CHAT)
        outbox.change(CHAT) { it.closed(member) }
        runCurrent()

        assertTrue(server.received.isEmpty())

        val held = outbox.unsent.value.of(CHAT).pending.single()
        assertTrue(held.failed)
        assertEquals("Stay here", held.draft.text)
    }

    @Test
    fun aConfirmationDuringTheSaveLetsOnlyTheNextMessageLeave() = runTest {
        val server = FakeMessageServer().apply { open() }
        val outbox = slowDisk(server)
        outbox.write("Already delivered", CHAT)

        val confirmed = outbox.unsent.value.of(CHAT).pending.single()

        outbox.write("New", CHAT)
        outbox.change(CHAT) { it.without(setOf(confirmed.key)) }
        runCurrent()

        assertEquals(listOf("New"), server.texts)
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun aFailedWriteStopsDeliveryUntilTheSameKeyCanBeSaved() = runTest {
        val server = FakeMessageServer().apply { open() }
        val blocked = File(folder.root, AUTHOR.toString())
        blocked.writeText("No directory")

        val outbox = outboxFixture(folder.root, server).outbox()
        outbox.write("One copy", CHAT)
        assertTrue(server.received.isEmpty())

        val key = outbox.unsent.value.of(CHAT).pending.single().clientId
        blocked.delete()
        outbox.online()

        assertEquals(key, server.received.single().clientId)
        assertTrue(outbox.unsent.value.of(CHAT).pending.isEmpty())
    }

    @Test
    fun anErasedAccountCannotResendAnUnwrittenMessageWhenTheMemberReturns() = runTest {
        val server = FakeMessageServer()
        val app = outboxFixture(folder.root, server)
        val store = app.store()
        val outbox = app.outbox(store)
        File(folder.root, AUTHOR.toString()).writeText("No directory")
        outbox.write("Discarded", CHAT)

        app.account = null
        outbox.onSessionEnded()
        app.drafts.erase(AUTHOR)
        store.forget(AUTHOR)
        app.account = AUTHOR
        server.open()
        outbox.online()

        assertTrue(server.received.isEmpty())
        assertTrue(outbox.unsent.value.isEmpty())
    }

    @Test
    fun whatAnAccountHasNotSentIsReadBackWhole() = runTest {
        val answering = message("Moi aussi", reply)
        val correction = mentioning.copy(editingId = 5, spoiler = true)
        val unsent = mapOf(CHAT to UnsentMessages(mentioning, MessageDraft("De côté"), listOf(plain, answering),
            edits = mapOf(5L to correction)))

        store().save(AUTHOR, unsent)

        assertEquals(unsent, store().load(AUTHOR))
    }

    @Test
    fun aChapterDraftKeepsTheLocalSelectionAndSendsOnlyTheLinkedIds() = runTest {
        val ref = ChapterRefResponse("/three", 91, "3.0".toBigDecimal(), 3, "Journal")
        val share = MessageShareResponse(null, 91, 3, ref, null, 5, null, "Dracula", null, null, false, false,
            chapterTitle = "Journal", novelAuthor = "Stoker")
        val draft = mentioning.copy(kind = MessageKind.CHAPTER, share = share, book = DraftBook(8, 44, 3.0),
            spoiler = true, reply = reply)
        val failed = PendingMessage.from(draft).refused()
        val unsent = UnsentMessages(draft, pending = listOf(failed))

        store().save(AUTHOR, mapOf(CHAT to unsent))

        val reopened = store().load(AUTHOR).getValue(CHAT)
        val request = reopened.draft.request(failed.clientId)

        assertEquals(unsent, reopened)
        assertEquals(91L, request.objectId)
        assertEquals(listOf(member.id), request.mentionedUserIds)
        assertEquals(reply.id, request.replyToId)
        assertEquals(true, request.spoiler)
        assertEquals(mentioning.text, request.text)
    }

    @Test
    fun aDraftThatNoLongerReadsKeepsItsWordsAndCostsNoOtherConversation() = runTest {
        store().save(AUTHOR, mapOf(CHAT to UnsentMessages(pending = listOf(plain)),
            OTHER_CHAT to UnsentMessages(draft = mentioning)))
        rewrite(""""pseudo"""", """"formerName"""")

        assertEquals(mapOf(CHAT to UnsentMessages(pending = listOf(plain)),
            OTHER_CHAT to UnsentMessages(draft = MessageDraft(mentioning.text))), store().load(AUTHOR))
    }

    @Test
    fun aMentionKeptBeforeItsHandleWasIsReadBack() = runTest {
        store().save(AUTHOR, mapOf(CHAT to UnsentMessages(draft = mentioning)))
        rewrite(""","handle":"Margaux"""", "")

        val kept = store().load(AUTHOR).getValue(CHAT).draft

        assertEquals(mentioning.mentions.map { it.copy(handle = null) }, kept.mentions)
        assertEquals(listOf(member.id), kept.request(UUID.randomUUID()).mentionedUserIds)
    }

    @Test
    fun aMessageThatNoLongerReadsStopsWithItsWordsForTheMemberAndTheOthersStillLeave() = runTest {
        val answering = message("Moi aussi", reply)
        store().save(AUTHOR, mapOf(CHAT to UnsentMessages(pending = listOf(plain, answering))))
        rewrite(""""removed"""", """"withdrawn"""")

        val stopped = answering.copy(draft = MessageDraft(answering.draft.text), failed = true, waiting = false)

        assertEquals(mapOf(CHAT to UnsentMessages(pending = listOf(plain, stopped))), store().load(AUTHOR))
    }

    private fun message(text: String, reply: ReplyResponse? = null) =
        PendingMessage.from(MessageDraft(text, reply = reply), Instant.EPOCH).postponed()

    /** Leaves the file as an app of another version, whose contract names a field otherwise, would have written it. */
    private fun rewrite(field: String, other: String) {
        val file = folder.root.walk().single(File::isFile)
        val text = file.readText()

        file.writeText(text.replace(field, other).also { check(it != text) })
    }

    private fun TestScope.store() = outboxFixture(folder.root, FakeMessageServer()).store()
}
