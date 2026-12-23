package com.novelrealm.mobile.feature.socialfeed.interaction

import com.novelrealm.client.model.SocialReplyRequest
import com.novelrealm.client.model.SocialReplyResponse
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.submission.DraftFormat
import com.novelrealm.mobile.core.data.submission.DraftRecovery
import com.novelrealm.mobile.core.data.submission.TextDraft
import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.CoroutineScope

/** The reply being written under a post, kept on the phone with the key of its submission until the server has it. */
internal class PostReplyDraft(folder: DraftFolder?, scope: CoroutineScope,
    private val posts: SocialPublicationRepository) {
    private val drafts = DraftRecovery(folder, scope,
        DraftFormat("post", TextDraft.serializer(), SocialReplyRequest.serializer()))

    fun resume(post: Long, restore: (String) -> Unit) {
        drafts.resume(post.toString()) { saved -> restore(saved.text) }
    }

    fun keep(post: Long, text: String) {
        drafts.keep(post.toString(), TextDraft(text))
    }

    suspend fun send(action: PostAction.Reply): ApiResult<SocialReplyResponse> {
        val request = SocialReplyRequest(action.body.trim())

        return drafts.send(action.id.toString(), request, TextDraft(action.body)) { key ->
            posts.replyToPost(action.id, action.reveal, request.body, key)
        }
    }
}
