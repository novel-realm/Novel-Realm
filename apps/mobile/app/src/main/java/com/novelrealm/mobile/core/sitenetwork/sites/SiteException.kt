package com.novelrealm.mobile.core.sitenetwork.sites

import java.io.IOException
import kotlin.time.Duration
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * A request to a site that failed for a reason a screen can act on, rather than a bare HTTP code: the screen names
 * the site from [host] and opens [url] in the WebView when the member can solve it by hand. An [IOException], so that
 * OkHttp hands it to the caller of an asynchronous call too. The engine of the sources adds its own kinds.
 */
open class SiteException(val url: String, message: String, cause: Throwable? = null) : IOException(message, cause) {
    val host: String get() = url.toHttpUrlOrNull()?.host.orEmpty()

    /** The HTTP status the site answered, which the screen names as Mihon does; null when the failure is not one. */
    open val httpCode: Int? get() = null

    /** What this failure is for the member, the one sorting of the failures of a site. */
    open val failure: SiteFailure get() = SiteFailure.DOWN
}

/** A failure a source explains itself: a screen shows its message as it is, in the words of who wrote the source. */
open class WordedException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Cloudflare asks the member to tick a box or solve a puzzle: only the WebView screen can get past it. */
class CloudflareChallengeException(url: String) :
    SiteException(url, "Cloudflare asks for an interactive challenge on $url") {
    override val failure: SiteFailure get() = SiteFailure.CHALLENGE
}

/** The hidden WebView could not earn a Cloudflare clearance; the WebView screen may still get one by hand. */
class CloudflareSolveException(url: String, val reason: Reason, cause: Throwable? = null) :
    SiteException(url, "Failed to bypass Cloudflare on $url: $reason", cause) {
    override val failure: SiteFailure get() = SiteFailure.CHALLENGE

    enum class Reason {
        /** The challenge failed or did not clear within 30 seconds. */
        FAILED,

        /** As [FAILED], with a WebView older than the challenges support: an update of the WebView app may help. */
        WEBVIEW_OUTDATED,

        /** The device has no WebView to solve it in. */
        WEBVIEW_MISSING,
    }
}

/**
 * The site answers with a check that a browser passes on its own, such as the proof of work of Anubis, in place of the
 * page: the WebView screen passes it, and the cookie it earns goes to the cookies the app shares with the WebView.
 */
class BrowserCheckException(url: String) : SiteException(url, "The site asks for a browser check on $url") {
    override val failure: SiteFailure get() = SiteFailure.CHALLENGE
}

/** The site answered 429 more often than the app retries, or asked for a pause too long to wait for in a request. */
class SiteRateLimitedException(url: String, val retryAfter: Duration?) :
    SiteException(url, "Rate limited by ${url.toHttpUrlOrNull()?.host}, retry after $retryAfter") {
    override val failure: SiteFailure get() = SiteFailure.RATE_LIMITED
}
