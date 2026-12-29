package com.novelrealm.mobile.core.data.quotecreation

import com.novelrealm.client.api.QuoteApi
import com.novelrealm.client.model.CreateQuoteRequest
import com.novelrealm.client.model.QuoteResponse
import java.net.HttpURLConnection.HTTP_CREATED
import java.util.Collections
import java.util.IdentityHashMap
import okhttp3.Interceptor
import okhttp3.Response
import retrofit2.Invocation

internal data class QuoteCreation(val quote: QuoteResponse, val created: Boolean)

/** The generated call returns just the body. Only a 201 for this exact request permits cancelling a new quote. */
internal object QuoteCreations : Interceptor {
    private val pending = Collections.synchronizedMap(IdentityHashMap<CreateQuoteRequest, Boolean>())

    suspend fun keep(api: QuoteApi, submission: QuoteSubmission): QuoteCreation {
        val sent = submission.request.copy()
        pending[sent] = false

        return try {
            val quote = api.create(submission.chapterId, sent, submission.key)

            QuoteCreation(quote, pending[sent] == true)
        } finally {
            pending.remove(sent)
        }
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)

        if (response.code == HTTP_CREATED) {
            request.tag(Invocation::class.java)?.arguments()?.filterIsInstance<CreateQuoteRequest>()?.forEach(::created)
        }

        return response
    }

    fun created(request: CreateQuoteRequest) {
        pending.replace(request, true)
    }
}
