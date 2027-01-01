package com.novelrealm.mobile.core.data.extension.manager

import com.novelrealm.mobile.core.data.extension.engine.ExtensionPlace
import com.novelrealm.mobile.core.data.source.index.sha256Hex
import java.io.File

private const val CARD = "extension.json"

/**
 * The extensions installed, a folder each under [root]: they are of the phone, like the apps it holds, whatever account
 * is open. The code of an extension has a file of its own at each version, and its card names it: writing the card is
 * the one move that puts an update in place, so that an update cut before it leaves the version it had. As the class of
 * an extension of Mihon stays loaded, the code replaced stays until the next start, for the sources already open.
 */
class ExtensionFiles(private val root: File) {
    private val files = JsonFiles(root)

    /** The extensions of the phone as the app starts, without the code their updates replaced or left unfinished. */
    fun installed(): List<InstalledExtension> = root.list().orEmpty().sorted()
        .mapNotNull { files.read("$it/$CARD", InstalledExtension.serializer()) }.onEach(::dropOtherCode)

    /** Puts [extension] in place with its [code]. */
    fun keep(extension: InstalledExtension, code: String): InstalledExtension {
        val bytes = code.encodeToByteArray()
        val kept = extension.copy(file = "code-${sha256Hex(bytes)}")

        files.store.write("${kept.name}/${kept.file}", bytes)
        files.write("${kept.name}/$CARD", InstalledExtension.serializer(), kept)

        return kept
    }

    private fun dropOtherCode(extension: InstalledExtension) = File(root, extension.name)
        .listFiles { file -> file.name.startsWith("code-") && file.name != extension.file }
        ?.forEach(File::delete)

    fun remove(name: String) {
        // Without its card an extension is no longer there, even if what follows is cut.
        files.store.delete("$name/$CARD")
        File(root, name).deleteRecursively()
    }

    fun placeOf(extension: InstalledExtension): ExtensionPlace {
        val folder = File(root, extension.name)

        return ExtensionPlace(extension.name, extension.offer, folder, File(folder, extension.file), extension.facts)
    }
}
