package com.novelrealm.mobile.core.data.likes

import com.novelrealm.client.api.PostLikeApi
import com.novelrealm.client.model.PageResponseLikerResponse
import com.novelrealm.mobile.core.database.write.KeyedLocks
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall

class LikesRepository(private val api: PostLikeApi, private val heartLocks: KeyedLocks<LikesTarget>) {

    /** Waits for the reader's own heart on [target]: the list read before it would contradict what they just tapped. */
    suspend fun page(target: LikesTarget, page: Int, reveal: Boolean): ApiResult<PageResponseLikerResponse> =
        heartLocks.withLock(target) {
            safeApiCall {
                when (target) {
                    is LikesTarget.Post -> api.ofPost(target.id, page, reveal = reveal)
                    is LikesTarget.Reply -> api.ofComment(target.id, page, reveal = reveal)
                }
            }
        }
}
