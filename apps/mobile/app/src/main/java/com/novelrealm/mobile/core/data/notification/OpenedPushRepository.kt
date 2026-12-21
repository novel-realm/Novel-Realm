package com.novelrealm.mobile.core.data.notification

import com.novelrealm.client.model.SocialNoticeResponse
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.network.ApiResult
import java.net.HttpURLConnection.HTTP_FORBIDDEN
import java.net.HttpURLConnection.HTTP_GONE
import java.net.HttpURLConnection.HTTP_NOT_FOUND

private const val MAX_RECEIPTS = 100

/** A tap resolves current visibility before sending receipts. A failed lookup never queues a later read. */
class OpenedPushRepository(
    private val notifications: NotificationRepository,
    private val session: SessionStore,
    private val conversation: suspend (Long) -> ApiResult<*>,
) {
    suspend fun open(id: String, grouped: Set<String>, account: Long?): ApiResult<SocialNoticeResponse?> {
        if (!sameAccount(account)) return ApiResult.Success(null)

        val target = notifications.target(id)

        return if (target is ApiResult.Error && !target.unavailable()) target
        else {
            val failure = acknowledge(grouped + id, account)
            val row = (target as? ApiResult.Success)?.data?.takeIf { sameAccount(account) }

            failure ?: ApiResult.Success(row)
        }
    }

    private suspend fun acknowledge(keys: Set<String>, account: Long?): ApiResult.Error? {
        for (page in keys.chunked(MAX_RECEIPTS)) {
            if (!sameAccount(account)) break

            val result = notifications.acknowledge(page)

            if (result is ApiResult.Error && !result.unavailable()) return result
        }

        return null
    }

    suspend fun chat(id: Long, account: Long?): ApiResult<Boolean> {
        if (account == null || !sameAccount(account)) return ApiResult.Success(false)

        return when (val result = conversation(id)) {
            is ApiResult.Success -> ApiResult.Success(sameAccount(account))
            is ApiResult.Error -> if (result.unavailable()) ApiResult.Success(false) else result
        }
    }

    private fun sameAccount(account: Long?) = session.isAuthenticated.value && session.userId() == account

    private fun ApiResult.Error.unavailable() = code in setOf(HTTP_FORBIDDEN, HTTP_NOT_FOUND, HTTP_GONE)
}
