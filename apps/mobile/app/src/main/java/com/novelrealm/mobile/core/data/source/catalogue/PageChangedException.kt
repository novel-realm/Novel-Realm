package com.novelrealm.mobile.core.data.source.catalogue

import com.novelrealm.mobile.core.sitenetwork.sites.SiteException

/**
 * A page of the site at [url] lacks [what] its source reads, such as the title of a novel: the site changed its HTML.
 * A new revision of its file fixes a source of a theme without an update of the app; one written in Kotlin needs it.
 */
class PageChangedException(url: String, val what: String, cause: Throwable? = null) :
    SiteException(url, "The page $url has no $what where its source looks for it", cause)
