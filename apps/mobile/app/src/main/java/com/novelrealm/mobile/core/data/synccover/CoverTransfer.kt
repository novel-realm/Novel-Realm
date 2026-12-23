package com.novelrealm.mobile.core.data.synccover

import app.cash.sqldelight.async.coroutines.awaitAsList
import com.novelrealm.client.api.SyncCoverApi
import com.novelrealm.mobile.core.database.profile.DatabaseHandler
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.isTransient
import com.novelrealm.mobile.core.network.safeApiCall
import kotlin.coroutines.CoroutineContext
import kotlin.time.Clock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

private const val IMAGE_PART = "image"
private const val UNKNOWN_TYPE = "application/octet-stream"

/** The images of the custom covers to and from the server: up those chosen here, down those another device chose. */
class CoverTransfer(
    private val api: SyncCoverApi,
    private val covers: CustomCovers,
    private val handler: DatabaseHandler,
    private val io: CoroutineContext,
    private val clock: Clock = Clock.System,
) {

    /** Whether an image the open profile names waits for its upload. */
    suspend fun hasPending(): Boolean = pending().isNotEmpty()

    /** Sends the covers waiting; false when one must go again later. */
    suspend fun upload(): Boolean = withContext(io) {
        pending().all { sha256 -> uploadOne(sha256) }
    }

    /** The images that wait while the server has their novel: a novel that waits too counts for its cover. */
    suspend fun countLeftBehind(): Int =
        pending().intersect(handler.await { sync_collectQueries.getSentCustomCovers().awaitAsList() }.toSet()).size

    /** The server lost the images it held: those the profile names and this device keeps go up again. */
    suspend fun sendAgain() {
        val named = named()

        withContext(io) { named.filter { covers.file(it) != null }.forEach(covers::waitForUpload) }
    }

    // The folder is of the phone: an image the open profile does not name waits for the account that chose it
    private suspend fun pending(): List<String> {
        val waiting = withContext(io) { covers.pending() }

        return if (waiting.isEmpty()) waiting else waiting.intersect(named().toSet()).toList()
    }

    private suspend fun named(): List<String> = handler.await { sync_collectQueries.getCustomCovers().awaitAsList() }

    /**
     * Fetches the images the profile names and this device lacks; one that fails comes at the next sync. The novels
     * that name an image that arrived take a new cover time, as Mihon's awaitUpdateCoverLastModified, so that the image
     * loader draws it in place of the site's cover it drew meanwhile.
     */
    suspend fun downloadMissing() {
        val missing = named().filter { CustomCovers.isHash(it) && covers.file(it) == null }

        val arrived = withContext(io) {
            missing.filter { sha256 ->
                val bytes = safeApiCall { api.download(sha256).use { it.bytes() } }

                bytes is ApiResult.Success && covers.storeDownloaded(sha256, bytes.data)
            }
        }

        if (arrived.isEmpty()) return

        val now = clock.now()

        handler.write { arrived.forEach { database.novelQueries.touchCustomCover(now, it) } }
    }

    private suspend fun uploadOne(sha256: String): Boolean {
        val failed = covers.file(sha256)?.let { file ->
            val bytes = file.readBytes()
            val part = MultipartBody.Part.createFormData(IMAGE_PART, sha256, bytes.toRequestBody(mediaTypeOf(bytes)))
            val result = safeApiCall { api.upload(sha256, part) }

            result is ApiResult.Error && result.isTransient
        } ?: false

        if (!failed) covers.uploaded(sha256)

        return !failed
    }

    private fun mediaTypeOf(bytes: ByteArray) = (CustomCovers.typeOf(bytes) ?: UNKNOWN_TYPE).toMediaType()
}
