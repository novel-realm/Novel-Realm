package com.novelrealm.mobile.core.data.chaptercache

import com.novelrealm.mobile.core.data.download.files.DownloadProvider
import java.io.File
import java.io.IOException

/**
 * The texts of the downloaded chapters, as the downloader writes them under [root]: one file per chapter, named by
 * [DownloadProvider], the text exactly as the site gave it. Every profile of the phone shares them, and none is tied to
 * an account. Reads block: callers run them on an IO dispatcher.
 */
class DownloadedTexts(private val root: File) {

    fun file(chapter: CachedChapter, novelUrl: String): File =
        File(File(File(root, chapter.familyKey), DownloadProvider.getNovelDirName(novelUrl)),
            DownloadProvider.getChapterFileName(chapter.url))

    fun isDownloaded(chapter: CachedChapter, novelUrl: String): Boolean = file(chapter, novelUrl).isFile

    /** The text of [chapter] of the novel at [novelUrl], or null when it is not downloaded or cannot be read. */
    fun read(chapter: CachedChapter, novelUrl: String): String? {
        val file = file(chapter, novelUrl)

        return try {
            file.takeIf { it.isFile }?.readText()
        } catch (_: IOException) {
            // Deleted since it was looked up: the chapter is read from elsewhere.
            null
        }
    }
}
