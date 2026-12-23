package com.novelrealm.mobile.core.data.source.index

import com.novelrealm.mobile.core.data.source.http.call
import com.novelrealm.mobile.core.data.source.http.getRequest
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_MODIFIED
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

private const val INDEX = "index.json"
private const val PREVIOUS_INDEX = "index.previous.json"
private const val ETAG = "index.etag"
private const val CHECKED = "index.checked"

/** As Mihon's check of its extensions: a launch asks for the index once a day at most. */
private val CHECK_INTERVAL_MILLIS = TimeUnit.DAYS.toMillis(1)

/** What a refresh did with the index of [ExtensionIndexRepository.indexUrl]. */
enum class IndexRefresh {
    /** An index at least as new as the one at hand was adopted, with the files it changed. */
    UPDATED,

    /** The index has not changed since the last refresh, or it is older than the one at hand. */
    UNCHANGED,

    /** The index could not be downloaded or read: the catalog at hand stays. */
    FAILED,
}

/**
 * The themes and sites of the extensions: the index of [indexUrl], downloaded again only when its ETag changed, and of
 * its files only those whose sha256 the app does not have yet. Each file is checked against the sha256 of the index
 * before it is kept in [store]; offline, or for a file a refresh could not fetch, the copy the last complete index
 * names, or else the copy the APK of the [build] carries, stands in. The logos of the sites are fetched the same way,
 * but a logo that fails spoils nothing: the copy at hand stays, or the letter of the site, until a later refresh, even
 * one the index answers with a 304, fetches it. The client is that of the sites, never that of the API: the session of
 * the member never leaves for GitHub. Each refresh keeps the time it asked at, by [clock], so that a launch asks again
 * only a day later.
 */
class ExtensionIndexRepository(
    private val indexUrl: HttpUrl,
    private val client: OkHttpClient,
    private val store: ExtensionFileStore,
    private val build: AppBuild,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val bundled = build.bundled
    private val lock = Mutex()
    private val state = MutableStateFlow(ExtensionCatalog.EMPTY)

    /** Empty until [current] or [refresh] ran once. */
    val catalog: StateFlow<ExtensionCatalog> = state.asStateFlow()

    /**
     * The bytes of [icon], downloaded or else bundled, only when they are those its sha256 names; never from the
     * network, so that drawing a logo costs no request. It reads the disk: call it off the main thread.
     */
    fun iconBytes(icon: ExtensionIcon): ByteArray? = iconBytes(store, bundled, icon)

    /**
     * The catalog at hand, read from the files when nothing read it yet, as at a cold start. It takes no lock, which a
     * refresh holds while it asks the network: each file is checked by its sha256, and a catalog published meanwhile
     * stays.
     */
    suspend fun current(): ExtensionCatalog {
        if (state.value == ExtensionCatalog.EMPTY) withContext(ioDispatcher) {
            state.compareAndSet(ExtensionCatalog.EMPTY, readCatalog(store, build))
        }

        return state.value
    }

    /** Reads the catalog at hand, then the index of [indexUrl] and the files it changed, silently. */
    suspend fun refresh(): IndexRefresh = withContext(ioDispatcher) {
        lock.withLock {
            publish()
            askIndex()
        }
    }

    /**
     * Reads the catalog at hand, and [refresh]es it only when the last refresh asked more than a day ago, whatever
     * it got: UNCHANGED until then.
     */
    suspend fun refreshWhenDue(): IndexRefresh = withContext(ioDispatcher) {
        lock.withLock {
            publish()

            val checked = store.read(CHECKED)?.decodeToString()?.toLongOrNull()
            val due = checked == null || clock() - checked !in 0 until CHECK_INTERVAL_MILLIS

            if (due) askIndex() else IndexRefresh.UNCHANGED
        }
    }

    private suspend fun askIndex(): IndexRefresh {
        store.write(CHECKED, clock().toString().encodeToByteArray())

        val outcome = try {
            client.call(indexRequest(indexUrl, store), ensureSuccess = false).use { adopt(it) }
        } catch (_: IOException) {
            IndexRefresh.FAILED
        }

        val iconsArrived =
            outcome == IndexRefresh.UNCHANGED && downloadMissingIcons(localIndexes(store, bundled).newest())

        if (outcome == IndexRefresh.UPDATED || iconsArrived) publish()

        return outcome
    }

    private fun publish() {
        state.value = readCatalog(store, build)
    }

    private suspend fun adopt(response: Response): IndexRefresh = when {
        response.code == HTTP_NOT_MODIFIED -> IndexRefresh.UNCHANGED
        !response.isSuccessful -> IndexRefresh.FAILED
        else -> adoptIndex(response.body.bytes(), response.header("ETag"))
    }

    // An index older than the one at hand, which a stale mirror could serve, is ignored. Its ETag is kept only once
    // every file it names is at hand, so that a file that failed is fetched again at the next refresh; until then, the
    // last index whose files were all fetched stays beside it, to name the copies at hand of the files that failed.
    // The logos stay out of that count: a site reads well without one.
    private suspend fun adoptIndex(bytes: ByteArray, etag: String?): IndexRefresh {
        val newestRevision = localIndexes(store, bundled).newest()?.revision ?: 0
        val index = decodedOrNull(bytes)?.takeIf { it.revision >= newestRevision } ?: return IndexRefresh.UNCHANGED
        val missing = (index.themes + index.sites).filter { it.isMissing(store, bundled) }
        val complete = missing.map { download(it.path, it.sha256) }.all { it }

        downloadMissingIcons(index)

        keepPreviousIndex(store, complete)
        store.write(INDEX, bytes)

        if (complete && etag != null) store.write(ETAG, etag.encodeToByteArray()) else store.delete(ETAG)

        return IndexRefresh.UPDATED
    }

    // The ETag does not wait for the logos, so a logo that failed is asked for again at each refresh, a 304 included.
    private suspend fun downloadMissingIcons(index: ExtensionIndex?): Boolean =
        index?.sites.orEmpty().mapNotNull { it.icon }.distinct().filter { it.hasSafePath && iconBytes(it) == null }
            .map { download(it.path, it.sha256) }.any { it }

    /** Downloads the file at [path] of the folder and keeps it when its bytes are those [sha256] names. */
    private suspend fun download(path: String, sha256: String): Boolean {
        val url = indexUrl.resolve(path)
        val bytes = try {
            url?.let { client.call(getRequest(it)).use { response -> response.body.bytes() } }
        } catch (_: IOException) {
            null
        }

        return bytes?.takeIf { sha256Hex(it) == sha256 }?.also { store.write(path, it) } != null
    }
}

private fun List<ExtensionIndex>.newest(): ExtensionIndex? = maxByOrNull { it.revision }

private fun ExtensionEntry.isMissing(store: ExtensionFileStore, bundled: (String) -> ByteArray?): Boolean =
    minAppEngine <= AppEngine.VERSION && hasSafePath && verifiedBytes(store, bundled, path, sha256) == null

// The ETag is sent only with the index it came with: without it, a 304 would leave the app with nothing.
private fun indexRequest(indexUrl: HttpUrl, store: ExtensionFileStore): Request {
    val etag = store.read(ETAG)?.decodeToString()?.takeIf { store.read(INDEX) != null }

    return Request.Builder()
        .url(indexUrl)
        .cacheControl(CacheControl.FORCE_NETWORK)
        .apply { etag?.let { header("If-None-Match", it) } }
        .build()
}

// The index a refresh replaces stays beside the new one until a refresh fetches every file it names.
private fun keepPreviousIndex(store: ExtensionFileStore, complete: Boolean) {
    val current = store.read(INDEX)

    when {
        complete -> store.delete(PREVIOUS_INDEX)
        current != null && store.read(PREVIOUS_INDEX) == null -> store.write(PREVIOUS_INDEX, current)
    }
}

private fun localIndexes(store: ExtensionFileStore, bundled: (String) -> ByteArray?): List<ExtensionIndex> =
    listOfNotNull(store.read(INDEX), store.read(PREVIOUS_INDEX), bundled(INDEX)).mapNotNull(::decodedOrNull)

private fun readCatalog(store: ExtensionFileStore, build: AppBuild): ExtensionCatalog =
    assembleCatalog(localIndexes(store, build.bundled), { verifiedBytes(store, build.bundled, it.path, it.sha256) },
        build.reads) { iconBytes(store, build.bundled, it) != null }

private fun iconBytes(store: ExtensionFileStore, bundled: (String) -> ByteArray?, icon: ExtensionIcon): ByteArray? =
    icon.takeIf { it.hasSafePath }?.let { verifiedBytes(store, bundled, it.path, it.sha256) }

/** The bytes at [path], downloaded or else [bundled], only when they are those [sha256] names. */
private fun verifiedBytes(
    store: ExtensionFileStore,
    bundled: (String) -> ByteArray?,
    path: String,
    sha256: String,
): ByteArray? = sequenceOf(store::read, bundled).mapNotNull { it(path) }.firstOrNull { sha256Hex(it) == sha256 }

private fun decodedOrNull(bytes: ByteArray): ExtensionIndex? = try {
    ExtensionDecoder.index(bytes)
} catch (_: ExtensionFileException) {
    null
}
