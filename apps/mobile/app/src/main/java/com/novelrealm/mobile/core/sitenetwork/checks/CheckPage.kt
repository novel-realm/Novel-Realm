package com.novelrealm.mobile.core.sitenetwork.checks

/** The id of the script of Anubis, a proof of work the page asks of the browser. */
const val ANUBIS_CHECK_ID = "anubis_challenge"

/** What Mihon reads in a page to know a check of Cloudflare: its script and its footer. */
private val CLOUDFLARE_MARKERS = listOf("window._cf_chl_opt", "Ray ID is")

/** The titles of the checks LNReader knows: those of Cloudflare, in its languages, and those of other guards. */
private val CHECK_TITLES = setOf("just a moment...", "one moment...", "un instant...", "bot verification",
    "you are being redirected...", "redirecting...", "attention required! | cloudflare")

private val TITLE = Regex("<title[^>]*>([^<]*)</title>", RegexOption.IGNORE_CASE)
private val CLOUDFLARE = Regex("""\bcloudflare\b""", RegexOption.IGNORE_CASE)

/** Whether [html] is a check of Cloudflare. */
fun isCloudflarePage(html: String): Boolean = CLOUDFLARE_MARKERS.any { it in html }

/** Whether [html] is a check that a site shows in place of the page asked for: the one rule that tells. */
fun isCheckPage(html: String): Boolean {
    val title = TITLE.find(html)?.groupValues?.get(1)?.trim().orEmpty()

    return isCloudflarePage(html) || "id=\"$ANUBIS_CHECK_ID\"" in html || title.lowercase() in CHECK_TITLES ||
        CLOUDFLARE.containsMatchIn(title)
}
