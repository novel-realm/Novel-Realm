package com.novelrealm.mobile.feature.profile.edit

import com.novelrealm.client.model.UserResponse
import com.novelrealm.mobile.core.data.account.ImageKind
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import kotlinx.serialization.Serializable

internal const val PSEUDO_MIN_LENGTH = 3
internal const val PSEUDO_MAX_LENGTH = 30
internal const val PSEUDO_INPUT_LIMIT = 40
internal const val BIO_MAX_LENGTH = 280

/** An empty bio erases it on the server. */
data class ProfileDraft(val pseudo: String = "", val bio: String = "") {

    val pseudoLength: Int get() = pseudo.trim().length

    val pseudoError: UiText?
        get() = when {
            pseudoLength < PSEUDO_MIN_LENGTH -> UiText.Resource(R.string.profile_pseudo_min_length_error,
                listOf(PSEUDO_MIN_LENGTH))
            pseudoLength > PSEUDO_MAX_LENGTH -> UiText.Resource(R.string.profile_pseudo_max_length_error,
                listOf(PSEUDO_MAX_LENGTH))
            else -> null
        }
}

/** Leave untouched fields to the latest version of the account, even after an edit on another device. */
@Serializable
internal data class ProfileText(val pseudo: String?, val bio: String?) {
    fun applyTo(base: ProfileDraft) = ProfileDraft(pseudo ?: base.pseudo, bio ?: base.bio)

    fun pending(user: UserResponse): ProfileText? =
        ProfileText(pseudo?.takeUnless { it.trim() == user.pseudo },
            bio?.takeUnless { it.trim() == user.bio.orEmpty().trim() })
            .takeUnless { it.pseudo == null && it.bio == null }
}

/** An image change waiting for the save: the [image] to send, or none to remove the current picture. */
data class PendingImage(val image: PickedImage?)

/**
 * Nothing reaches the server before the save: [pending] holds the pictures picked or removed meanwhile. [error] says
 * why the last load, picture or save failed.
 */
data class EditProfileUiState(
    val user: UserResponse? = null,
    val draft: ProfileDraft = ProfileDraft(),
    val pending: Map<ImageKind, PendingImage> = emptyMap(),
    val isSaving: Boolean = false,
    val savedSuccessfully: Boolean = false,
    val error: UiText? = null,
    val pseudoError: UiText? = null,
    val bioError: UiText? = null,
) {
    internal val pendingText: ProfileText?
        get() = user?.let { ProfileText(draft.pseudo, draft.bio).pending(it) }

    /** Something the save would send. */
    val dirty: Boolean get() = pendingText != null || pending.isNotEmpty()

    val valid: Boolean get() = user != null && draft.pseudoError == null && pseudoError == null && bioError == null

    val canSave: Boolean get() = dirty && valid && !isSaving

    /** The picture the header shows: the one picked, none once removed, else the account's. */
    fun shownImage(kind: ImageKind): String? {
        val change = pending[kind] ?: return user?.imageUrl(kind)

        return change.image?.preview
    }

    /** The picture to crop again: the one a pending picture was cropped from, else the account's. */
    fun cropSource(kind: ImageKind): String? {
        val change = pending[kind] ?: return user?.imageUrl(kind)

        return change.image?.original
    }
}

internal fun UserResponse.imageUrl(kind: ImageKind): String? = when (kind) {
    ImageKind.AVATAR -> avatarUrl
    ImageKind.BANNER -> bannerUrl
}

/** Refresh untouched fields even when a different field is still being edited. */
internal fun EditProfileUiState.withAccount(account: UserResponse): EditProfileUiState {
    val latest = ProfileDraft(account.pseudo, account.bio.orEmpty())
    val edits = if (user?.id == account.id) pendingText else null

    return copy(user = account, draft = edits?.applyTo(latest) ?: latest)
}

/** Typing past the input limit is ignored, as a text field with a maximum length would. */
internal fun EditProfileUiState.withDraft(edited: ProfileDraft): EditProfileUiState =
    if (edited.pseudo.length > PSEUDO_INPUT_LIMIT || edited.bio.length > BIO_MAX_LENGTH) this
    else copy(draft = edited, pseudoError = pseudoError.takeIf { edited.pseudo == draft.pseudo },
        bioError = bioError.takeIf { edited.bio == draft.bio })

internal fun EditProfileUiState.picked(kind: ImageKind, image: PickedImage): EditProfileUiState =
    copy(pending = pending + (kind to PendingImage(image)), error = null, savedSuccessfully = false)

/** Removing a picture the account does not have yet only drops the one picked. */
internal fun EditProfileUiState.removed(kind: ImageKind): EditProfileUiState {
    val next = if (user?.imageUrl(kind) == null) pending - kind else pending + (kind to PendingImage(null))

    return copy(pending = next, error = null, savedSuccessfully = false)
}

internal fun EditProfileUiState.saving(): EditProfileUiState = copy(isSaving = true, savedSuccessfully = false,
    error = null)

/** One part of the save reached the server: the account it answered, and the picture no longer pending. */
internal fun EditProfileUiState.stored(account: UserResponse, kind: ImageKind? = null): EditProfileUiState =
    copy(user = account, draft = ProfileDraft(account.pseudo, account.bio.orEmpty()),
        pending = kind?.let { pending - it } ?: pending)

internal fun EditProfileUiState.saved(): EditProfileUiState = copy(isSaving = false, savedSuccessfully = true)

internal fun EditProfileUiState.saveFailed(message: UiText): EditProfileUiState =
    copy(isSaving = false, error = message)
