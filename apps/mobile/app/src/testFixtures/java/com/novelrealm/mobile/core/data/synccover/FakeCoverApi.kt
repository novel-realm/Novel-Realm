package com.novelrealm.mobile.core.data.synccover

import com.novelrealm.client.api.SyncCoverApi
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import retrofit2.HttpException
import retrofit2.Response

/** The server's covers of one member: what was uploaded, by hash. No upload reaches it while it is [unreachable]. */
class FakeCoverApi : SyncCoverApi {
    val stored = mutableMapOf<String, ByteArray>()
    var unreachable = false

    override suspend fun download(sha256: String): ResponseBody =
        stored[sha256]?.toResponseBody("image/jpeg".toMediaType())
            ?: throw HttpException(Response.error<Unit>(HTTP_NOT_FOUND, ByteArray(0).toResponseBody()))

    override suspend fun upload(sha256: String, image: MultipartBody.Part) {
        if (unreachable) throw IOException("unreachable")

        stored[sha256] = Buffer().also { image.body.writeTo(it) }.readByteArray()
    }
}
