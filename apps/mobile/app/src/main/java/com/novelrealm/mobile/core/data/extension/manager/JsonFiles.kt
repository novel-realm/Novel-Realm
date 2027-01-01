package com.novelrealm.mobile.core.data.extension.manager

import com.novelrealm.mobile.core.data.source.index.ExtensionFileStore
import java.io.File
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

private val json = Json { ignoreUnknownKeys = true }

/** Files under [root] that hold JSON, each replaced whole or not at all. One that cannot be read counts as absent. */
class JsonFiles(root: File) {
    val store = ExtensionFileStore(root)

    fun <T> read(path: String, serializer: KSerializer<T>): T? = try {
        store.read(path)?.let { json.decodeFromString(serializer, it.decodeToString()) }
    } catch (_: SerializationException) {
        null
    }

    fun <T> write(path: String, serializer: KSerializer<T>, value: T) =
        store.write(path, json.encodeToString(serializer, value).encodeToByteArray())
}
