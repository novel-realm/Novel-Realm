package com.novelrealm.mobile.core.data.notification

import com.novelrealm.client.model.DirectConversationResponse
import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.network.ApiResult
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val MAX_RECEIPTS = 100

/**
 * A tap resolves current visibility before sending receipts. A failed lookup never queues a later read. The target
 * opens as soon as it is known: the receipts leave in [scope], and a notice whose receipt fails stays unread.
 */
class OpenedPushRepository(
    private val notifications: NotificationRepository,
    private val session: SessionStore,
    private val scope: CoroutineScope,
    private val conversation: suspend (Long) -> ApiResult<DirectConversationResponse>,
) {
    /** The notice [id] leads to, or null once it leads nowhere. The rows of the tap show read from here on. */
    suspend fun open(id: String, grouped: Set<String>, account: Long?): ApiResult<SocialNoticeResponse?> {
        if (!sameAccount(account)) return ApiResult.Success(null)

        val keys = grouped + id
        var answered = false
        notifications.tapped.opening(keys)

        try {
            val target = notifications.target(id)
            answered = target.answered()

            return if (!answered) target
            else ApiResult.Success((target as? ApiResult.Success)?.data?.takeIf { sameAccount(account) })
        } finally {
            if (answered) scope.launch { acknowledge(keys, account) } else notifications.tapped.opened(keys)
        }
    }

    private suspend fun acknowledge(keys: Set<String>, account: Long?) {
        for (page in keys.chunked(MAX_RECEIPTS)) {
            if (!sameAccount(account) || !notifications.mark(page, read = true).answered()) break
        }

        notifications.tapped.opened(keys)
    }

    /** The conversation [id] as its member may still read it, or null once they may not. */
    suspend fun chat(id: Long, account: Long?): ApiResult<DirectConversationResponse?> {
        if (account == null || !sameAccount(account)) return ApiResult.Success(null)

        return when (val result = conversation(id)) {
            is ApiResult.Success -> ApiResult.Success(result.data.takeIf { sameAccount(account) })
            is ApiResult.Error -> if (result.answered()) ApiResult.Success(null) else result
        }
    }

    private fun sameAccount(account: Long?) = session.isAuthenticated.value && session.userId() == account

    /** Whether the server settled the matter: a refusal says that the page is no longer there for this account. */
    private fun ApiResult<*>.answered() =
        this !is ApiResult.Error || code in setOf(HTTP_FORBIDDEN, HTTP_NOT_FOUND, HTTP_GONE)
}
