package com.novelrealm.mobile.core.data.composer

import android.net.Uri
import com.novelrealm.client.api.ComposerApi
import com.novelrealm.client.api.ProfileApi
import com.novelrealm.client.api.SocialMediaApi
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.client.model.QuoteResponse
import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.core.data.communitypick.CommunityPickRepository
import com.novelrealm.mobile.core.data.gifpicker.GifPicker
import com.novelrealm.mobile.core.data.passage.CardSource
import com.novelrealm.mobile.core.data.publication.PostEdits
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.safeApiCall
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.gifpicker.picker.GifPickerUiState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okio.Buffer
import okio.BufferedSink
import okio.source

/**
 * What the composer asks of the server: its suggestions, the rules, the images, and the member's own account, whose
 * face sits beside the field.
 */
class ComposerRepository(private val composer: ComposerApi, private val media: SocialMediaApi,
    private val profile: ProfileApi? = null, private val images: DraftImageEncoder? = null) {
    /** A picture of the gallery as the JPEG the draft keeps; null when it cannot be read. */
    suspend fun encodeImage(uri: Uri): DraftImage? = images?.encode(uri)

    suspend fun context() = safeApiCall { composer.context() }

    suspend fun me(): ApiResult<UserResponse>? = profile?.let { api -> safeApiCall { api.me() } }

    suspend fun acceptTerms() = safeApiCall { composer.acceptTerms() }

    /** Uploads [image], telling [sent] how many of its bytes have left so far. */
    suspend fun upload(image: DraftImage, sent: (Long) -> Unit = {}) = safeApiCall {
        val body = CountingBody(File(image.path), JPEG, sent)

        media.upload(MultipartBody.Part.createFormData("image", "image.jpg", body))
    }

    private companion object {
        val JPEG = "image/jpeg".toMediaType()
    }
}

internal class PostSources(
    private val books: CommunityPickRepository,
    val avatar: () -> AvatarIdentity,
    val suggest: suspend (String) -> ApiResult<List<MentionSuggestionResponse>>,
    val picker: (CoroutineScope, (GifPickerUiState) -> Unit) -> GifPicker,
    val edits: PostEdits,
    val card: suspend (QuoteResponse) -> CardSource,
) {
    suspend fun reviewOf(review: DraftReview): DraftReview {
        val novel = books.novelOfWork(review.serverNovelId) ?: return review

        return review.copy(title = novel.title, cover = novel.cover ?: review.cover,
            author = novel.author?.takeIf(String::isNotBlank) ?: review.author)
    }
}

/** A file sent in chunks, each one counted once it is on its way. */
private class CountingBody(private val file: File, private val type: MediaType, private val sent: (Long) -> Unit) :
    RequestBody() {
    override fun contentType() = type

    override fun contentLength() = file.length()

    override fun writeTo(sink: BufferedSink) {
        // The debug log copies the body into a buffer before the network writes it: only the network's write counts.
        val counted = sink !is Buffer
        var written = 0L

        file.source().use { source ->
            while (true) {
                val read = source.read(sink.buffer, CHUNK)

                if (read == -1L) break

                sink.flush()
                written += read

                if (counted) sent(written)
            }
        }
    }

    private companion object {
        const val CHUNK = 16 * 1024L
    }
}
