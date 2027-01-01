package com.novelrealm.mobile.di

import android.util.Log
import com.novelrealm.mobile.BuildConfig
import com.novelrealm.mobile.core.data.messages.MessageFolderConverter
import com.novelrealm.mobile.core.data.messages.MessageUuidSerializer
import com.novelrealm.mobile.core.data.quotecreation.QuoteCreations
import com.novelrealm.mobile.core.data.session.SessionStore
import com.novelrealm.mobile.core.data.sheetreport.DecimalNumberSerializer
import com.novelrealm.mobile.core.data.session.TokenStore
import com.novelrealm.mobile.core.network.AuthInterceptor
import com.novelrealm.mobile.core.network.CacheFallbackInterceptor
import com.novelrealm.mobile.core.network.LanguageInterceptor
import com.novelrealm.mobile.core.network.UncaughtExceptionInterceptor
import com.novelrealm.mobile.core.sitenetwork.sites.HttpsOnlyInterceptor
import java.io.File
import java.io.IOException
import java.math.BigDecimal
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.modules.SerializersModule
import okhttp3.Cache
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

private const val JSON_MEDIA_TYPE = "application/json"

/** `adb shell setprop log.tag.NovelRealmHttp DEBUG`, then a restart of the app, logs the bodies of a debug build. */
private const val BODY_LOG_TAG = "NovelRealmHttp"

/** As Mihon's network cache: the chapters arrive compressed, so a few hundred of them fit. */
private const val HTTP_CACHE_BYTES = 5L * 1024 * 1024

/** As Mihon's image loader: a few images fetch and fewer decode at once, rather than a thread for each. */
private const val PARALLEL_IMAGE_FETCHES = 8
private const val PARALLEL_IMAGE_DECODES = 3

/** Above the 25 s between two heartbeats of a live stream, so that only a dead connection times out. */
private const val LIVE_READ_TIMEOUT_SECONDS = 60L

internal class AppNetwork(
    private val tokenStore: TokenStore,
    private val sessionStore: SessionStore,
    private val cacheDirectory: File,
    private val beforeGated: Interceptor? = null,
    private val bodyLogRequested: () -> Boolean = { Log.isLoggable(BODY_LOG_TAG, Log.DEBUG) },
) {
    val json: Json by lazy {
        Json {
            ignoreUnknownKeys = true
            isLenient = true
            serializersModule = SerializersModule {
                contextual(UUID::class, MessageUuidSerializer)
                contextual(BigDecimal::class, DecimalNumberSerializer)
            }
        }
    }

    // OkHttp allows 5 calls at once to a host by default, and a screen such as the novel page starts eight: the others
    // waited for a free slot, a whole round trip more on the network of a real phone. The whole API sits on one host.
    // Every client of the app derives from this one, so that the API, its images and the downloads share one pool of
    // connections and one set of threads, and none of them ever speaks plain http but to a development API.
    private val transport: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = maxRequests })
            .addNetworkInterceptor(HttpsOnlyInterceptor(plainApiHosts(BuildConfig.DEBUG, BuildConfig.BASE_URL)))
            .build()
    }

    // The API lets its clients keep the chapters and the page of a novel on condition that they revalidate them by
    // their ETag: reopening a chapter, or the list of a long novel, then costs a 304 rather than the body, and offline
    // the kept answer stands in for the server's. Every other answer is `no-store`.
    private val okHttpClient: OkHttpClient by lazy {
        transport.newBuilder()
            .cache(Cache(File(cacheDirectory, "network_cache"), HTTP_CACHE_BYTES))
            .addInterceptor(UncaughtExceptionInterceptor())
            .apply { beforeGated?.let(::addInterceptor) }
            .addInterceptor(LanguageInterceptor())
            .addInterceptor(
                AuthInterceptor(
                    readToken = tokenStore::getToken,
                    adoptToken = tokenStore::adoptToken,
                    onUnauthorized = sessionStore::onUnauthorized,
                ),
            )
            .addInterceptor(CacheFallbackInterceptor())
            .addInterceptor(QuoteCreations)
            .addInterceptor(HttpLoggingInterceptor().apply {
                level = httpLoggingLevel(BuildConfig.DEBUG, bodyLogRequested())
            })
            .build()
    }

    // Without the authentication interceptor, so that the session token never leaves for another host than the API:
    // the APK of an update comes from GitHub, and the images also come from the sources of the novels and the GIFs.
    val downloadClient: OkHttpClient get() = transport

    // The client of the API without its logging, which would buffer a stream whole, waiting for an end never coming,
    // nor its cache, which would copy every event of a stream to the disk.
    val liveClient: OkHttpClient by lazy {
        okHttpClient.newBuilder()
            .apply { interceptors().removeAll { it is HttpLoggingInterceptor || it is CacheFallbackInterceptor } }
            .cache(null)
            .readTimeout(LIVE_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }

    val imageFetches: CoroutineDispatcher by lazy { Dispatchers.IO.limitedParallelism(PARALLEL_IMAGE_FETCHES) }

    val imageDecodes: CoroutineDispatcher by lazy { Dispatchers.IO.limitedParallelism(PARALLEL_IMAGE_DECODES) }

    // Check the owner after authentication. A queued upload may otherwise pick up the next session's token.
    fun cards(current: () -> Boolean): Retrofit {
        val client = okHttpClient.newBuilder().addInterceptor { chain ->
            if (!current()) throw IOException("Card session ended")

            chain.proceed(chain.request())
        }.build()

        return retrofit.newBuilder().client(client).build()
    }

    val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(MessageFolderConverter)
            .addConverterFactory(json.asConverterFactory(JSON_MEDIA_TYPE.toMediaType()))
            .build()
    }
}

/** The host of the API a debug build is made for, which may be at a LAN address in plain http; none in a release. */
internal fun plainApiHosts(debug: Boolean, baseUrl: String): Set<String> =
    if (debug) setOf(baseUrl.toHttpUrl().host) else emptySet()

/**
 * A debug build logs one line per call: its bodies, the 420 KB chapter list of a long novel among them, took longer to
 * write to logcat than to download, and the timings of a debug build were no longer those of the release.
 */
internal fun httpLoggingLevel(debug: Boolean, bodyRequested: Boolean): HttpLoggingInterceptor.Level = when {
    !debug -> HttpLoggingInterceptor.Level.NONE
    bodyRequested -> HttpLoggingInterceptor.Level.BODY
    else -> HttpLoggingInterceptor.Level.BASIC
}
