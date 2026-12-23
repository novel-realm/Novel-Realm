package com.novelrealm.mobile.core.data.messageoutbox

import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.DirectMentionResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.ReplyResponse
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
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

    @Test
    fun whatAnAccountHasNotSentIsReadBackWhole() = runTest {
        val answering = message("Moi aussi", reply)
        val unsent = mapOf(CHAT to UnsentMessages(mentioning, MessageDraft("De côté"), listOf(plain, answering)))

        store().save(AUTHOR, unsent)

        assertEquals(unsent, store().load(AUTHOR))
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

    private fun TestScope.store(): MessageOutboxStore {
        val scope = CoroutineScope(UnconfinedTestDispatcher(testScheduler))

        return MessageOutboxStore(MessageOutboxFixture(scope, folder.root, FakeMessageServer()).drafts) { AUTHOR }
    }
}
