// Harvested from Novel Realm's main, core/data/download/ChapterFetcher.kt (retryDelay, waitsUntil): Mihon's downloader
// waits 2, 4 then 8 seconds between the attempts at a page and has no rule for a site that asks the app to wait.
package com.novelrealm.mobile.core.data.download.files

import com.novelrealm.mobile.core.data.chaptertext.siteFailure
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.retryAfter
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The attempts at a chapter's text in one run, as Mihon's three attempts at an image. */
const val MAX_ATTEMPTS = 3

/** The longest a run waits between two attempts, as Mihon's last wait: a longer one holds the chapter's site. */
val LONGEST_WAIT_IN_RUN: Duration = 8.seconds

/**
 * How long to wait before the next attempt at a chapter whose text failed with [error] after [attempts] attempts:
 * 2, 4 then 8 seconds, and at least as long as the site asked. Null when no attempt can help: the chapter is locked,
 * gone, without text, made of images, or behind a check only the member can pass.
 */
fun retryDelay(error: ApiResult.Error, attempts: Int): Duration? {
    val backoff = (2L shl attempts).seconds

    return when (error.siteFailure) {
        SiteFailure.LOCKED, SiteFailure.NOT_FOUND, SiteFailure.NO_TEXT, SiteFailure.IMAGES_ONLY,
        SiteFailure.CHALLENGE -> null
        SiteFailure.RATE_LIMITED -> maxOf(backoff, error.retryAfter ?: Duration.ZERO)
        SiteFailure.DOWN, null -> backoff
    }
}
