package com.novelrealm.mobile.core.data.outbox

import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.mobile.core.data.card.prints.delivery.withPrint
import com.novelrealm.mobile.core.data.communitypick.LinkedBook
import com.novelrealm.mobile.core.data.composer.PostDraft
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.WriteFate
import com.novelrealm.mobile.core.network.writeFate
import java.io.File

/**
 * What the sending of one post tells the outbox, for the account and the session that started it: the post then
 * changes in that account's queue only, and no request leaves once that session ended.
 */
internal interface OutboxTrack {
    /** True while the session that sent the post goes on: no request of it goes under another account. */
    fun holds(): Boolean

    fun phase(phase: OutboxPhase)

    /** The post now knows the server's id of one more image, which a retry or a restart does not upload again. */
    fun uploaded(draft: PostDraft)

    /** The server has the post; [post] is null when its answer could not be read. */
    fun published(post: SocialPostResponse?)

    /** The review of the post was already in the feed, shared from another device, and the post says nothing more. */
    fun alreadyShared()
}

/**
 * Sends one post: its images first, each kept once, then the card of its quote, then the server's ids of its book,
 * and the post under the key of its draft.
 */
internal class OutboxDelivery(
    private val draft: PostDraft,
    private val servers: OutboxServers,
    private val track: OutboxTrack,
) {
    private var shown: Float? = null

    suspend fun run() {
        val uploaded = upload(draft)?.takeIf { track.holds() } ?: return

        val book = uploaded.book?.takeIf { uploaded.card == null && it.localNovelId > 0 }
        val link = book?.let { servers.steps.links(it.localNovelId, it.veilingChapterId) }

        if (link != null && link.book == null) {
            return track.phase(OutboxPhase.Failed(PostFailure.Unlinked(link.standing)))
        }

        if (track.holds()) publish(uploaded, link?.book)
    }

    private suspend fun send(post: PostDraft, link: LinkedBook?): ApiResult<SocialPostResponse> {
        val card = post.card
        val print = card?.print ?: return servers.publications.publishPost(post.key, post.request(link))

        if (print.id == null) progress(0f)

        return servers.steps.cards.withPrint(card.quoteId, print) { ready ->
            val prepared = post.copy(card = card.copy(print = ready))

            if (ready != print) {
                progress(1f)
                track.uploaded(prepared)
            }

            if (track.holds()) servers.publications.publishPost(post.key, prepared.request())
            else ApiResult.Error(null, "Session ended")
        }
    }

    /** The server drops an image that no post took within a day: the files kept here then go once more. */
    private suspend fun publish(post: PostDraft, link: LinkedBook?) {
        val first = send(post, link)

        if (first !is ApiResult.Error || first.reason != "IMAGE_EXPIRED") return settle(first)

        val renewed = post.withoutUploads()

        track.uploaded(renewed)

        val uploaded = upload(renewed)?.takeIf { track.holds() } ?: return

        settle(servers.publications.publishPost(uploaded.key, uploaded.request(link)))
    }

    private fun settle(result: ApiResult<SocialPostResponse>) {
        val fate = result.writeFate

        when (result) {
            is ApiResult.Success -> track.published(result.data)
            is ApiResult.Error -> when {
                fate == WriteFate.Delivered -> track.published(null)
                result.reason == "REVIEW_ALREADY_POSTED" && draft.text.isBlank() -> track.alreadyShared()
                else -> track.phase(OutboxPhase.Failed(PostFailure.Request(result)))
            }
        }
    }

    /** The post with every image on the server, or null once an upload failed or the session ended. */
    private suspend fun upload(post: PostDraft): PostDraft? {
        var current = post
        val waiting = post.images.filter { it.mediaId == null }
        val total = waiting.sumOf { File(it.path).length() }.coerceAtLeast(1)
        var done = 0L

        if (waiting.isNotEmpty()) progress(0f)

        for ((index, image) in post.images.withIndex()) {
            if (image.mediaId != null) continue

            val upload = if (track.holds()) {
                servers.composer.upload(image) { sent -> progress((done + sent).toFloat() / total) }
            } else null

            if (upload !is ApiResult.Success) {
                if (upload is ApiResult.Error) track.phase(OutboxPhase.Failed(PostFailure.Request(upload)))

                return null
            }

            done += File(image.path).length()
            current = current.copy(images = current.images.toMutableList().apply {
                set(index, image.copy(mediaId = upload.data.id))
            })

            track.uploaded(current)
        }

        return current
    }

    /** Moves the bar by whole percents only, so that a fast network does not redraw the Fil for every chunk. */
    private fun progress(fraction: Float) {
        val percent = (fraction.coerceIn(0f, 1f) * PERCENT).toInt() / PERCENT

        if (shown != percent) {
            shown = percent
            track.phase(OutboxPhase.Sending(percent))
        }
    }
}

private const val PERCENT = 100f
