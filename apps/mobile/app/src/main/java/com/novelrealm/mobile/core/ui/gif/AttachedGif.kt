package com.novelrealm.mobile.core.ui.gif

import com.novelrealm.client.model.ChapterCommentResponse
import com.novelrealm.client.model.DirectMessageResponse
import com.novelrealm.client.model.GifResponse
import com.novelrealm.client.model.MemberCommentResponse
import com.novelrealm.client.model.PassageCommentResponse
import com.novelrealm.client.model.PostGifResponse

fun ChapterCommentResponse.attachedGif(): GifResponse? =
    attachedGif(gifUrl, gifPreviewUrl, gifId, gifWidth to gifHeight)

fun PassageCommentResponse.attachedGif(): GifResponse? =
    attachedGif(gifUrl, gifPreviewUrl, gifId, gifWidth to gifHeight)

fun PostGifResponse.attachedGif(): GifResponse = checkNotNull(attachedGif(url, previewUrl, id, width to height))

fun DirectMessageResponse.attachedGif(): GifResponse? =
    attachedGif(gifUrl, gifPreviewUrl, gifId, gifWidth to gifHeight)

/** A comment of a member's profile carries no key: the favourites cannot keep its GIF. */
fun MemberCommentResponse.attachedGif(): GifResponse? = attachedGif(gifUrl, gifPreviewUrl, null, null to null)

/**
 * The GIF attached to a message, as the picker gave it and the favourites keep it. The id is the server's key for the
 * favourites, blank for a GIF they cannot keep; a size of 0 is unknown, measured once the GIF loads.
 */
private fun attachedGif(url: String?, previewUrl: String?, id: String?, size: Pair<Int?, Int?>): GifResponse? =
    url?.let {
        GifResponse(height = size.second ?: 0, id = id.orEmpty(), previewUrl = previewUrl ?: url, url = url,
            width = size.first ?: 0)
    }
