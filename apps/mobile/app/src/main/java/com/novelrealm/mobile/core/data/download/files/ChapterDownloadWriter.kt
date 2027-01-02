// Copyright 2015 Javier Tomás
// Copyright 2024 Mihon Open Source Project
//
// Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except in compliance with
// the License. You may obtain a copy of the License at http://www.apache.org/licenses/LICENSE-2.0
// Unless required by applicable law or agreed to in writing, software distributed under the License is distributed on
// an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the License for the
// specific language governing permissions and limitations under the License.
//
// Ported from mihonapp/mihon at 6770b88, downloadChapter, downloadImage and isDownloadSuccessful of
// app/src/main/java/eu/kanade/tachiyomi/data/download/Downloader.kt.
// Modified for Novel Realm: a chapter is the one text its source returns, stored exactly as returned (the passage
// hashes depend on it) in a .tmp file renamed once whole and checked; the attempts follow DownloadRetry.kt, and a wait
// longer than a run waits through holds the chapter and its site until it ends instead of failing it.
package com.novelrealm.mobile.core.data.download.files

import com.novelrealm.mobile.core.data.chaptertext.toSiteError
import com.novelrealm.mobile.core.data.download.queue.Download
import com.novelrealm.mobile.core.data.download.queue.DownloadError
import com.novelrealm.mobile.core.data.download.queue.DownloadNotifierBridge
import com.novelrealm.mobile.core.data.download.queue.DownloadProblem
import com.novelrealm.mobile.core.data.novellookup.toSChapter
import com.novelrealm.mobile.core.data.source.catalogue.sourceResult
import com.novelrealm.mobile.core.sitenetwork.checks.Unattended
import java.io.File
import java.io.IOException
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.withContext

/** Where a chapter is written, and what is told when it fails. */
class DownloadTargets(
    val provider: DownloadProvider,
    val cache: DownloadCache,
    val space: DownloadSpaceCheck,
)

/** Downloads one chapter: its folder, the room for it, its text from the site, then the file and the cache. */
class ChapterDownloadWriter(
    private val targets: DownloadTargets,
    private val notifier: DownloadNotifierBridge,
    private val io: CoroutineContext,
    private val now: () -> Long = System::currentTimeMillis,
) {

    suspend fun downloadChapter(download: Download) {
        val novelDir = targets.provider.getNovelDir(download.novel).getOrNull()

        when {
            novelDir == null -> fail(download, DownloadProblem.NO_FOLDER)
            !withContext(io) { targets.space.hasRoom(novelDir) } -> fail(download, DownloadProblem.NO_SPACE)
            else -> writeChapter(download, novelDir)
        }
    }

    private suspend fun writeChapter(download: Download, novelDir: File) {
        val target = File(novelDir, DownloadProvider.getChapterFileName(download.chapter.url))

        // Being stopped after the file is moved into place but before it is indexed leaves a whole chapter on disk
        // that is still queued, and downloading it again would write it twice.
        if (withContext(io) { target.isFile }) {
            finish(download, target)

            return
        }

        download.status = Download.State.DOWNLOADING
        notifier.onProgressChange(download)

        sourceResult {
            write(target, withContext(Unattended) { fetchText(download) })
            finish(download, target)
        }.onFailure {
            // The site may answer a run stopped meanwhile, whose chapter stays as the stop left it
            currentCoroutineContext().ensureActive()
            onFailure(download, it)
        }
    }

    private suspend fun finish(download: Download, target: File) {
        withContext(io) { File(target.path + DownloadProvider.TMP_SUFFIX).delete() }
        targets.cache.addChapter(target)
        download.waitsUntil = Download.NO_WAIT
        download.progress = Download.COMPLETE
        download.status = Download.State.DOWNLOADED
        notifier.onProgressChange(download)
    }

    /** The text of the chapter, tried again as [retryDelay] says; a long wait the site asked for ends the attempts. */
    private suspend fun fetchText(download: Download): String = flow {
        emit(download.source.getChapterText(download.chapter.toSChapter()))
    }.retryWhen { cause, attempt ->
        val wait = (cause as? IOException)?.let { retryDelay(it.toSiteError(null), attempt.toInt()) }
            ?.takeIf { attempt + 1 < MAX_ATTEMPTS }

        when {
            wait == null -> false
            wait <= LONGEST_WAIT_IN_RUN -> {
                delay(wait)
                true
            }
            else -> {
                // Held once: a site that asks again after its pause fails the chapter, rather than holding it forever
                if (download.waitsUntil == Download.NO_WAIT) download.waitsUntil = now() + wait.inWholeMilliseconds

                false
            }
        }
    }.first()

    private suspend fun write(target: File, text: String) = withContext(io) {
        val bytes = text.encodeToByteArray()
        val partial = File(target.path + DownloadProvider.TMP_SUFFIX)

        partial.writeBytes(bytes)

        if (partial.length() != bytes.size.toLong() || !partial.renameTo(target)) {
            partial.delete()

            throw IOException("Cannot write ${target.name}")
        }
    }

    private fun onFailure(download: Download, error: Throwable) {
        if (download.waitsUntil > now()) {
            download.status = Download.State.QUEUE

            return
        }

        download.failure = (error as? IOException)?.toSiteError(null)?.reason
        fail(download, if (download.failure != null) DownloadProblem.SITE else DownloadProblem.UNKNOWN, error.message)
    }

    private fun fail(download: Download, problem: DownloadProblem, detail: String? = null) {
        download.status = Download.State.ERROR
        notifier.onError(DownloadError(problem, download, detail))
    }
}
