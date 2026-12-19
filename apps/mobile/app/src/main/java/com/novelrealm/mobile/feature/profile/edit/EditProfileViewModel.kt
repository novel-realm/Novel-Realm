package com.novelrealm.mobile.feature.profile.edit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.novelrealm.mobile.core.data.account.ImageKind
import com.novelrealm.mobile.core.data.account.UserRepository
import com.novelrealm.mobile.core.data.composer.DraftFolder
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.ui.error.fieldText
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.di.appContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.serializer

private const val PROFILE_TEXT = "profile-text"

/**
 * The pseudo, the bio and the pictures wait for the save, which sends them in turn and stops at the first failure:
 * what reached the server stays saved, the rest stays pending for the next try.
 */
class EditProfileViewModel(
    private val userRepository: UserRepository,
    private val drafts: DraftFolder? = null,
) : ViewModel() {

    private val mutableUiState = MutableStateFlow(EditProfileUiState())
    val uiState: StateFlow<EditProfileUiState> = mutableUiState.asStateFlow()

    init {
        refresh()
    }

    fun onAction(action: EditProfileAction) {
        when (action) {
            EditProfileAction.Refresh -> refresh()
            is EditProfileAction.EditDraft -> change(action.draft)
            EditProfileAction.Save -> save()
            is EditProfileAction.UploadImage -> pick(action.kind, action.image)
            is EditProfileAction.DeleteImage -> mutableUiState.update {
                if (it.isSaving) it else it.removed(action.kind)
            }
            EditProfileAction.Back -> {
                val state = uiState.value

                if (state.dirty && !state.isSaving) drafts?.clear(PROFILE_TEXT)
            }
        }
    }

    private fun change(edited: ProfileDraft) {
        mutableUiState.update { it.withDraft(edited) }

        val state = uiState.value
        val user = state.user ?: return
        val folder = drafts?.takeIf { it.owner == user.id } ?: return
        folder.save(PROFILE_TEXT, serializer<ProfileText>(), state.pendingText)
    }

    private fun refresh() {
        viewModelScope.launch {
            mutableUiState.update { it.copy(error = null) }

            when (val account = userRepository.getMe()) {
                is ApiResult.Success -> {
                    val stored = drafts?.takeIf { it.owner == account.data.id }
                        ?.load(PROFILE_TEXT, serializer<ProfileText>()) { it.pending(account.data) }
                    mutableUiState.update {
                        val fresh = it.withAccount(account.data)

                        if (stored == null || it.user?.id == account.data.id) fresh
                        else fresh.withDraft(stored.applyTo(fresh.draft))
                    }
                }
                is ApiResult.Error -> mutableUiState.update { it.copy(error = account.toUiText()) }
            }
        }
    }

    private fun save() {
        val current = mutableUiState.value

        if (!current.valid || current.isSaving) return

        mutableUiState.update { it.saving() }
        viewModelScope.launch {
            if (saveDraft(current) && saveImages()) mutableUiState.update { it.saved() }
        }
    }

    private suspend fun saveDraft(current: EditProfileUiState): Boolean {
        val changes = current.pendingText ?: return true

        return when (val result = userRepository.updateProfile(pseudo = changes.pseudo?.trim(), bio = changes.bio)) {
            is ApiResult.Success -> {
                drafts?.clear(PROFILE_TEXT)
                mutableUiState.update { it.stored(result.data) }
                true
            }
            is ApiResult.Error -> {
                mutableUiState.update { it.profileRefused(result) }

                false
            }
        }
    }

    private suspend fun saveImages(): Boolean {
        for ((kind, change) in mutableUiState.value.pending) {
            val image = change.image
            val result = if (image == null) userRepository.deleteImage(kind)
                else userRepository.uploadImage(kind, image.bytes, image.mimeType)

            when (result) {
                is ApiResult.Success -> mutableUiState.update { it.stored(result.data, kind) }
                is ApiResult.Error -> {
                    mutableUiState.update { it.saveFailed(result.toUiText()) }

                    return false
                }
            }
        }

        return true
    }

    /** The size is checked when the image is picked, to give a precise message before anything is sent. */
    private fun pick(kind: ImageKind, image: PickedImage) {
        if (mutableUiState.value.isSaving) return

        val rejection = imageRejection(kind, image.bytes)
        mutableUiState.update { if (rejection == null) it.picked(kind, image) else it.copy(error = rejection) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = appContainer()
                EditProfileViewModel(container.userRepository, container.composer.localDrafts.open())
            }
        }
    }
}

private fun EditProfileUiState.profileRefused(error: ApiResult.Error): EditProfileUiState {
    val pseudo = error.fieldText("pseudo") ?: when (error.reason) {
        "PSEUDO_TAKEN", "PSEUDO_LENGTH", "PSEUDO_REQUIRED" -> error.toUiText()
        null -> error.toUiText().takeIf { error.code == java.net.HttpURLConnection.HTTP_CONFLICT }
        else -> null
    }

    val bio = error.fieldText("bio") ?: error.toUiText().takeIf { error.reason == "BIO_TOO_LONG" }

    return if (pseudo != null || bio != null) copy(isSaving = false, pseudoError = pseudo, bioError = bio)
    else saveFailed(error.toUiText())
}

private fun imageRejection(kind: ImageKind, bytes: ByteArray): UiText? = when {
    bytes.isEmpty() -> UiText.Resource(R.string.profile_image_unreadable_error)
    bytes.size > kind.maxBytes -> UiText.Resource(R.string.profile_image_too_large_error,
        listOf(UiText.Resource(kind.label), kind.maxMegabytes))
    else -> null
}

private val ImageKind.label: Int
    get() = when (this) {
        ImageKind.AVATAR -> R.string.profile_avatar_label
        ImageKind.BANNER -> R.string.profile_banner_label
    }
