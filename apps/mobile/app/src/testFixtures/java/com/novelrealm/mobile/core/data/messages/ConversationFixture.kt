package com.novelrealm.mobile.core.data.messages

import com.novelrealm.client.model.ConversationStatus
import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.DirectMemberResponse
import com.novelrealm.client.model.MessageKind
import com.novelrealm.client.model.MessagePostResponse
import com.novelrealm.client.model.ReplyResponse
import com.novelrealm.mobile.core.data.messagecache.CachedConversation
import com.novelrealm.mobile.core.data.messagecache.MessagingCacheStore
import com.novelrealm.mobile.core.data.messageoutbox.MessageDraft
import com.novelrealm.mobile.core.data.messageoutbox.PendingMessage
import java.io.File
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.serialization.json.Json

private const val VIEWER = 10L

internal fun TestScope.messagingCache(root: File, account: () -> Long? = { VIEWER }) =
    MessagingCacheStore(root, account, Json, StandardTestDispatcher(testScheduler))

internal fun conversationWithSharedPost(chat: DirectConversationResponse): CachedConversation {
    val post = MessagePostResponse(author = chat.member, available = true, bookTitle = null, excerpt = "Book",
        postId = 3, spoiler = false, spoilerHidden = false, thumbnailUrl = null)
    val note = PendingMessage.from(MessageDraft("The ending", MessageKind.POST, post = post))
        .bubble(chat.id, chat.member.id).copy(id = 4, clientId = null)
    val quote = ReplyResponse(note.text, note.id, note.kind, false, note.senderId)
    val mine = note.copy(id = 5, senderId = VIEWER, text = "My own words", reply = quote)

    return CachedConversation(chat, listOf(note, mine), quoteMarksChecked = true)
}

internal fun chat(id: Long) = DirectConversationResponse(archived = false, id = id, lastMessage = null,
    member = DirectMemberResponse(avatarUrl = null, id = 2, pseudo = "Reader"), muted = false, pinned = false,
    status = ConversationStatus.ACTIVE, unreadCount = 0)
