package com.novelrealm.mobile.core.sitenetwork.sites

import java.net.ProtocolException
import okhttp3.Interceptor
import okhttp3.Response

/** Where a development API answers: the phone itself, where `adb reverse` brings it, and the host of the emulator. */
private val DEVELOPMENT_HOSTS = setOf("localhost", "127.0.0.1", "10.0.2.2")

/**
 * Refuses a request that would travel in clear. The network security configuration, fixed when the app is built, lets
 * plain http reach any host, since an extension may read a site that has nothing else: every client that reads no such
 * site carries this interceptor instead, on its network side, where an address a server redirects to passes too. The
 * development API stays open, and [plainHosts] beside it.
 */
class HttpsOnlyInterceptor(private val plainHosts: Set<String> = emptySet()) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url

        // OkHttp tries no other route after a ProtocolException.
        if (!url.isHttps && url.host !in DEVELOPMENT_HOSTS && url.host !in plainHosts) {
            throw ProtocolException("Plain http refused for ${url.host}")
        }

        return chain.proceed(chain.request())
    }
}
