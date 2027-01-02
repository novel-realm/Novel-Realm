package com.novelrealm.mobile.core.data.source.index

import android.content.res.AssetManager
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The files of the extensions downloaded last, kept under [directory] at the paths the index gives them. A write
 * replaces a file whole or not at all, so that a refresh cut short never leaves half a file.
 */
class ExtensionFileStore(private val directory: File) {

    fun read(path: String): ByteArray? = try {
        File(directory, path).takeIf { it.isFile }?.readBytes()
    } catch (_: IOException) {
        null
    }

    fun write(path: String, bytes: ByteArray) {
        val target = File(directory, path)
        val parent = checkNotNull(target.parentFile)

        parent.mkdirs()

        val temporary = File.createTempFile("ext", ".part", parent)

        try {
            temporary.writeBytes(bytes)
            Files.move(
                temporary.toPath(),
                target.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE,
            )
        } finally {
            temporary.delete()
        }
    }

    fun delete(path: String) {
        File(directory, path).delete()
    }
}

/** The files of the extensions the APK carries, read from its assets; null for a path it lacks. */
fun bundledExtensions(assets: AssetManager): (String) -> ByteArray? = { path ->
    try {
        assets.open(path).use { it.readBytes() }
    } catch (_: IOException) {
        null
    }
}
