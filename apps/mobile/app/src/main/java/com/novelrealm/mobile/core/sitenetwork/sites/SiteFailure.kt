package com.novelrealm.mobile.core.sitenetwork.sites

/**
 * What a failure of a site is for the member, whatever screen meets it: each [SiteException] names its own. Its [code]
 * rides in the reason of the errors the reader and the downloads keep.
 */
enum class SiteFailure(val code: String) {
    /** The site withholds the text: a premium or time-limited chapter, which the member may unlock on the site. */
    LOCKED("SITE_CHAPTER_LOCKED"),

    /** Cloudflare, or another check of the site such as Anubis, asks for what only the WebView can pass. */
    CHALLENGE("SITE_CHALLENGE"),

    /** The site asked the app to slow down for longer than one request waits. */
    RATE_LIMITED("SITE_RATE_LIMITED"),

    /** The site does not have the chapter. */
    NOT_FOUND("SITE_CHAPTER_NOT_FOUND"),

    /** The site answered, and the source found no text in its page, which the WebView may still show. */
    NO_TEXT("SITE_CHAPTER_NO_TEXT"),

    /** The chapter is made of images, which the reader of text does not show and the WebView does. */
    IMAGES_ONLY("SITE_CHAPTER_IMAGES_ONLY"),

    /** The site failed: an error status, or a page its source could not read. */
    DOWN("SITE_DOWN"),
}
