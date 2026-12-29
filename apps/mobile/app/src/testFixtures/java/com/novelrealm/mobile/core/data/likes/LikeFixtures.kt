package com.novelrealm.mobile.core.data.likes

import com.novelrealm.client.api.PostLikeApi
import com.novelrealm.client.model.LikerResponse
import com.novelrealm.client.model.PageResponseLikerResponse
import com.novelrealm.mobile.core.data.anchor.refusal
import java.io.IOException
import java.net.HttpURLConnection.HTTP_NOT_FOUND

fun liker(id: Long, pseudo: String = "Reader $id") =
    LikerResponse(avatarUrl = null, mine = false, pseudo = pseudo, userId = id)

class FakeLikeApi(var likers: List<LikerResponse> = emptyList(), private val pageSize: Int = 20) : PostLikeApi {
    data class Read(val target: LikesTarget, val page: Int, val reveal: Boolean)

    val reads = mutableListOf<Read>()
    var offline = false
    var removed = false

    override suspend fun ofPost(id: Long, page: Int?, size: Int?, reveal: Boolean?) =
        answer(LikesTarget.Post(id), page, reveal)

    override suspend fun ofComment(id: Long, page: Int?, size: Int?, reveal: Boolean?) =
        answer(LikesTarget.Reply(id), page, reveal)

    private fun answer(target: LikesTarget, asked: Int?, reveal: Boolean?): PageResponseLikerResponse {
        val page = asked ?: 0
        reads += Read(target, page, reveal == true)

        if (offline) throw IOException("offline")

        if (removed) throw refusal(HTTP_NOT_FOUND, "POST_NOT_FOUND")

        return PageResponseLikerResponse(likers.drop(page * pageSize).take(pageSize), page, pageSize,
            totalElements = likers.size.toLong(), totalPages = likers.chunked(pageSize).size)
    }
}
