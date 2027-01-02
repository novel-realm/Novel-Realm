package com.novelrealm.mobile.feature.reader.failure

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Public
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.chaptertext.siteFailure
import com.novelrealm.mobile.core.data.chaptertext.siteUrl
import com.novelrealm.mobile.core.data.chaptertext.siteWords
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import com.novelrealm.mobile.core.ui.siteerror.message

/**
 * Why the site of the chapter's edition gave no text, the page of the chapter there, which the WebView opens, and the
 * [words] of the extension that reads the site when it says itself what is wrong.
 */
data class ReaderSiteFailure(val failure: SiteFailure, val url: String?, val words: String? = null)

/** The failure of the site [this] carries, null for a failure of the server or of the network. */
fun ApiResult.Error.readerSiteFailure(): ReaderSiteFailure? =
    siteFailure?.let { ReaderSiteFailure(it, siteUrl, siteWords) }

/**
 * What the reader says when the site of the chapter gave no text, as Mihon's reader error: why, a retry, and the page
 * of the chapter in the WebView, where the member can pass a check, sign in or see the site for themself.
 */
@Composable
fun siteFailureMessage(
    failure: ReaderSiteFailure,
    retry: NrMessageActionSpec,
    onOpenWebView: (String) -> Unit,
): NrMessage {
    val webView = failure.url?.let { url ->
        NrMessageActionSpec(stringResource(R.string.reader_site_open_webview_label), { onOpenWebView(url) },
            icon = Icons.Outlined.Public)
    }

    val message = failure.words ?: stringResource(failure.failure.message)

    return NrMessage(stringResource(failure.failure.title), message, retry, webView)
}

@get:StringRes
private val SiteFailure.title: Int
    get() = when (this) {
        SiteFailure.LOCKED -> R.string.reader_site_locked_title
        SiteFailure.CHALLENGE -> R.string.reader_site_challenge_title
        SiteFailure.RATE_LIMITED -> R.string.reader_site_rate_limited_title
        SiteFailure.NOT_FOUND -> R.string.reader_site_not_found_title
        SiteFailure.NO_TEXT -> R.string.reader_site_no_text_title
        SiteFailure.IMAGES_ONLY -> R.string.reader_site_images_only_title
        SiteFailure.DOWN -> R.string.reader_site_down_title
    }
