package com.novelrealm.mobile.core.data.synccover

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.mobile.core.data.cover.CoverCache
import com.novelrealm.mobile.core.data.syncprofile.ProfileDatabases
import java.io.File
import java.security.MessageDigest

private const val PENDING_SUFFIX = ".pending"
private const val HEX_RADIX = 16
private const val BYTE_MASK = 0xff
private const val JPEG_MARK = 0xFF.toByte()
private const val PNG_MARK = 0x89.toByte()
private const val WEBP_OFFSET = 8
private const val WEBP_MARK = "WEBP"

/** The largest image the server keeps as a custom cover. */
internal const val MAX_COVER_BYTES = 2 * 1024 * 1024

/** The most pixels of an image the server decodes, MAXIMUM_PIXELS of its ImageUploadValidator. */
internal const val MAX_COVER_PIXELS = 50_000_000L

/**
 * The images of the custom covers, named by the SHA-256 of their bytes (decision D12 B): the synced novel names its
 * cover by that hash, so that an image goes up once and every device of the member finds it by the hash it pulled.
 * They are the files of [CoverCache], which the image loader reads, and an image chosen on this device waits beside a
 * `.pending` marker until the server holds it. Kept by hash rather than by novel, the images are shared by the
 * profiles of the phone, and a cover two novels use is stored once.
 */
class CustomCovers(private val cache: CoverCache) {

    /** Stores [bytes] as a custom cover waiting for its upload, and returns the hash the novel names it by. */
    fun store(bytes: ByteArray): String {
        val sha256 = cache.setCustomCoverToCache(bytes.inputStream())

        waitForUpload(sha256)

        return sha256
    }

    /** The server does not hold [sha256], which goes up at the next upload. */
    fun waitForUpload(sha256: String) {
        marker(sha256).createNewFile()
    }

    /** The image of the cover [sha256], when this device holds it. */
    fun file(sha256: String): File? = cache.getCustomCoverFile(sha256)?.takeIf { isHash(sha256) && it.isFile }

    /** The covers chosen on this device that the server does not hold yet. */
    fun pending(): List<String> = cache.customCoverFolder.listFiles().orEmpty()
        .map { it.name }
        .filter { it.endsWith(PENDING_SUFFIX) }
        .map { it.removeSuffix(PENDING_SUFFIX) }
        .filter(::isHash)

    /** The server holds [sha256], or will never take it. */
    fun uploaded(sha256: String) {
        marker(sha256).delete()
    }

    /** Stores the image [bytes] another device uploaded, when they hash to [sha256]; false otherwise. */
    fun storeDownloaded(sha256: String, bytes: ByteArray): Boolean {
        if (sha256Of(bytes) != sha256) return false

        cache.setCustomCoverToCache(bytes.inputStream())

        return true
    }

    /** Deletes the image [sha256], which no novel names any more, and its marker. */
    fun forget(sha256: String) {
        uploaded(sha256)
        cache.deleteCustomCover(sha256)
    }

    /** Deletes the images no profile of this phone names, and their markers: those of an account erased. */
    suspend fun forgetUnnamed(databases: ProfileDatabases) {
        val named = databases.files.profiles().flatMapTo(HashSet()) { profile ->
            databases.read(profile) { sync_collectQueries.getCustomCovers().awaitAsList() }
        }

        cache.customCoverFolder.listFiles().orEmpty().filterNot { it.name.removeSuffix(PENDING_SUFFIX) in named }
            .forEach(File::delete)
    }

    private fun marker(sha256: String) = File(cache.customCoverFolder, sha256 + PENDING_SUFFIX)

    companion object {
        private val HASH = Regex("[0-9a-f]{64}")

        fun isHash(text: String): Boolean = HASH.matches(text)

        fun sha256Of(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { (it.toInt() and BYTE_MASK).toString(HEX_RADIX).padStart(2, '0') }

        /** The type of an image the server takes as a cover, JPEG, PNG or WebP, by its first bytes; null otherwise. */
        fun typeOf(bytes: ByteArray): String? = when {
            bytes.firstOrNull() == JPEG_MARK -> "image/jpeg"
            bytes.firstOrNull() == PNG_MARK -> "image/png"
            bytes.size > WEBP_OFFSET + WEBP_MARK.length &&
                String(bytes, WEBP_OFFSET, WEBP_MARK.length, Charsets.US_ASCII) == WEBP_MARK -> "image/webp"
            else -> null
        }

        /** Whether [bytes] have the size and the first bytes of a cover the server keeps as it is. */
        fun isSyncable(bytes: ByteArray): Boolean = bytes.size <= MAX_COVER_BYTES && typeOf(bytes) != null
    }
}
