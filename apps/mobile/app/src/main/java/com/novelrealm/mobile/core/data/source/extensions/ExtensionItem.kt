package com.novelrealm.mobile.core.data.source.extensions

import com.novelrealm.mobile.core.data.extension.identity.isExtensionName
import com.novelrealm.mobile.core.data.extension.repos.ExtensionRepository
import com.novelrealm.mobile.core.data.source.definition.ContentRating
import com.novelrealm.mobile.core.data.source.index.UnavailableExtension
import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.data.source.siteicon.SiteIcon

/**
 * An extension as the list of extensions shows it: a site of the index of the app, or an extension of a [repository]
 * the member added. [unavailable] says why this build cannot read a site, such as a newer engine than it has, and
 * [failure] why the program of an extension does not start; [rating] says whether it holds adult novels, Mihon's
 * content warning; [filtered] marks an added one whose content the member does not allow; [obsolete] marks one the
 * member added that left its list, Mihon's obsolete extension; [icon] is its logo; [version] is the revision of a site
 * file, unknown for a site the app cannot read, or the version of an extension.
 */
data class ExtensionItem(
    val key: String,
    val name: String,
    val language: String,
    val baseUrl: String? = null,
    val rating: ContentRating = ContentRating.SAFE,
    val unavailable: UnavailableExtension.Reason? = null,
    val obsolete: Boolean = false,
    val filtered: Boolean = false,
    val icon: SiteIcon? = null,
    val version: String? = null,
    val repository: ExtensionRepository? = null,
    val failure: String? = null,
) {
    val sourceId: Long get() = HttpSource.generateId(key)

    /** Whether an added extension can be read: a site off the index has no file, an extension keeps its program. */
    val runs: Boolean
        get() = unavailable == null && failure == null && !filtered && (!obsolete || isExtensionName(key))
}

/** Mihon's `Extensions`: those with an update, the others the member added, then the rest of the enabled languages. */
data class Extensions(
    val updates: List<ExtensionItem> = emptyList(),
    val added: List<ExtensionItem> = emptyList(),
    val available: List<ExtensionItem> = emptyList(),
) {
    /** The extension the member added under [key]. */
    fun addedOne(key: String): ExtensionItem? = (updates + added).firstOrNull { it.key == key }
}
