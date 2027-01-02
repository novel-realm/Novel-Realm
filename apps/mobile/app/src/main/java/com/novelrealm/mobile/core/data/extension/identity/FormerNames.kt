package com.novelrealm.mobile.core.data.extension.identity

/** Each name an author gave an extension later, and the first one it had here. No author has changed one so far. */
private val RENAMED = emptyMap<String, String>()

/**
 * The register of the names one extension had. An author may change the id of an extension, as LNReader's `rulate`
 * became `rulate-api`: its source keeps the name it had first, so that no novel, no download and no account has to
 * move, and the names it had since lead to the same source.
 */
class FormerNames(private val firstNames: Map<String, String> = RENAMED) {

    /** The name the app keeps for the extension its repository now calls [name]. */
    fun kept(name: String): String = firstNames[name] ?: name

    /** Every name that leads to the extension kept under [name], this one included. */
    fun allOf(name: String): List<String> = listOf(name) + firstNames.filterValues { it == name }.keys
}
