package com.novelrealm.mobile.core.data.card.store.files

import com.novelrealm.mobile.core.data.chaptercache.moveAtomically
import com.novelrealm.mobile.core.data.chaptercache.tempFile
import com.novelrealm.mobile.core.data.communitybook.bookRefJson
import com.novelrealm.mobile.core.data.composer.decoded
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import kotlinx.serialization.json.Json

internal val recipeJson = Json(bookRefJson) { encodeDefaults = true }

internal inline fun <reified T> File.record(): T? =
    if (isFile) decoded { recipeJson.decodeFromString<T>(readText()) } else null

internal inline fun <reified T> File.replace(value: T) {
    val bytes = recipeJson.encodeToString(value).toByteArray()

    atomicWrite { it.write(bytes) }
}

internal fun File.preserve() {
    if (isFile) moveAtomically(this, File(parentFile, "$name.${UUID.randomUUID()}.kept"))
}

internal fun File.atomicWrite(write: (OutputStream) -> Unit) {
    val parent = parentFile ?: throw IOException("Missing parent folder")
    parent.mkdirs()

    val temp = tempFile(parent, name)

    try {
        temp.outputStream().use {
            write(it)
            it.fd.sync()
        }

        moveAtomically(temp, this)
    } finally {
        temp.delete()
    }
}
