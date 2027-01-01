package com.novelrealm.mobile.core.data.extension.lnreader.host

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.function
import com.novelrealm.mobile.core.data.extension.manager.JsonFiles
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

private const val FILE = "storage.json"

@Serializable
private data class Kept(val site: String? = null, val items: Map<String, String> = emptyMap())

/**
 * What an extension keeps between its calls, its settings included: the items `modules.js` writes as LNReader does, a
 * text of JSON for each key, in a file of the [folder] of the extension; in memory alone without one. An update of the
 * extension leaves them.
 */
internal class PluginStorage(private var folder: File? = null) {

    private var kept: Kept? = null
    private var isDirty = false

    /** The address the program last gave to its site: that of a server of the reader is one of the settings. */
    var site: String?
        @Synchronized get() = read().site
        @Synchronized set(value) = change { it.copy(site = value) }

    /** What the program or the page of its settings stored under [key], whatever its date. */
    @Synchronized
    fun value(key: String): JsonElement? = try {
        read().items[key]?.let { Json.parseToJsonElement(it).jsonObject["value"] }
    } catch (_: SerializationException) {
        null
    }

    fun put(key: String, value: JsonElement) = set(key, JsonObject(mapOf("value" to value)).toString())

    /** Calls still running after an update or removal must never touch the next installation's file. */
    @Synchronized
    fun detach() {
        folder = null
    }

    /** Writes what changed while this installation still owns the folder. */
    @Synchronized
    fun save() {
        val directory = folder ?: return

        if (isDirty && directory.isDirectory) JsonFiles(directory).write(FILE, Kept.serializer(), read())

        isDirty = false
    }

    fun bind(js: QuickJs) {
        js.function("__storageGet") { args -> synchronized(this) { read().items[args.first().toString()] } }
        js.function("__storageKeys") { synchronized(this) { Json.encodeToString(read().items.keys.toList()) } }
        js.function("__storageSet") { (key, item) -> set(key.toString(), item.toString()) }
        js.function("__storageDelete") { args ->
            synchronized(this) { change { it.copy(items = it.items - args.first().toString()) } }
        }
    }

    @Synchronized
    private fun set(key: String, item: String) = change { it.copy(items = it.items + (key to item)) }

    private fun read(): Kept =
        kept ?: (folder?.let { JsonFiles(it).read(FILE, Kept.serializer()) } ?: Kept()).also { kept = it }

    private fun change(action: (Kept) -> Kept) {
        val before = read()

        kept = action(before)
        isDirty = isDirty || kept != before
    }
}
