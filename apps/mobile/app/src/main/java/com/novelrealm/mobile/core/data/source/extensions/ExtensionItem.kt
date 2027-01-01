package com.novelrealm.mobile.core.data.source.extensions

import com.novelrealm.mobile.core.data.source.index.UnavailableExtension
import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon

/**
 * A site of the index as the list of extensions shows it. [unavailable] says why this build cannot read it, such as a
 * newer engine than it has; [adult] marks a site that holds adult novels, as Mihon's « 18+ »; [obsolete] marks a site
 * the member added that left the index, as Mihon's obsolete extension, which only its removal clears; [icon] is its
 * logo; [version] is the revision of its site file, Mihon's version name, unknown for a site the app cannot read.
 */
data class ExtensionItem(
    val key: String,
    val name: String,
    val language: String,
    val baseUrl: String? = null,
    val adult: Boolean = false,
    val unavailable: UnavailableExtension.Reason? = null,
    val obsolete: Boolean = false,
    val icon: SiteIcon? = null,
    val version: Int? = null,
)

/** Mihon's `Extensions`: the sites the member added, then the others of the enabled languages. */
data class Extensions(val added: List<ExtensionItem>, val available: List<ExtensionItem>)
