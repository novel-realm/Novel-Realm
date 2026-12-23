package com.novelrealm.mobile.core.data.messages

import com.novelrealm.client.api.DirectConversationApi
import com.novelrealm.client.model.DirectMessageRequest
import com.novelrealm.client.model.MessageKind
import java.util.UUID
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.modules.SerializersModule
import org.junit.Assert.assertEquals
import org.junit.Test
import retrofit2.Retrofit

class MessagingWireTest {
    @Test
    fun retryKeysUseCanonicalStringsInBothDirections() {
        val codec = Json { serializersModule = SerializersModule { contextual(UUID::class, MessageUuidSerializer) } }
        val key = UUID.randomUUID()
        val request = DirectMessageRequest(key, MessageKind.TEXT, text = "Hello")
        val encoded = codec.encodeToString(request)

        assertEquals(key.toString(), codec.parseToJsonElement(encoded).jsonObject.getValue("clientId")
            .jsonPrimitive.content)
        assertEquals(request, codec.decodeFromString<DirectMessageRequest>(encoded))
    }

    @Test
    fun retrofitWritesTheServerFolderNames() {
        val retrofit = Retrofit.Builder().baseUrl("https://example.test/").addConverterFactory(MessageFolderConverter)
            .build()
        val converter = retrofit.stringConverter<DirectConversationApi.FilterConversations>(
            DirectConversationApi.FilterConversations::class.java, emptyArray())

        assertEquals(listOf("inbox", "unread", "requests", "archived"),
            DirectConversationApi.FilterConversations.entries.map { converter.convert(it) })
    }
}
