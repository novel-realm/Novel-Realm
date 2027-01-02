package com.novelrealm.mobile.core.data.source.registry

import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.index.ExtensionCatalog
import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon

/**
 * What the app knows of a source beside what the source says of itself: the [key] the account and the server know it
 * by, the [family] its novels are stored under, which only the language variants of a site of the app share, and its
 * logo. A [personal] source reads a server of the reader: its novels are never told to the community.
 */
data class SourceCard(
    val key: String,
    val family: String,
    val rating: ContentRating,
    val icon: SiteIcon?,
    val personal: Boolean = false,
)

/**
 * A source as the database of each profile keeps it, so that a novel still names its site without its extension. One
 * that is not [installed] is an extension a repository lists and nobody added here, or that fails to load.
 */
data class SourceRow(
    val key: String,
    val family: String,
    val name: String,
    val language: String,
    val installed: Boolean = true,
)

/** The sites of the catalog, each with its family. */
fun ExtensionCatalog.rows(): List<SourceRow> = sites.map { SourceRow(it.key, familyOf(it.key), it.name, it.language) }
