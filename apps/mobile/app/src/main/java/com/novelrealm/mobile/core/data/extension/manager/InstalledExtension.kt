package com.novelrealm.mobile.core.data.extension.manager

import com.novelrealm.mobile.core.data.extension.engine.ExtensionOffer
import com.novelrealm.mobile.core.data.source.online.HttpSource
import kotlinx.serialization.Serializable

/** An extension of a repository, under the fixed [name] of its source. */
data class ListedExtension(val name: String, val repository: String, val offer: ExtensionOffer)

/**
 * An extension on the phone: the [offer] it was installed from, the [file] that holds its code, and the [facts] its
 * engine keeps of it.
 */
@Serializable
data class InstalledExtension(
    val name: String,
    val repository: String,
    val format: String,
    val offer: ExtensionOffer,
    val file: String,
    val facts: String,
)

/** An installed extension with its [sources], or the [failure] that leaves it without any while the others go on. */
class LoadedExtension(val extension: InstalledExtension, val sources: List<HttpSource>, val failure: String? = null)

/** Where the installation or the update of an extension stands, Mihon's `InstallStep`. */
sealed interface InstallStep {
    data object Pending : InstallStep
    data object Downloading : InstallStep
    data object Installing : InstallStep

    /** A download can be tried again. A program that did not load also tells the member why. */
    data class Failed(val reason: String? = null) : InstallStep
}

/** The names of the extensions of [installed] whose repository offers a newer version among [listed]. */
internal fun updatesOf(listed: List<ListedExtension>, installed: List<LoadedExtension>): Set<String> {
    val versions = installed.associate { it.extension.name to it.extension.offer.version }

    return listed.filter { item -> versions[item.name]?.let { isNewer(item.offer.version, it) } == true }
        .map { it.name }.toSet()
}

private const val DECIMAL = 10

/** Whether [version] comes after [other], number by number: `1.10.0` after `1.9.2`. */
internal fun isNewer(version: String, other: String): Boolean {
    val numbers = listOf(version, other).map { text -> text.split('.').map { it.toIntOrNull(DECIMAL) ?: 0 } }
    val size = numbers.maxOf { it.size }

    return (0 until size).map { at -> numbers.map { it.getOrElse(at) { 0 } } }
        .firstOrNull { (new, old) -> new != old }?.let { (new, old) -> new > old } == true
}
