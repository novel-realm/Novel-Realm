package com.novelrealm.mobile.core.data.anchor

import com.novelrealm.client.api.AnnotationAnchorApi
import com.novelrealm.client.model.AnnotationAnchorResponse
import com.novelrealm.mobile.core.data.catalog.RecentEntries
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The chapter being read and the two just left, which going back to opens without hashing them again. */
private const val REMEMBERED_CHAPTERS = 3

/**
 * The anchors of the chapters the reader holds, hashed from their text on [worker] once per text, and the anchor a
 * comment, a reaction or a quote was written with, which the server keeps for the reader to place on its own text.
 */
class AnchorRepository(
    private val annotationAnchorApi: AnnotationAnchorApi,
    private val worker: CoroutineDispatcher = Dispatchers.Default,
) {

    private val chapters = RecentEntries<Long, ChapterAnchors>(REMEMBERED_CHAPTERS)

    /**
     * The anchors a reader still holds in its state. A reader opened above another, from a profile or a quote, may
     * read enough chapters to drop the other's from [chapters], and nothing hashes it again on the way back to it.
     */
    private val held = ConcurrentHashMap<Long, WeakReference<ChapterAnchors>>()

    /** The anchors of [content], the text of [chapterId]: those in memory for this very text, or hashed now. */
    suspend fun anchorsOf(chapterId: Long, content: String): ChapterAnchors =
        cached(chapterId)?.takeIf { it.content == content }
            ?: withContext(worker) { ChapterAnchors(content) }.also { keep(chapterId, it) }

    /**
     * The anchors of the chapter as last hashed, for as long as a reader shows it; null when it never was, or once
     * enough others were since the last reader left it.
     */
    fun cached(chapterId: Long): ChapterAnchors? = chapters[chapterId] ?: held[chapterId]?.get()

    internal suspend fun <Row, Placed : Any> placeInChapter(
        anchors: ChapterAnchors,
        rows: List<Row>,
        place: ChapterAnchors.(Row) -> Placed?,
    ): List<Placed> = withContext(worker) { rows.mapNotNull { anchors.place(it) } }

    private fun keep(chapterId: Long, anchors: ChapterAnchors) {
        chapters.put(chapterId, anchors)
        held.values.removeAll { it.get() == null }
        held[chapterId] = WeakReference(anchors)
    }

    /**
     * The anchor of the annotation [annotationId] as the server keeps it. A comment whose passage lies past the
     * member's reading answers `ANNOTATION_SPOILER_HIDDEN` unless [reveal] says the member chose to see it.
     */
    suspend fun annotation(annotationId: Long, reveal: Boolean = false): ApiResult<AnnotationAnchorResponse> =
        safeApiCall { annotationAnchorApi.anchor(annotationId, reveal) }
}
