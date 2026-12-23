package com.novelrealm.mobile.core.data.source.index

import com.novelrealm.mobile.core.data.source.definition.SiteDefinition
import com.novelrealm.mobile.core.data.source.definition.ThemeDefinition
import com.novelrealm.mobile.core.sitenetwork.sites.SiteUserAgent

/**
 * The themes and sites this build can use, and those it cannot, as the newest index at hand lists them, with the
 * [icons] of the sites by their key: only those whose bytes are at hand, so that a site without one shows its letter.
 * [families] gives the family of each site the index lists, its own key unless it is a variant of another site.
 */
data class ExtensionCatalog(
    val revision: Int,
    val userAgentChromeFloor: Int,
    val themes: List<ThemeDefinition>,
    val sites: List<SiteDefinition>,
    val unavailable: List<UnavailableExtension>,
    val icons: Map<String, ExtensionIcon> = emptyMap(),
    val families: Map<String, String> = emptyMap(),
) {
    fun familyOf(key: String): String = families[key] ?: key

    companion object {
        val EMPTY = ExtensionCatalog(0, SiteUserAgent.BUILT_IN_CHROME_FLOOR, emptyList(), emptyList(), emptyList())
    }
}

/** A theme or a site of the index this build cannot use, and why; [name] and [language] are those of the index. */
data class UnavailableExtension(val key: String, val name: String?, val language: String?, val reason: Reason) {

    enum class Reason {
        /**
         * The file needs a newer engine or a newer schema than this build has, or names a class or the engine of a
         * theme it lacks: an update of the app brings it.
         */
        NEEDS_NEWER_APP,

        /** The file is missing, differs from its sha256, or does not decode, or the theme it follows is so. */
        BROKEN,
    }
}

private sealed interface FileRead<out T> {
    val valueOrNull: T?
    val reasonOrNull: UnavailableExtension.Reason?

    data class Usable<T>(val value: T) : FileRead<T> {
        override val valueOrNull: T get() = value
        override val reasonOrNull: UnavailableExtension.Reason? get() = null
    }

    data class Unusable(val reason: UnavailableExtension.Reason) : FileRead<Nothing> {
        override val valueOrNull: Nothing? get() = null
        override val reasonOrNull: UnavailableExtension.Reason get() = reason
    }
}

/**
 * The catalog of [indexes], those downloaded last and the one of the APK: the newest names the files, and each file
 * comes from the newest index whose copy of it is usable, so that a file a refresh could not fetch, or that broke,
 * falls back to the copy the APK carries. A site is usable only with its theme, and when this build [reads] it.
 * [bytesOf] gives the bytes of an entry only when they match its sha256, and [hasIcon] tells whether the bytes of a
 * logo are at hand. A site the newest index lists without a logo has none, so that a logo taken down disappears; one
 * whose logo of the newest index is missing shows the newest copy at hand.
 */
internal fun assembleCatalog(
    indexes: List<ExtensionIndex>,
    bytesOf: (ExtensionEntry) -> ByteArray?,
    reads: (SiteDefinition, ThemeDefinition?) -> Boolean,
    hasIcon: (ExtensionIcon) -> Boolean,
): ExtensionCatalog {
    val byRevision = indexes.sortedByDescending { it.revision }
    val newest = byRevision.firstOrNull() ?: return ExtensionCatalog.EMPTY
    val themes = newest.themes.map { entry ->
        entry to readNewest(byRevision.mapNotNull { it.theme(entry.key) }) {
            read(it, bytesOf, ExtensionDecoder::theme)
        }
    }

    val themesByKey = themes.associate { (entry, theme) -> entry.key to theme }
    val sites = newest.sites.map { entry ->
        entry to readNewest(byRevision.mapNotNull { it.site(entry.key) }) {
            read(it, bytesOf, ExtensionDecoder::site).withTheme(themesByKey, reads)
        }
    }

    val icons = newest.sites.filter { it.icon != null }.mapNotNull { entry ->
        byRevision.mapNotNull { it.site(entry.key)?.icon }.firstOrNull { it.hasSafePath && hasIcon(it) }
            ?.let { entry.key to it }
    }

    return ExtensionCatalog(
        revision = newest.revision,
        userAgentChromeFloor = newest.userAgentChromeFloor,
        themes = themes.usable(),
        sites = sites.usable(),
        unavailable = themes.unusable() + sites.unusable(),
        icons = icons.toMap(),
        families = newest.sites.associate { it.key to it.family },
    )
}

private fun ExtensionIndex.theme(key: String): ExtensionEntry? = themes.firstOrNull { it.key == key }

private fun ExtensionIndex.site(key: String): ExtensionEntry? = sites.firstOrNull { it.key == key }

private fun <T> readNewest(candidates: List<ExtensionEntry>, read: (ExtensionEntry) -> FileRead<T>): FileRead<T> {
    val copies = candidates.map(read)

    return copies.firstOrNull { it is FileRead.Usable } ?: copies.first()
}

/** This site when its theme among [themes] is usable and the build [reads] both, or why it gives no source. */
private fun FileRead<SiteDefinition>.withTheme(
    themes: Map<String, FileRead<ThemeDefinition>>,
    reads: (SiteDefinition, ThemeDefinition?) -> Boolean,
): FileRead<SiteDefinition> {
    val site = valueOrNull ?: return this
    val theme = site.theme?.let { themes[it] ?: FileRead.Unusable(UnavailableExtension.Reason.BROKEN) }

    return when {
        theme is FileRead.Unusable -> theme
        reads(site, theme?.valueOrNull) -> this
        else -> FileRead.Unusable(UnavailableExtension.Reason.NEEDS_NEWER_APP)
    }
}

private fun <T> read(
    entry: ExtensionEntry,
    bytesOf: (ExtensionEntry) -> ByteArray?,
    decode: (ByteArray) -> T,
): FileRead<T> {
    val supported = entry.minAppEngine <= AppEngine.VERSION
    val bytes = if (supported && entry.hasSafePath) bytesOf(entry) else null

    return when {
        !supported -> FileRead.Unusable(UnavailableExtension.Reason.NEEDS_NEWER_APP)
        bytes == null -> FileRead.Unusable(UnavailableExtension.Reason.BROKEN)
        else -> decoded(bytes, decode)
    }
}

private fun <T> decoded(bytes: ByteArray, decode: (ByteArray) -> T): FileRead<T> = try {
    FileRead.Usable(decode(bytes))
} catch (_: ExtensionFileException.TooNew) {
    FileRead.Unusable(UnavailableExtension.Reason.NEEDS_NEWER_APP)
} catch (_: ExtensionFileException.Unreadable) {
    FileRead.Unusable(UnavailableExtension.Reason.BROKEN)
}

private fun <T> List<Pair<ExtensionEntry, FileRead<T>>>.usable(): List<T> = mapNotNull { (_, read) -> read.valueOrNull }

private fun List<Pair<ExtensionEntry, FileRead<*>>>.unusable(): List<UnavailableExtension> =
    mapNotNull { (entry, read) ->
        read.reasonOrNull?.let { UnavailableExtension(entry.key, entry.name, entry.language, it) }
    }
