package com.novelrealm.mobile.core.data.account

import com.novelrealm.client.api.ChapterMentionApi
import com.novelrealm.client.api.PassageMentionApi
import com.novelrealm.client.api.ProfileApi
import com.novelrealm.client.model.ChangePasswordRequest
import com.novelrealm.client.model.MentionSuggestionResponse
import com.novelrealm.client.model.UpdateProfileRequest
import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.core.data.preferences.OwnAvatarStore
import com.novelrealm.mobile.core.data.preferences.OwnBannerStore
import com.novelrealm.mobile.core.data.session.SessionScoped
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.network.dataOrNull
import com.novelrealm.mobile.core.network.safeApiCall
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

/** What the server accepts for a pseudo, measured without the spaces around it. */
internal val PSEUDO_LENGTH = 3..30

private const val BYTES_PER_MEGABYTE = 1024L * 1024L
private const val AVATAR_MAX_MEGABYTES = 2
private const val BANNER_MAX_MEGABYTES = 4

private const val IMAGE_PART_NAME = "file"
private const val IMAGE_FILE_NAME = "upload"
private const val ANY_IMAGE_TYPE = "image/*"

/** The profile images, each with the size limit the server sets for it. */
enum class ImageKind(val maxMegabytes: Int) {
    AVATAR(AVATAR_MAX_MEGABYTES),
    BANNER(BANNER_MAX_MEGABYTES),
    ;

    val maxBytes: Long get() = maxMegabytes * BYTES_PER_MEGABYTE
}

/**
 * The signed-in user's account, and the other users as the mentions suggest them.
 *
 * `PATCH /users/me` leaves an absent field as it is: an update sends only its own fields, the others being left out of
 * the body because they keep their default value.
 */
class UserRepository(
    private val profileApi: ProfileApi,
    private val chapterMentionApi: ChapterMentionApi,
    private val passageMentionApi: PassageMentionApi,
    private val ownBanner: OwnBannerStore? = null,
    private val ownAvatar: OwnAvatarStore? = null,
) : SessionScoped {

    private val reading = AtomicReference<CompletableDeferred<ApiResult<UserResponse>>?>(null)

    override fun onSessionEnded() {
        reading.getAndSet(null)?.complete(ApiResult.Error(null, "Session ended"))
    }

    /**
     * The account, as `GET /users/me` answers it. A read asked while another is under way waits for its answer instead
     * of sending its own: the start of a session may read the account from several places at once.
     */
    suspend fun getMe(): ApiResult<UserResponse> {
        val read = CompletableDeferred<ApiResult<UserResponse>>()
        val running = checkNotNull(reading.updateAndGet { it ?: read })

        if (running !== read) return awaitOrRetry(running, ::getMe)

        try {
            val result = safeApiCall { profileApi.me() }

            if (read.complete(result)) result.alsoOwnImages()

            return read.await()
        } finally {
            reading.compareAndSet(read, null)
            read.cancel()
        }
    }

    suspend fun syncLanguage(language: String) {
        val account = getMe().dataOrNull() ?: return

        if (account.language != language) safeApiCall { profileApi.updateMe(UpdateProfileRequest(language = language)) }
    }

    /**
     * Every answer that carries the account keeps its banner for the theme « À partir de la bannière », and its avatar
     * for the bar of the tabs.
     */
    private fun ApiResult<UserResponse>.alsoOwnImages(): ApiResult<UserResponse> = also { result ->
        if (result is ApiResult.Success) {
            val account = result.data

            ownBanner?.remember(account.id, account.bannerUrl)
            ownAvatar?.remember(account.id, account.pseudo, account.avatarUrl)
        }
    }

    suspend fun mentionSuggestions(place: MentionPlace, query: String): ApiResult<List<MentionSuggestionResponse>> =
        safeApiCall {
            when (place) {
                is MentionPlace.Chapter -> chapterMentionApi.suggest(place.chapterId, query, place.replyTo)
                is MentionPlace.Passage -> passageMentionApi.suggest(place.chapterId, place.blockIndex, query,
                    place.replyTo, place.anchor?.textHash, place.anchor?.previousHash, place.anchor?.nextHash)
            }
        }

    /** A null field is left unchanged by the server, and an empty bio erases it. */
    suspend fun updateProfile(pseudo: String?, bio: String?): ApiResult<UserResponse> =
        safeApiCall { profileApi.updateMe(UpdateProfileRequest(bio = bio, pseudo = pseudo)) }.alsoOwnImages()

    /**
     * The server reads the part named exactly `file` and recognises the format by its first bytes (JPEG, PNG or WebP
     * only), whatever the file name says.
     */
    suspend fun uploadImage(kind: ImageKind, bytes: ByteArray, mimeType: String?): ApiResult<UserResponse> {
        val part = imagePart(bytes, mimeType)

        return safeApiCall {
            when (kind) {
                ImageKind.AVATAR -> profileApi.uploadAvatar(part)
                ImageKind.BANNER -> profileApi.uploadBanner(part)
            }
        }.alsoOwnImages()
    }

    suspend fun deleteImage(kind: ImageKind): ApiResult<UserResponse> = safeApiCall {
        when (kind) {
            ImageKind.AVATAR -> profileApi.deleteAvatar()
            ImageKind.BANNER -> profileApi.deleteBanner()
        }
    }.alsoOwnImages()

    suspend fun changePassword(currentPassword: String, newPassword: String): ApiResult<Unit> {
        val request = ChangePasswordRequest(currentPassword = currentPassword, newPassword = newPassword)

        return safeApiCall { profileApi.changePassword(request) }
    }

    suspend fun deleteAccount(): ApiResult<Unit> = safeApiCall { profileApi.deleteMe() }
}

// The read of another caller that was cancelled leaves this one to read for itself, by [retry].
private suspend fun <T> awaitOrRetry(running: CompletableDeferred<T>, retry: suspend () -> T): T = try {
    running.await()
} catch (_: CancellationException) {
    currentCoroutineContext().ensureActive()
    retry()
}

private fun imagePart(bytes: ByteArray, mimeType: String?): MultipartBody.Part =
    MultipartBody.Part.createFormData(
        name = IMAGE_PART_NAME,
        filename = IMAGE_FILE_NAME,
        body = bytes.toRequestBody((mimeType ?: ANY_IMAGE_TYPE).toMediaTypeOrNull()),
    )
