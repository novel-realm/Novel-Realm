package com.novelrealm.mobile.core.network

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

private const val NOT_FOUND = 404
private const val UNAUTHORIZED = 401
private const val SERVER_ERROR = 500
private const val SERVER_MESSAGE = "Email ou mot de passe incorrect"

class ApiResultTest {

    @Test
    fun concurrentWritesShareThePromptAndRetryOnlyOnce() = runTest {
        val session = CommunityTerms { true }
        val previous = CommunityTerms.active
        CommunityTerms.active = session

        try {
            var attempts = 0
            val calls = List(2) {
                async(start = CoroutineStart.UNDISPATCHED) {
                    safeApiCall {
                        attempts++

                        throw httpError(403, """{"code":"COMMUNITY_TERMS_REQUIRED"}""")
                    }
                }
            }

            val answer = requireNotNull(session.pending.value)
            session.finish(answer, true)

            calls.forEach { assertTrue(it.await() is ApiResult.Error) }
            assertEquals(4, attempts)
            assertEquals(null, session.pending.value)
        } finally {
            session.close()
            CommunityTerms.active = previous
        }
    }

    @Test
    fun theSheetClosesOnceTheLastScreenThatWaitedForItsAnswerIsGone() = runTest {
        val session = CommunityTerms { true }
        val waiting = List(2) { async(start = CoroutineStart.UNDISPATCHED) { session.ask() } }

        waiting.first().cancelAndJoin()
        assertNotNull(session.pending.value)

        waiting.last().cancelAndJoin()
        assertEquals(null, session.pending.value)

        val asked = async(start = CoroutineStart.UNDISPATCHED) { session.ask() }
        session.finish(requireNotNull(session.pending.value), true)

        assertTrue(asked.await())
    }

    @Test
    fun aLateResponseCannotReopenAClosedSheet() = runTest {
        val session = CommunityTerms { true }
        val waiting = async(start = CoroutineStart.UNDISPATCHED) { session.ask() }

        session.close()
        assertFalse(waiting.await())
        assertFalse(session.ask())
        assertEquals(null, session.pending.value)
    }

    @Test
    fun dismissalOrAnAccountChangeCannotResumeAWrite() = runTest {
        var current = true
        val session = CommunityTerms { current }
        val first = async(start = CoroutineStart.UNDISPATCHED) { session.ask() }

        session.finish(requireNotNull(session.pending.value), false)
        assertFalse(first.await())

        val second = async(start = CoroutineStart.UNDISPATCHED) { session.ask() }
        current = false
        session.finish(requireNotNull(session.pending.value), true)
        assertFalse(second.await())
        assertFalse(session.ask())
    }


    @Test
    fun successCarriesTheValueOfTheCall() = runTest {
        assertEquals(ApiResult.Success(SERVER_MESSAGE), safeApiCall { SERVER_MESSAGE })
    }

    @Test
    fun httpErrorCarriesTheStatusAndTheMessageOfTheServer() = runTest {
        val result = safeApiCall { throw httpError(NOT_FOUND, """{"message":"$SERVER_MESSAGE","status":404}""") }

        assertEquals(ApiResult.Error(NOT_FOUND, SERVER_MESSAGE), result)
    }

    @Test
    fun httpErrorWithoutMessageNeverPassesTheWordsOfHttpForTheServers() = runTest {
        val result = safeApiCall { throw httpError(NOT_FOUND, "") }

        assertEquals(ApiResult.Error(NOT_FOUND, ""), result)
    }

    @Test
    fun httpErrorsDecodeTheStableReasonAndNamedArgumentsIndependentlyOfTheMessage() = runTest {
        val body = """{"code":"INVALID_PARAMETER","args":{"name":"limit"},"extra":true}"""
        val result = safeApiCall { throw httpError(409, body) }

        assertEquals(ApiResult.Error(409, "", reason = "INVALID_PARAMETER",
            args = mapOf("name" to "limit")), result)
    }

    @Test
    fun networkFailureHasNoStatus() = runTest {
        assertEquals(ApiResult.Error(null, "timeout"), safeApiCall { throw IOException("timeout") })
        assertEquals(ApiResult.Error(null, "Network unreachable"), safeApiCall { throw IOException() })
    }

    @Test
    fun undecodableBodyHasNoStatusAndIsNotAConnectionFailure() = runTest {
        val result = safeApiCall { throw SerializationException("Unexpected JSON token") }

        assertEquals(ApiResult.Error(null, "Unexpected JSON token", ApiErrorKind.Decode), result)
        assertFalse((result as ApiResult.Error).isConnectionFailure)
    }

    @Test
    fun everyWriteFollowsOneRetryPolicy() {
        val fates = mapOf(
            ApiResult.Success(Unit) to WriteFate.Delivered,
            ApiResult.Error(null, "Unexpected JSON token", ApiErrorKind.Decode) to WriteFate.Delivered,
            ApiResult.Error(null, "timeout") to WriteFate.Later,
            ApiResult.Error(UNAUTHORIZED, "") to WriteFate.Later,
            ApiResult.Error(408, "") to WriteFate.Later,
            ApiResult.Error(429, "") to WriteFate.Later,
            ApiResult.Error(SERVER_ERROR, "") to WriteFate.Later,
            ApiResult.Error(503, "") to WriteFate.Later,
            ApiResult.Error(400, "") to WriteFate.Refused,
            ApiResult.Error(403, "") to WriteFate.Refused,
            ApiResult.Error(NOT_FOUND, "") to WriteFate.Refused,
            ApiResult.Error(409, "") to WriteFate.Refused,
        )

        assertEquals(fates, fates.mapValues { (result, _) -> result.writeFate })
        assertTrue(ApiResult.Error(503, "").isTransient)
        assertFalse(ApiResult.Error(NOT_FOUND, "").isTransient)
    }

    @Test
    fun onlyAFailureWithoutAnswerIsAConnectionFailure() {
        assertTrue(ApiResult.Error(null, "timeout").isConnectionFailure)
        assertFalse(ApiResult.Error(SERVER_ERROR, SERVER_MESSAGE).isConnectionFailure)
    }

    @Test
    fun cancellationIsNotTurnedIntoAnError() = runTest {
        val thrown = runCatching { safeApiCall { throw CancellationException("left the screen") } }.exceptionOrNull()

        assertTrue(thrown is CancellationException)
    }

    private fun httpError(code: Int, body: String): HttpException =
        HttpException(Response.error<Unit>(code, body.toResponseBody("application/json".toMediaType())))
}
