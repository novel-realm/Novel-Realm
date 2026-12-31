package com.novelrealm.mobile.core.data.messagecache

import com.novelrealm.client.model.DeliveryStatus
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.ReactionResponse
import com.novelrealm.mobile.core.data.messages.chat
import com.novelrealm.mobile.core.data.messages.messagingCache
import com.novelrealm.mobile.core.data.messages.conversationWithSharedPost
import com.novelrealm.mobile.core.data.passage.CardPassage
import com.novelrealm.mobile.core.data.publication.socialPost
import java.io.File
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MessagingCacheStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun theLatestReceiptAndReactionReachTheOfflineThreadWithoutReplacingItsFullCard() = runTest {
        val cache = messagingCache(folder.root)
        val page = conversationWithSharedPost(chat(1))
        val preview = page.messages.last().copy(status = DeliveryStatus.SENT)
        val full = preview.copy(post = preview.post?.copy(post = socialPost(3, text = "Book")))
        val old = page.chat.copy(lastMessage = preview)
        val reactions = listOf(ReactionResponse("heart", old.member.id))
        val latest = old.copy(lastMessage = preview.copy(status = DeliveryStatus.SEEN, reactions = reactions))
        cache.saveConversation(page.copy(chat = old, messages = listOf(full)))

        cache.refreshPreviews(listOf(latest))

        val offline = checkNotNull(cache.conversation(old.id)).initialMessages().single()
        assertEquals(DeliveryStatus.SEEN, offline.status)
        assertEquals(reactions, offline.reactions)
        assertEquals(full.post, offline.post)
    }

    @Test
    fun aProtectedReplyPreviewAlsoProtectsItsOriginalAndEarlierRepliesOffline() = runTest {
        val cache = messagingCache(folder.root)
        val page = conversationWithSharedPost(chat(1))
        val first = page.messages.last()
        val last = first.copy(id = 6, text = "Another reply")
        val old = page.chat.copy(lastMessage = last)
        val quoted = checkNotNull(last.reply)

        for (removed in listOf(false, true)) {
            val hidden = quoted.copy(excerpt = null, spoilerHidden = !removed, removed = removed)
            val latest = old.copy(lastMessage = last.copy(reply = hidden))
            cache.saveConversation(page.copy(chat = old, messages = page.messages + last))

            cache.refreshPreviews(listOf(latest))

            val rows = checkNotNull(cache.conversation(old.id)).initialMessages()
            assertEquals(null, rows.first().text)
            assertEquals(null, rows.first().post?.excerpt)
            assertEquals(removed, rows.first().removed)
            assertEquals(!removed, rows.first().spoilerHidden)
            assertEquals(listOf(hidden, hidden), rows.drop(1).map { it.reply })
            assertEquals(listOf(first.text, last.text), rows.drop(1).map { it.text })
        }
    }

    @Test
    fun losingTheAuthorsPostHidesItsIncomingNoteAndReplyExcerptBeforeTheNextHistoryPage() = runTest {
        val cache = messagingCache(folder.root)
        val chat = chat(1)
        val page = conversationWithSharedPost(chat).copy(postAccessChecked = true)
        cache.saveConversation(page)

        cache.refreshPreviews(listOf(chat.copy(closed = true)))

        val kept = checkNotNull(cache.conversation(chat.id)).initialMessages()
        assertEquals(false, kept.first().post?.available)
        assertEquals(true, kept.first().spoilerHidden)
        assertEquals(null, kept.first().text)
        assertEquals(page.messages.last().text, kept.last().text)
        assertEquals(true, kept.last().reply?.spoilerHidden)
        assertEquals(null, kept.last().reply?.excerpt)
    }

    @Test
    fun losingAccessToAPublicationAlsoRemovesItsCardFromTheCachedThread() {
        val chat = chat(1)
        val messages = conversationWithSharedPost(chat).messages
        val card = CardPassage("Passage", 5, "Book", null, 3, "Castle").messageShare(7)
            .copy(quotePostId = 9, quoteAuthor = chat.member)
        val sent = messages.first().copy(kind = MessageKind.QUOTE, share = card, post = null)
        val reply = messages.last().copy(reply = messages.last().reply?.copy(kind = MessageKind.QUOTE))

        val cleared = listOf(sent, reply).withoutProfile(chat.member)

        assertEquals(null, cleared.first().share)
        assertEquals(false, cleared.first().post?.available)
        assertEquals(true, cleared.last().reply?.spoilerHidden)
    }

    @Test
    fun anUpgradeCannotShowNotesKeptByAnOlderInboxAfterThePostAuthorBlockedTheViewer() = runTest {
        val cache = messagingCache(folder.root)
        val closed = chat(1).copy(closed = true)
        val page = conversationWithSharedPost(closed)

        cache.saveConversation(page)

        val kept = checkNotNull(cache.conversation(closed.id)).initialMessages()
        assertEquals(null, kept.first().text)
        assertEquals(true, kept.first().spoilerHidden)
        assertEquals(null, kept.last().reply?.excerpt)
        assertEquals(page.messages.last().text, kept.last().text)
    }

    @Test
    fun aCacheOperationDispatchedBeforeSignOutCannotReachTheNextMailbox() = runTest {
        var account = 10L
        val cache = messagingCache(folder.root) { account }
        val privateChat = chat(1)
        val nextInbox = CachedInbox(listOf(chat(2)))
        cache.saveInbox(nextInbox)
        account = 11L

        val read = async(start = CoroutineStart.UNDISPATCHED) { cache.inbox() }
        val write = launch(start = CoroutineStart.UNDISPATCHED) { cache.saveInbox(CachedInbox(listOf(privateChat))) }
        val page = launch(start = CoroutineStart.UNDISPATCHED) {
            cache.saveConversation(CachedConversation(privateChat, emptyList()))
        }

        account = 10L
        write.join()
        page.join()

        assertEquals(null, cache.conversation(privateChat.id))
        assertEquals(nextInbox, cache.inbox())
        assertEquals(null, read.await())
    }

    @Test
    fun aMailboxKeptBeforeConversationsCouldCloseStillOpens() = runTest {
        val cache = messagingCache(folder.root)
        File(folder.newFolder("10"), "inbox.json").writeText("""{"rows":[${row(1, false)},${row(2, true)}]}""")

        val rows = cache.inbox()?.rows.orEmpty()

        assertEquals(listOf(1L, 2L), rows.map { it.id })
        assertEquals(listOf(false, false), rows.map { it.closed })
        assertEquals(listOf(false, true), rows.map { it.readOnly })
    }

    private fun row(id: Long, deleted: Boolean) = """{"archived":false,"id":$id,"lastMessage":null,"member":{
        "avatarUrl":null,"deleted":$deleted,"id":2,"pseudo":"Reader"},"muted":false,"pinned":false,
        "status":"ACTIVE","unreadCount":0}"""
}
