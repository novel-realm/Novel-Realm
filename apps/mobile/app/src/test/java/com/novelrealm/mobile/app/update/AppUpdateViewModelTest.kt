package com.novelrealm.mobile.app.update

import androidx.lifecycle.viewModelScope
import com.novelrealm.mobile.core.data.release.FakeReleaseApi
import com.novelrealm.mobile.core.data.release.ReleaseRepository
import com.novelrealm.mobile.core.data.release.ReleaseStore
import com.novelrealm.mobile.core.data.release.release
import com.novelrealm.mobile.testing.InMemorySharedPreferences
import com.novelrealm.mobile.testing.MainDispatcherRule
import com.novelrealm.mobile.testing.ServerStub
import java.io.IOException
import java.net.HttpURLConnection.HTTP_OK
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppUpdateViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private val releaseApi = FakeReleaseApi().apply { onLatest = { release("1.4.0") } }
    private val preferences = InMemorySharedPreferences()
    private var now = 0L

    @Test
    fun theReleaseOfTheServerIsOfferedWhenItIsNewer() {
        val viewModel = viewModel(installedVersion = "1.3.0")

        assertEquals("1.4.0", viewModel.uiState.value.offer?.version)
    }

    @Test
    fun puttingOffHidesTheOfferAndKeepsItHiddenAtTheNextStart() {
        viewModel(installedVersion = "1.3.0").onAction(AppUpdateAction.Dismiss)

        assertNull(viewModel(installedVersion = "1.3.0").uiState.value.offer)
    }

    @Test
    fun aCheckOffersAgainAReleaseThatWasPutOff() {
        viewModel(installedVersion = "1.3.0").onAction(AppUpdateAction.Dismiss)

        val viewModel = viewModel(installedVersion = "1.3.0")

        viewModel.onAction(AppUpdateAction.Check)

        assertEquals("1.4.0", viewModel.uiState.value.offer?.version)
        assertEquals(UpdateCheck.IDLE, viewModel.uiState.value.check)
    }

    @Test
    fun theAnswerAtStartDoesNotHideWhatACheckFound() {
        ReleaseStore(preferences).dismiss("1.4.0")

        val startup = CompletableDeferred<Unit>()
        var calls = 0
        releaseApi.onLatest = {
            if (calls++ == 0) startup.await()
            release("1.4.0")
        }

        val viewModel = viewModel(installedVersion = "1.3.0")

        viewModel.onAction(AppUpdateAction.Check)
        startup.complete(Unit)

        assertEquals("1.4.0", viewModel.uiState.value.offer?.version)
    }

    @Test
    fun aCheckSaysTheAppIsUpToDateWhenNoReleaseIsNewer() {
        val viewModel = viewModel(installedVersion = "1.4.0")

        viewModel.onAction(AppUpdateAction.Check)

        assertNull(viewModel.uiState.value.offer)
        assertEquals(UpdateCheck.UP_TO_DATE, viewModel.uiState.value.check)
    }

    @Test
    fun aCheckThatCannotReachTheServerSaysSo() {
        val viewModel = viewModel(installedVersion = "1.3.0")
        releaseApi.onLatest = { throw IOException("offline") }

        viewModel.onAction(AppUpdateAction.Check)

        assertEquals(UpdateCheck.FAILED, viewModel.uiState.value.check)
    }

    @Test
    fun aDownloadedApkIsHandedToTheInstallerOnce() = runTest {
        val viewModel = viewModel(installedVersion = "1.3.0")

        viewModel.onAction(AppUpdateAction.Download)

        val downloaded = viewModel.uiState.first { it.download is UpdateDownload.Ready }
        assertEquals((downloaded.download as UpdateDownload.Ready).apkPath, downloaded.pendingInstall)
        viewModel.onAction(AppUpdateAction.InstallerOpened)
        assertNull(viewModel.uiState.value.pendingInstall)
    }

    @Test
    fun aReturnToTheAppChecksAgainAfterAFewHoursOnly() {
        val viewModel = viewModel(installedVersion = "1.4.0")
        releaseApi.onLatest = { release("1.5.0", minimumVersion = "1.5.0") }

        now += 1.hours.inWholeMilliseconds
        viewModel.onAction(AppUpdateAction.Returned)
        assertNull(viewModel.uiState.value.offer)

        now += 2.hours.inWholeMilliseconds
        viewModel.onAction(AppUpdateAction.Returned)
        assertEquals(true, viewModel.uiState.value.offer?.required)
    }

    @Test
    fun aReturnToTheAppChecksAgainAtOnceWhenTheLastCheckFailed() {
        releaseApi.onLatest = { throw IOException("offline") }

        val viewModel = viewModel(installedVersion = "1.3.0")

        assertEquals(UpdateCheck.IDLE, viewModel.uiState.value.check)
        releaseApi.onLatest = { release("1.4.0") }
        viewModel.onAction(AppUpdateAction.Returned)

        assertEquals("1.4.0", viewModel.uiState.value.offer?.version)
    }

    @Test
    fun aReturnToTheAppCorrectsTheStatusTheSettingsStillShow() {
        val viewModel = viewModel(installedVersion = "1.4.0")
        viewModel.onAction(AppUpdateAction.Check)
        assertEquals(UpdateCheck.UP_TO_DATE, viewModel.uiState.value.check)

        releaseApi.onLatest = { release("1.5.0") }
        viewModel.onAction(AppUpdateAction.Returned)

        assertEquals(UpdateCheck.IDLE, viewModel.uiState.value.check)
        assertEquals("1.5.0", viewModel.uiState.value.offer?.version)
    }

    @Test
    fun puttingOffStopsTheCheckThatWouldOfferTheReleaseAgain() {
        val viewModel = viewModel(installedVersion = "1.3.0")
        val answer = CompletableDeferred<Unit>()
        releaseApi.onLatest = {
            answer.await()
            release("1.4.0")
        }

        viewModel.onAction(AppUpdateAction.Check)
        viewModel.onAction(AppUpdateAction.Dismiss)
        answer.complete(Unit)

        assertNull(viewModel.uiState.value.offer)
        assertEquals(UpdateCheck.IDLE, viewModel.uiState.value.check)
    }

    @Test
    fun puttingOffStopsTheDownload() = runTest {
        val body = SlowBody()
        val worker = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
        val viewModel = viewModel("1.3.0", body, worker)

        viewModel.onAction(AppUpdateAction.Download)
        body.started.await()
        viewModel.onAction(AppUpdateAction.Dismiss)
        body.rest.countDown()
        viewModel.viewModelScope.coroutineContext.job.children.toList().joinAll()
        worker.close()

        assertEquals(AppUpdateUiState(), viewModel.uiState.value)
        assertEquals(emptyList<String>(), folder.root.resolve("updates").list()?.toList())
    }

    private fun viewModel(installedVersion: String, server: Interceptor = ServerStub("apk bytes"),
        io: CoroutineDispatcher = mainDispatcherRule.dispatcher) = AppUpdateViewModel(
        releaseRepository = ReleaseRepository(
            releaseApi = releaseApi,
            downloadClient = OkHttpClient.Builder().addInterceptor(server).build(),
            downloadDirectory = folder.root.resolve("updates"),
            ioDispatcher = io,
            installedVersion = installedVersion,
            clock = { now },
        ),
        releaseStore = ReleaseStore(preferences),
    ).also { it.onAction(AppUpdateAction.Returned) }
}

/** Sends the first bytes of an APK, then waits for [rest] before the others. */
private class SlowBody : Interceptor {
    val started = CompletableDeferred<Unit>()
    val rest = CountDownLatch(1)

    override fun intercept(chain: Interceptor.Chain): Response {
        val source = object : Source {
            private var parts = 0

            override fun read(sink: Buffer, byteCount: Long): Long {
                if (parts++ > 0) {
                    started.complete(Unit)
                    rest.await()
                }

                sink.writeUtf8("part")

                return "part".length.toLong()
            }

            override fun timeout() = Timeout.NONE

            override fun close() = Unit
        }

        return Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(HTTP_OK).message("OK")
            .body(source.buffer().asResponseBody()).build()
    }
}
