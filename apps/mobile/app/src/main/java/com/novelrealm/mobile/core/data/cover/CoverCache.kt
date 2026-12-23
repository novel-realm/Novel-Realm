// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, app/src/main/java/eu/kanade/tachiyomi/data/cache/CoverCache.kt and the
// cover helpers of app/src/main/java/eu/kanade/tachiyomi/util/MangaExtensions.kt (removeCovers).
// Modified for Novel Realm: manga renamed novel; a custom cover is named after the sha256 of its image, which the
// novel's user_cover column holds and the sync carries, rather than after the novel's id, which each profile's
// database numbers on its own; the name in the row tells whether there is one, so no listing of the folder is kept;
// a novel leaving the library keeps its custom cover, which the sync carries and an Undo brings back; the cache takes
// the folder of the app's files rather than the context, read when first used.
package com.novelrealm.mobile.core.data.cover

import com.novelrealm.mobile.core.data.novel.Novel
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest

private const val COVERS_DIR = "covers"
private const val CUSTOM_COVERS_DIR = "covers/custom"

/**
 * The covers of the library, kept apart from the image loader's cache so that they never leave it, each named after
 * the md5 of its address; and the custom covers the member chose, each named after the sha256 of its image.
 */
class CoverCache(root: () -> File) {

    private val root by lazy(root)

    private val cacheDir by lazy { folder(COVERS_DIR) }

    private val customCoverCacheDir by lazy { folder(CUSTOM_COVERS_DIR) }

    /** The file of the cover at [thumbnailUrl], null when the novel has no cover. */
    fun getCoverFile(thumbnailUrl: String?): File? = thumbnailUrl?.let { File(cacheDir, hashKeyForDisk(it)) }

    /** The folder of the custom covers, where the sync keeps beside them the marks of those it has yet to send. */
    internal val customCoverFolder: File get() = customCoverCacheDir

    /** The file of the custom cover whose image hashes to [hash], null when the novel has none. */
    fun getCustomCoverFile(hash: String?): File? = hash?.let { File(customCoverCacheDir, it) }

    fun hasCustomCover(novel: Novel): Boolean = getCustomCoverFile(novel.customCover)?.exists() == true

    /**
     * Saves [inputStream] as a custom cover, and returns the sha256 of its image: the name of its file, which the
     * novel's user_cover takes.
     */
    @Throws(IOException::class)
    fun setCustomCoverToCache(inputStream: InputStream): String {
        val partial = File.createTempFile("cover", ".tmp", customCoverCacheDir)
        val digest = MessageDigest.getInstance("SHA-256")

        try {
            DigestInputStream(inputStream, digest).use { input -> partial.outputStream().use { input.copyTo(it) } }

            val hash = digest.digest().toHex()
            val file = File(customCoverCacheDir, hash)

            if (!file.exists() && !partial.renameTo(file)) throw IOException("The cover could not be kept")

            return hash
        } finally {
            partial.delete()
        }
    }

    /** Deletes the cover files of [novel], its custom cover too when [deleteCustomCover]; returns how many went. */
    fun deleteFromCache(novel: Novel, deleteCustomCover: Boolean = false): Int {
        var deleted = 0

        getCoverFile(novel.thumbnailUrl)?.let { if (it.exists() && it.delete()) ++deleted }

        if (deleteCustomCover && deleteCustomCover(novel.customCover)) ++deleted

        return deleted
    }

    /** Deletes the custom cover whose image hashes to [hash]; whether a file went. */
    fun deleteCustomCover(hash: String?): Boolean = getCustomCoverFile(hash)?.let { it.exists() && it.delete() } == true

    /** Deletes every cover, the custom ones too. */
    fun clear() {
        cacheDir.deleteRecursively()
        customCoverCacheDir.mkdirs()
    }

    private fun folder(name: String): File = File(root, name).also { it.mkdirs() }
}

/** Mihon's removeCovers: a novel leaving the library leaves the file of its cover behind it. */
fun Novel.removeCovers(coverCache: CoverCache): Int = coverCache.deleteFromCache(this)

/** Mihon's DiskUtil.hashKeyForDisk: the md5 of [key], in hexadecimal. */
internal fun hashKeyForDisk(key: String): String =
    MessageDigest.getInstance("MD5").digest(key.toByteArray()).toHex()

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
