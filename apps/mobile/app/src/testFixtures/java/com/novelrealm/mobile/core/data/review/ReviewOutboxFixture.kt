package com.novelrealm.mobile.core.data.review

import com.novelrealm.client.api.SocialPublicationApi
import com.novelrealm.client.model.CreateSocialPostRequest
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.composer.ComposerRepository
import com.novelrealm.mobile.core.data.composer.PostDraftStore
import com.novelrealm.mobile.core.data.outbox.OutboxServers
import com.novelrealm.mobile.core.data.outbox.PostOutboxRepository
import com.novelrealm.mobile.core.data.publication.SocialPublicationRepository
import com.novelrealm.mobile.core.data.publication.socialPost
import com.novelrealm.mobile.testing.unusedApi
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope

/** An outbox kept in [folder], whose server answers [publish] with the id of the post of a review. */
fun reviewOutbox(folder: File, dispatcher: CoroutineDispatcher,
    publish: suspend (key: String, review: Long?) -> Long): PostOutboxRepository {
    val server = object : SocialPublicationApi by unusedApi<SocialPublicationApi>() {
        override suspend fun publish(idempotencyKey: String, createSocialPostRequest: CreateSocialPostRequest):
            SocialPostResponse = socialPost(publish(idempotencyKey, createSocialPostRequest.reviewId))
    }

    val publications = SocialPublicationRepository(unusedApi(), unusedApi(), server, unusedApi(), unusedApi())

    return PostOutboxRepository(CoroutineScope(dispatcher), PostDraftStore(folder, { "7" }, "outbox"),
        OutboxServers(ComposerRepository(unusedApi(), unusedApi()), publications), io = dispatcher)
}
