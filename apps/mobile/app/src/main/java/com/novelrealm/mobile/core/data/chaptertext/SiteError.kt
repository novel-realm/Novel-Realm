package com.novelrealm.mobile.core.data.chaptertext

import com.novelrealm.mobile.core.network.ApiErrorKind
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.RETRY_AFTER_ARG
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.core.sitenetwork.sites.SiteRateLimitedException
import java.io.IOException
import kotlin.time.Duration

private const val URL_ARG = "url"
private const val WORDS_ARG = "words"

/** The failure of the site that rides in the reason of this error, null for a failure of the server or the network. */
val ApiResult.Error.siteFailure: SiteFailure? get() = SiteFailure.entries.firstOrNull { it.code == reason }

/** The page of the site where the member can see, or get past, what [siteFailure] says. */
val ApiResult.Error.siteUrl: String? get() = args[URL_ARG]

/** What the extension that reads the site says is wrong, in the words of its author; null for any other failure. */
val ApiResult.Error.siteWords: String? get() = args[WORDS_ARG]

/** The failure [failure] at the page [url] of the site; [detail] says more of it, for the logs. */
fun siteError(
    failure: SiteFailure,
    url: String?,
    detail: String? = null,
    retryAfter: Duration? = null,
): ApiResult.Error {
    val args = listOfNotNull(url?.let { URL_ARG to it }, retryAfter?.let { RETRY_AFTER_ARG to "${it.inWholeSeconds}" })
    val message = listOfNotNull(failure.code, detail).joinToString(": ")

    return ApiResult.Error(null, message, ApiErrorKind.Http, reason = failure.code, args = args.toMap())
}

/** The failure an extension puts in its own [words], at the page [url] of its site. */
internal fun extensionError(url: String?, words: String?): ApiResult.Error {
    val error = siteError(SiteFailure.DOWN, url, words)

    return if (words.isNullOrBlank()) error else error.copy(args = error.args + (WORDS_ARG to words))
}

/**
 * What a failure of a source says to the reader, [page] being the chapter on the site. A failure of the network that
 * the site did not cause, such as a lost connection, stays one: the reader then shows the device offline.
 */
internal fun IOException.toSiteError(page: String?): ApiResult.Error {
    if (this !is SiteException) return ApiResult.Error(null, message.orEmpty())

    return siteError(failure, page ?: url, message, (this as? SiteRateLimitedException)?.retryAfter)
}
