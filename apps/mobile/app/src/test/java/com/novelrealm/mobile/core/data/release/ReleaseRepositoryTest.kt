package com.novelrealm.mobile.core.data.release

import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.testing.ServerStub
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val APK_URL = "https://github.com/o/r/releases/download/v1.4.0/novel-realm-1.4.0.apk"
private const val NOT_FOUND = 404

class ReleaseRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun theApkIsWrittenUnderItsVersionAndReplacesAnEarlierDownload() = runTest {
        val directory = folder.newFolder("updates")
        directory.resolve("novel-realm-1.3.0.apk").writeText("old")

        val progress = mutableListOf<Float>()

        val result = repository(ServerStub("apk bytes"), directory).downloadApk(APK_URL, "1.4.0") { progress += it }

        val apk = (result as ApiResult.Success).data
        assertEquals("apk bytes", apk.readText())
        assertEquals(listOf("novel-realm-1.4.0.apk"), directory.list()?.toList())
        assertEquals(1f, progress.last())
    }

    @Test
    fun aDownloadThatFinishedIsServedAgainWithoutTheNetwork() = runTest {
        val directory = folder.newFolder("updates")
        val complete = archive()
        directory.resolve("novel-realm-1.4.0.apk").writeBytes(complete)
        directory.resolve("novel-realm-1.4.0.apk.part").writeText("cut")

        val result = repository(NotFound(), directory).downloadApk(APK_URL, "1.4.0") {}

        assertArrayEquals(complete, (result as ApiResult.Success).data.readBytes())
        assertEquals(listOf("novel-realm-1.4.0.apk"), directory.list()?.toList())
    }

    @Test
    fun aDamagedFileOfTheVersionIsDownloadedAgain() = runTest {
        val directory = folder.newFolder("updates")
        val complete = archive()
        directory.resolve("novel-realm-1.4.0.apk").writeBytes(complete.copyOf(complete.size / 2))

        val result = repository(ServerStub("apk bytes"), directory).downloadApk(APK_URL, "1.4.0") {}

        assertEquals("apk bytes", (result as ApiResult.Success).data.readText())
    }

    /** What an APK is to a reader of files: a ZIP archive, whose list of entries stands at its end. */
    private fun archive(): ByteArray = ByteArrayOutputStream().also { bytes ->
        ZipOutputStream(bytes).use { it.putNextEntry(ZipEntry("AndroidManifest.xml")) }
    }.toByteArray()

    @Test
    fun aFailedDownloadAnswersItsStatusAndLeavesNoFile() = runTest {
        val directory = folder.newFolder("updates")

        val result = repository(NotFound(), directory).downloadApk(APK_URL, "1.4.0") {}

        assertEquals(NOT_FOUND, (result as ApiResult.Error).code)
        assertEquals(emptyList<String>(), directory.list()?.toList())
    }

    private fun TestScope.repository(server: Interceptor, directory: java.io.File) = ReleaseRepository(
        releaseApi = FakeReleaseApi(),
        downloadClient = OkHttpClient.Builder().addInterceptor(server).build(),
        downloadDirectory = directory,
        ioDispatcher = StandardTestDispatcher(testScheduler),
        installedVersion = "1.3.0",
        clock = { 0L },
    )
}

/** Answers every request with a 404, as GitHub does for an asset that does not exist. */
private class NotFound : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response = Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(NOT_FOUND)
        .message("Not Found")
        .body("".toResponseBody())
        .build()
}
