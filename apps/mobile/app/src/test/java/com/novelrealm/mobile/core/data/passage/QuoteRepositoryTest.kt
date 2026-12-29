package com.novelrealm.mobile.core.data.passage

import com.novelrealm.client.api.QuoteApi
import com.novelrealm.client.api.QuoteCardApi
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.mobile.core.data.quotecreation.QuoteCreations
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.testing.ServerStub
import java.net.HttpURLConnection.HTTP_CREATED
import java.net.HttpURLConnection.HTTP_OK
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private const val BASE_URL = "http://localhost/"
private const val EMPTY_PAGE = """{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0}"""
private const val NOVEL_ID = 5L
private const val LAST_MONTH_DAYS = 30
private const val SECOND_PAGE = 1

/** The requests the repository sends through the generated client, checked on the wire: query strings and order. */
class QuoteRepositoryTest {

    @Test
    fun theFilterBecomesTheQueryOfTheCollection() = runTest {
        val server = ServerStub(EMPTY_PAGE)
        val filter = QuoteFilter(
            novelId = NOVEL_ID,
            query = "pluie",
            sort = QuoteFilter.SORT_OLDEST,
            days = LAST_MONTH_DAYS,
        )

        repository(server).list(filter, SECOND_PAGE)

        assertEquals("GET /api/me/quotes?novelId=5&q=pluie&sort=oldest&days=30&page=1&size=20", server.line())
    }

    @Test
    fun theDefaultFilterStillSendsTheSortAndThePeriodButNoBlankQuery() = runTest {
        val server = ServerStub(EMPTY_PAGE)

        val page = repository(server).list(QuoteFilter(query = " "), page = 0).dataOrNull()

        assertEquals("GET /api/me/quotes?sort=recent&days=0&page=0&size=20", server.line())
        assertTrue(page?.isLastPage == true)
    }

    @Test
    fun selectedNovelsAreRepeatedOnEveryPage() = runTest {
        val server = ServerStub(EMPTY_PAGE)

        repository(server).list(QuoteFilter(query = "rain", novelIds = setOf(5, 7)), SECOND_PAGE)

        assertEquals("GET /api/me/quotes?q=rain&sort=recent&days=0&page=1&size=20&novelIds=5&novelIds=7", server.line())
    }

    @Test
    fun onlyTheCreatedResponseAllowsSilentCancellationOfTheQuote() = runTest {
        val server = ServerStub(Json.encodeToString(quote(9, NOVEL_ID, 8)))
        val request = CreateQuoteRequest(blockIndex = 0, startOffset = 0, endOffset = 5)

        val saved = repository(server, HTTP_CREATED).keep(8, request).dataOrNull()
        val again = repository(server).keep(8, request).dataOrNull()

        assertEquals("POST /api/chapters/8/quotes", server.line())
        assertEquals(true, saved?.created)
        assertEquals(false, again?.created)
        assertEquals(saved?.quote, again?.quote)
    }

    @Test
    fun theReaderAsksForOnlyItsOpenChapter() = runTest {
        val server = ServerStub("[]")

        repository(server).inChapter(21L).first()

        assertEquals("GET /api/chapters/21/quotes", server.line())
    }

    private fun repository(server: ServerStub, code: Int = HTTP_OK): QuoteRepository {
        val json = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        val retrofit = Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(OkHttpClient.Builder().addInterceptor(QuoteCreations)
                .addInterceptor { server.intercept(it).newBuilder().code(code).build() }.build())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
        return QuoteRepository(retrofit.create(QuoteApi::class.java), retrofit.create(QuoteCardApi::class.java))
    }
}
