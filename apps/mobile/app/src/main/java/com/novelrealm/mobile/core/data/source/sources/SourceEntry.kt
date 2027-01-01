package com.novelrealm.mobile.core.data.source.sources

import com.novelrealm.mobile.core.data.source.catalogue.CatalogueSource
import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon

/**
 * A source as the list of sources shows it, Mihon's domain `Source`: [usedLast] marks the copy of the source used last
 * that heads the list, besides its place in its group, and [icon] is the logo of its site, when it has one.
 */
data class SourceEntry(
    val id: Long,
    val name: String,
    val lang: String,
    val supportsLatest: Boolean,
    val pinned: Boolean = false,
    val usedLast: Boolean = false,
    val icon: SiteIcon? = null,
)

/**
 * A source of an extension, Mihon's `ExtensionSourceItem`: [enabled] is false when the member hid it, and
 * [configurable] is true when it has settings of its own.
 */
data class ExtensionSource(val source: SourceEntry, val enabled: Boolean, val configurable: Boolean = false)

internal fun CatalogueSource.entry(pinned: Set<String>, icon: SiteIcon? = null) =
    SourceEntry(id, name, lang, supportsLatest, pinned = id.toString() in pinned, icon = icon)
