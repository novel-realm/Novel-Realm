package com.novelrealm.mobile.core.ui.siteerror

import androidx.annotation.StringRes
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.core.sitenetwork.sites.WordedException
import java.io.IOException

/** What the reader and the notification of a download say of a chapter its site did not give. */
@get:StringRes
val SiteFailure.message: Int
    get() = when (this) {
        SiteFailure.LOCKED -> R.string.reader_site_locked_message
        SiteFailure.CHALLENGE -> R.string.error_site_cloudflare_message
        SiteFailure.RATE_LIMITED -> R.string.error_site_rate_limited_message
        SiteFailure.NOT_FOUND -> R.string.reader_site_not_found_message
        SiteFailure.NO_TEXT -> R.string.reader_site_no_text_message
        SiteFailure.IMAGES_ONLY -> R.string.reader_site_images_only_message
        SiteFailure.DOWN -> R.string.reader_site_down_message
    }

/**
 * What a screen says of a call to a site that failed: a check of the site and a pause are solved by the member, and an
 * HTTP status is named with the WebView to check the site in, as Mihon's ExceptionFormatter says it. An extension says
 * what is wrong in the words of its author.
 */
fun siteErrorText(error: Throwable): UiText = when (error) {
    is SiteException -> error.text()
    is WordedException -> error.words()?.let(UiText::Raw) ?: UiText.Resource(R.string.error_site_failed_message)
    is IOException -> UiText.Resource(R.string.error_site_connection_message)
    else -> UiText.Resource(R.string.error_site_failed_message)
}

private fun WordedException.words(): String? = message?.takeIf(String::isNotBlank)

private fun SiteException.text(): UiText = when (val failure = failure) {
    SiteFailure.CHALLENGE, SiteFailure.RATE_LIMITED -> UiText.Resource(failure.message)
    else -> httpCode?.let { UiText.Resource(R.string.error_site_http_message, listOf(it)) }
        ?: UiText.Resource(R.string.error_site_unreadable_message, listOf(host))
}
