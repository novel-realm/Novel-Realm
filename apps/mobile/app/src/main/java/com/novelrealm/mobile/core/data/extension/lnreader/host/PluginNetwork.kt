package com.novelrealm.mobile.core.data.extension.lnreader.host

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.asyncFunction
import com.dokar.quickjs.binding.function
import com.novelrealm.mobile.core.data.extension.engine.ExtensionException
import com.novelrealm.mobile.core.data.extension.lnreader.browser.BrowseOptions
import com.novelrealm.mobile.core.data.extension.lnreader.browser.openThroughChecks
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginAnswer
import com.novelrealm.mobile.core.data.extension.lnreader.program.PluginCall
import com.novelrealm.mobile.core.data.extension.lnreader.program.ProgramException
import com.novelrealm.mobile.core.data.source.http.HttpException
import com.novelrealm.mobile.core.data.source.http.callThroughChecks
import com.novelrealm.mobile.core.data.source.http.failure
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import java.io.IOException
import java.net.HttpURLConnection.HTTP_INTERNAL_ERROR
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.Buffer
import okio.ByteString

/** The headers OkHttp writes itself, from the request it sends. */
private val MANAGED = setOf("host", "connection", "content-length", "accept-encoding", "transfer-encoding")

private val CHAPTER_CALLS = setOf("novel", "page", "chapter")

private val WITH_BODY = setOf("POST", "PUT", "PATCH")

private val lenient = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

/** A form can ask a single address for several pages. Only the same request can recover a lost one. */
private data class PageRequest(val url: HttpUrl, val method: String = "GET", val body: ByteString? = null)

/** The octets of an answer, until each of its [readers] took them. */
private class Page(val octets: ByteArray, val charset: String) {
    var readers = 1
}

/** The `fetch` of a program and its browser, and what the site refused in the call that runs. */
internal class PluginNetwork(
    private val host: PluginHost,
    private val round: PluginRound,
    private val reading: CoroutineDispatcher = Dispatchers.IO,
) {
    private val pages = HashMap<Int, Page>()
    private var last = 0

    /** A dropped request or a server error stays lost until the same request succeeds on a retry. */
    private val lost = LinkedHashMap<PageRequest, IOException>()
    private var refused: SiteException? = null

    fun begin() {
        pages.clear()
        lost.clear()
        refused = null
    }

    /**
     * The [answer] to [call], unless the site is why it is empty, as a program often hides; a missing page is not that.
     * A shorter list would delete chapters, and an error message would replace the text of a chapter.
     */
    fun orRefusal(call: PluginCall, answer: PluginAnswer): PluginAnswer {
        val missing = lost.values.lastOrNull()
        val refusal = missing ?: refused?.takeIf { it.failure != SiteFailure.NOT_FOUND }
        val isHidden = answer.isEmpty || missing != null && call.operation in CHAPTER_CALLS

        if (isHidden && refusal != null) throw refusal

        return answer
    }

    /**
     * Why the call ended on [error]: a site out of reach or its check come first, as the program only knows that its
     * request failed; the code of an answer says more than an error of the engine; else the words of the author.
     */
    fun reasonOf(error: ProgramException): Exception =
        lost.values.lastOrNull() ?: refused?.takeIf { error.raised }
            ?: ExtensionException(error.message.orEmpty(), error)

    @OptIn(ExperimentalUnsignedTypes::class)
    fun bind(js: QuickJs) {
        js.asyncFunction("__fetch") { args -> round.waitFor { fetch(request(args)) } }
        js.asyncFunction("__browse") { (address, options) ->
            round.waitFor { browse(addressOf(address), lenient.decodeFromString(options.toString())) }
        }

        js.function("__text") { args -> read(args) { it.octets.decode(it.charset) } }
        js.function("__body") { args -> read(args) { it.octets.asUByteArray() } }
        js.function("__keep") { args -> pages.getValue(args.first().toString().toInt()).readers++ >= 0 }
    }

    private fun <T> read(args: Array<Any?>, content: (Page) -> T): T {
        val key = args.first().toString().toInt()
        val page = pages.getValue(key)

        if (--page.readers == 0) pages.remove(key)

        return content(page)
    }

    private suspend fun fetch(request: Request): String {
        val body = request.body?.let { Buffer().also(it::writeTo).readByteString() }
        val page = PageRequest(request.url, request.method, body)

        return reaching(page) {
            val (response, octets) = host.client.callThroughChecks(request, host.checks, reading) {
                it to it.body.bytes()
            }

            record(page, if (response.isSuccessful) null else response.failure())

            answer(response, octets)
        }
    }

    private suspend fun browse(address: HttpUrl, options: BrowseOptions): String {
        val page = PageRequest(address)

        return reaching(page) {
            val result = host.browser.openThroughChecks(address, options, host.checks)

            record(page, null)

            Json.encodeToString(result)
        }
    }

    private suspend fun reaching(page: PageRequest, block: suspend () -> String): String = try {
        block()
    } catch (error: IOException) {
        record(page, error)

        throw error
    }

    private fun record(page: PageRequest, error: IOException?) {
        when {
            error == null -> lost.remove(page)
            error is HttpException && error.code < HTTP_INTERNAL_ERROR -> refused = error
            else -> lost[page] = error
        }
    }

    private fun answer(response: Response, octets: ByteArray): String {
        val key = ++last

        val charset = response.body.contentType()?.charset()?.name() ?: Charsets.UTF_8.name()

        pages[key] = Page(octets, charset)

        return buildJsonObject {
            put("page", key)
            put("url", response.request.url.toString())
            put("status", response.code)
            put("statusText", response.message)
            put("redirected", response.priorResponse != null)
            put("headers", JsonArray(response.headers.map { (name, value) ->
                JsonArray(listOf(JsonPrimitive(name), JsonPrimitive(value)))
            }))
        }.toString()
    }
}

private fun addressOf(value: Any?): HttpUrl =
    value.toString().toHttpUrlOrNull() ?: throw IOException("$value is not an address")

private fun request(args: Array<Any?>): Request {
    val (address, method, headers, content) = args
    val sent = Headers.Builder()

    Json.decodeFromString<List<List<String>>>(headers.toString())
        .filter { (name) -> name !in MANAGED }
        .forEach { (name, value) -> sent[name] = value.filter { it in ' '..'~' || it == '\t' } }

    return Request.Builder().url(addressOf(address)).headers(sent.build())
        .method(method.toString(), bodyOf(method.toString(), content)).build()
}

private fun bodyOf(method: String, content: Any?): RequestBody? = when {
    content != null -> content.octets().toRequestBody()
    method in WITH_BODY -> ByteArray(0).toRequestBody()
    else -> null
}
