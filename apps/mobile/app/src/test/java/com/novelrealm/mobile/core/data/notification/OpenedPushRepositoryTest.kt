package com.novelrealm.mobile.core.data.notification

import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class OpenedPushRepositoryTest {
    private val session = SessionStore(TokenStore(InMemoryTokenVault()) { InMemorySharedPreferences() })
    private val api = FakeNotificationApi()
    private val marked = mutableListOf<String>()
    private val repository = OpenedPushRepository(notificationRepository(api), session) { ApiResult.Success(Unit) }

    @Test
    fun unavailableContentIsAcknowledgedWithoutOpeningAnything() = runTest {
        session.onAuthenticated("token", "Reader", userId = 7)
        api.onSocialRead = { marked += it }
        api.onTarget = { throw HttpException(Response.error<Unit>(404, "".toResponseBody())) }

        assertEquals(ApiResult.Success(null), repository.open("social-1", emptySet(), 7))
        assertEquals(listOf("social-1"), marked)
    }

    @Test
    fun aGroupAcknowledgesEachDistinctKeyOnce() = runTest {
        session.onAuthenticated("token", "Reader", userId = 7)
        api.onSocialRead = { marked += it }

        val ids = setOf("social-7", "social-8")
        val response = repository.open("social-7", ids, 7)

        assertTrue(response is ApiResult.Success)
        assertEquals(ids.toList(), marked)
    }

    @Test
    fun aServerFailureNeverQueuesARead() = runTest {
        session.onAuthenticated("token", "Reader", userId = 7)
        api.onSocialRead = { marked += it }
        api.onTarget = { throw HttpException(Response.error<Unit>(503, "".toResponseBody())) }

        assertTrue(repository.open("bell-3", emptySet(), 7) is ApiResult.Error)
        assertTrue(marked.isEmpty())
    }
}
