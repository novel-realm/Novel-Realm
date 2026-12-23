package com.novelrealm.mobile.core.data.notification

import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.InMemoryTokenVault
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
    private val notifications = notificationRepository(api)
    private val repository = OpenedPushRepository(notifications, session, CoroutineScope(UnconfinedTestDispatcher())) {
        error("Unexpected chat")
    }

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
        assertTrue(notifications.tapped.keys.value.isEmpty())
    }

    @Test
    fun aKnownTargetOpensBeforeItsReceiptIsSentAndEvenWhenItFails() = runTest {
        val receipt = CompletableDeferred<Unit>()
        session.onAuthenticated("token", "Reader", userId = 7)
        api.onSocialRead = {
            receipt.await()

            throw HttpException(Response.error<Unit>(500, "".toResponseBody()))
        }

        val opened = repository.open("bell-3", setOf("bell-2"), 7) as ApiResult.Success

        assertEquals("bell-3", opened.data?.id)
        assertEquals(setOf("bell-2", "bell-3"), notifications.tapped.keys.value)

        receipt.complete(Unit)

        assertTrue(notifications.tapped.keys.value.isEmpty())
    }
}
