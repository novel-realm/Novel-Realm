package com.novelrealm.mobile.core.data.extension.engine

import com.novelrealm.mobile.core.data.source.online.HttpSource
import com.novelrealm.mobile.core.sitenetwork.sites.WordedException
import java.io.File

/**
 * What is wrong with an extension: its file is not what its list says, its program fails as it starts, or it ends a
 * call on an error of its own, in the words of its author.
 */
class ExtensionException(message: String, cause: Throwable? = null) : WordedException(message, cause)

/** An extension on the phone, for its engine: its fixed [name], its [folder], and what [ExtensionEngine.open] keeps. */
class ExtensionPlace(val name: String, val offer: ExtensionOffer, val folder: File, val code: File, val facts: String)

/**
 * What runs the extensions of one format. A provider comes with its format, its engine and its own tools, and the rest
 * of the app knows none of them: the manager installs through this door, and the screens see only the sources it gives.
 */
interface ExtensionEngine {

    val format: String

    /** The extensions of a [list], as a repository answers it; null when the list is of another format. */
    fun read(list: String): List<ExtensionOffer>?

    /**
     * Runs [code] once before it takes the place of the installed version, and gives what the engine wants to know of
     * it at each start without running it again, such as its settings and its filters.
     *
     * @throws ExtensionException when it is not the extension [offer] promises, or does not start
     */
    suspend fun open(offer: ExtensionOffer, code: String): String

    /** The sources of an installed extension, whose key is its fixed name. Nothing runs before the first call. */
    fun sources(place: ExtensionPlace): List<HttpSource>

    /** Forgets what runs of the extension [name], replaced or removed. */
    fun release(name: String)
}
