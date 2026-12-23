package com.novelrealm.mobile.core.data.messages

import com.novelrealm.client.api.DirectMessageApi
import com.novelrealm.client.api.MessageReportApi
import com.novelrealm.client.model.DirectMessageRequest
import com.novelrealm.client.model.DirectReactionRequest
import com.novelrealm.client.model.EditRequest
import com.novelrealm.client.model.ReportReason
import com.novelrealm.client.model.SocialReportRequest
import com.novelrealm.mobile.core.network.safeApiCall

class MessageRepository(private val api: DirectMessageApi, private val reports: MessageReportApi) {
    suspend fun page(id: Long, before: Long? = null) = safeApiCall { api.messages(id, before = before) }

    suspend fun get(id: Long, messageId: Long, reveal: Boolean = false) = safeApiCall {
        api.message(id, messageId, reveal)
    }

    suspend fun anchor(id: Long, messageId: Long, reveal: Boolean) = safeApiCall { api.anchor(id, messageId, reveal) }

    suspend fun send(id: Long, draft: DirectMessageRequest) = safeApiCall { api.send(id, draft) }

    suspend fun edit(id: Long, messageId: Long, draft: EditRequest) = safeApiCall { api.edit(id, messageId, draft) }

    suspend fun remove(id: Long, messageId: Long, everyone: Boolean) = safeApiCall {
        if (everyone) api.unsend(id, messageId) else api.deleteForMe(id, messageId)
    }

    suspend fun react(id: Long, messageId: Long, emoji: String?) = safeApiCall {
        if (emoji == null) api.unreact(id, messageId) else api.react(id, messageId, DirectReactionRequest(emoji))
    }

    suspend fun report(id: Long, messageId: Long?, reason: ReportReason) = safeApiCall {
        val body = SocialReportRequest(reasonCode = reason)

        if (messageId == null) reports.reportConversation(id, body) else reports.reportMessage(id, messageId, body)
    }
}
