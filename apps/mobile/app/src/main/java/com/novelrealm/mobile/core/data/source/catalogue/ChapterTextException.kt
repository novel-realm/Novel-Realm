package com.novelrealm.mobile.core.data.source.catalogue

import com.novelrealm.mobile.core.sitenetwork.sites.SiteException
import com.novelrealm.mobile.core.sitenetwork.sites.SiteFailure

/**
 * Why a source gives no text for a chapter, rather than an empty chapter: a reader shows the reason, and a download
 * tries again later. [url] is the address of the chapter on its site, which the WebView can open.
 */
sealed class ChapterTextException(url: String, message: String) : SiteException(url, message) {

    /** The site withholds the text, a premium, paid or time-limited chapter, or one for its signed-in readers. */
    class Locked(url: String) : ChapterTextException(url, "The chapter $url is locked on its site") {
        override val failure: SiteFailure get() = SiteFailure.LOCKED
    }

    /** The site answered without any text, or its page changed and the source no longer finds it. */
    class Missing(url: String) : ChapterTextException(url, "The chapter $url has no text on its site") {
        override val failure: SiteFailure get() = SiteFailure.NO_TEXT
    }

    /**
     * The page holds [length] characters of text and no image, under the least a chapter has: a challenge, a notice
     * that the chapter does not exist served with HTTP 200, or a page whose layout changed.
     */
    class TooShort(url: String, val length: Int) :
        ChapterTextException(url, "The chapter $url has only $length characters of text on its site")

    /** The chapter is pictures without text, which the reader does not show and the WebView does. */
    class ImagesOnly(url: String) : ChapterTextException(url, "The chapter $url is made of images on its site") {
        override val failure: SiteFailure get() = SiteFailure.IMAGES_ONLY
    }
}
