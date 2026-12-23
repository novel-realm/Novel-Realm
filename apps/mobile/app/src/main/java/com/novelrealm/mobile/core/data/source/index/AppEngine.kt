package com.novelrealm.mobile.core.data.source.index

import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.definition.ThemeDefinition

/**
 * What this build of the app can read of the extensions. A file whose `schema` or `minAppEngine` is higher was
 * written for a newer app: it stays unavailable here rather than half read.
 */
object AppEngine {

    /** The shape of the index, theme and site files this build decodes. */
    const val FILE_SCHEMA = 1

    /** Raised with each release whose Kotlin the files may need, such as a new theme engine or a new site class. */
    const val VERSION = 2
}

/**
 * What this build of the app brings to the extensions: the files [bundled] in its APK, by their path, and whether it
 * [reads] a site with its theme, null for a site that follows none: a file may name a class or an engine that came
 * later without raising its `minAppEngine`.
 */
class AppBuild(
    val bundled: (String) -> ByteArray?,
    val reads: (SiteDefinition, ThemeDefinition?) -> Boolean,
)
