package com.novelrealm.mobile.core.data.release

import android.os.SystemClock
import com.novelrealm.client.api.ReleaseApi
import com.novelrealm.client.model.LatestReleaseResponse
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipFile
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration

private const val BUFFER_BYTES = 64 * 1024

/**
 * The releases of the app: the version installed, the one the server runs, and the download of its APK. The APK comes
 * from GitHub, through a client of its own that carries no session token: the token never leaves for another host
 * than the API.
 */
class ReleaseRepository(
    private val releaseApi: ReleaseApi,
    private val downloadClient: OkHttpClient,
    private val downloadDirectory: File,
    private val ioDispatcher: CoroutineDispatcher,
    /** The versionName of the app, such as 1.3.0, or "dev" for a development build. */
    val installedVersion: String,
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {

    companion object {
        /** FileProvider exposes this cache subdirectory to the package installer through update_files.xml. */
        const val DOWNLOAD_FOLDER = "updates"
    }

    /** When the server last answered, or null while it has not or once it failed to. */
    private var answeredAt: Long? = null

    suspend fun latest(): ApiResult<LatestReleaseResponse> = safeApiCall { releaseApi.latest() }
        .also { result -> answeredAt = clock().takeIf { result is ApiResult.Success } }

    /** True while the last answer of the server is younger than [age]. */
    fun answeredWithin(age: Duration): Boolean = answeredAt?.let { clock() - it < age.inWholeMilliseconds } == true

    /**
     * Downloads the APK of [version] into the download folder, which keeps no other file, and reports the share
     * received, from 0 to 1, when the server gives the length. A download that fails or is cancelled leaves no file;
     * one that finished is served again, as when Android closed the app before the update was installed.
     */
    suspend fun downloadApk(url: String, version: String, onProgress: (Float) -> Unit): ApiResult<File> =
        withContext(ioDispatcher) {
            val target = File(downloadDirectory, "novel-realm-$version.apk")
            val partial = File(downloadDirectory, "${target.name}.part")

            downloadDirectory.mkdirs()
            downloadDirectory.listFiles()?.filter { it != target }?.forEach(File::delete)

            if (target.isWhole()) return@withContext ApiResult.Success(target)

            try {
                val refusal = download(url, partial, onProgress)

                when {
                    refusal != null -> ApiResult.Error(refusal, "")
                    partial.renameTo(target) -> ApiResult.Success(target)
                    else -> ApiResult.Error(null, "The APK could not take its name")
                }
            } catch (error: IOException) {
                ApiResult.Error(null, error.message.orEmpty())
            } finally {
                partial.delete()
            }
        }

    /** An APK is a ZIP archive, read from the list at its end: a file cut or damaged since its download has none. */
    private fun File.isWhole(): Boolean = try {
        ZipFile(this).use { true }
    } catch (_: IOException) {
        false
    }

    /** Writes the body of [url] to [file]; answers the HTTP status of a failed answer, null on success. */
    private suspend fun download(url: String, file: File, onProgress: (Float) -> Unit): Int? {
        downloadClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return response.code

            val body = response.body

            body.byteStream().use { input ->
                file.outputStream().use { output -> copy(input, output, body.contentLength(), onProgress) }
            }
        }

        return null
    }

    /** Copies [input] to [output], reporting the share copied when [length] is known; stops once cancelled. */
    private suspend fun copy(input: InputStream, output: OutputStream, length: Long, onProgress: (Float) -> Unit) {
        val buffer = ByteArray(BUFFER_BYTES)
        var received = 0L
        var read = input.read(buffer)

        while (read >= 0) {
            coroutineContext.ensureActive()
            output.write(buffer, 0, read)
            received += read

            if (length > 0) onProgress(received.toFloat() / length)
            read = input.read(buffer)
        }
    }
}
