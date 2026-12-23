package com.novelrealm.mobile.core.data.anchor

import com.novelrealm.client.api.AnnotationAnchorApi
import com.novelrealm.client.model.AnnotationAnchorResponse
import com.novelrealm.client.model.PassageAnnotationKind
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/**
 * An [AnnotationAnchorApi] that answers through [onAnchor], which a test replaces, and keeps the annotations asked
 * for, and those asked for though they may be spoilers. A call no test set up fails as an unreachable network does,
 * which leaves the reader on the index of its route.
 */
class FakeAnnotationAnchorApi : AnnotationAnchorApi {

    val requested = mutableListOf<Long>()
    val revealed = mutableListOf<Long>()
    var onAnchor: suspend (Long) -> AnnotationAnchorResponse = { throw IOException("No anchor set up") }

    override suspend fun anchor(annotationId: Long, reveal: Boolean?): AnnotationAnchorResponse {
        requested += annotationId

        if (reveal == true) revealed += annotationId

        return onAnchor(annotationId)
    }
}

/** The anchor the server keeps of the comment [annotationId] of [chapterId], written as [anchor] says. */
fun annotationAnchor(annotationId: Long, chapterId: Long, anchor: StoredAnchor): AnnotationAnchorResponse =
    AnnotationAnchorResponse(
        annotationId = annotationId,
        blockCount = anchor.blockCount,
        blockIndex = anchor.blockIndex,
        chapterId = chapterId,
        excerpt = anchor.excerpt,
        kind = PassageAnnotationKind.COMMENT,
        nextHash = anchor.nextHash,
        novelId = 1,
        prevHash = anchor.previousHash,
        rangeHash = anchor.rangeHash,
        textHash = anchor.textHash,
        chapterRef = null,
        novelRef = null,
    )

/** The error the server answers with [status] and the code [reason]. */
fun refusal(status: Int, reason: String): HttpException = HttpException(Response.error<Unit>(status,
    """{"code":"$reason","message":"Refused"}""".toResponseBody("application/json".toMediaType())))
