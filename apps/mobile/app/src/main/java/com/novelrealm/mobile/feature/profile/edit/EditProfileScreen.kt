package com.novelrealm.mobile.feature.profile.edit

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.data.account.ImageKind
import com.novelrealm.mobile.core.designsystem.button.NrButton
import com.novelrealm.mobile.core.designsystem.button.NrButtonSpec
import com.novelrealm.mobile.core.designsystem.button.NrButtonStatus
import com.novelrealm.mobile.core.designsystem.dialog.NrDiscardDialog
import com.novelrealm.mobile.core.designsystem.field.NrFieldEvents
import com.novelrealm.mobile.core.designsystem.field.NrFieldKind
import com.novelrealm.mobile.core.designsystem.field.NrFieldModel
import com.novelrealm.mobile.core.designsystem.field.NrTextField
import com.novelrealm.mobile.core.designsystem.field.rememberDraftFieldState
import com.novelrealm.mobile.core.designsystem.frame.NrFrame
import com.novelrealm.mobile.core.designsystem.frame.NrMessage
import com.novelrealm.mobile.core.designsystem.frame.NrMessageActionSpec
import com.novelrealm.mobile.core.designsystem.frame.NrPhase
import com.novelrealm.mobile.core.designsystem.frame.NrScreen
import com.novelrealm.mobile.core.designsystem.frame.NrScreenFeedback
import com.novelrealm.mobile.core.designsystem.frame.NrTopBarSpec
import com.novelrealm.mobile.core.designsystem.placeholder.NrSkeletonPattern
import com.novelrealm.mobile.core.designsystem.preference.PreferenceGroupHeader
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.resolve
import com.novelrealm.mobile.core.ui.lifecycle.ReloadEffect
import com.novelrealm.mobile.core.ui.navigation.MoveWhenResumed
import com.novelrealm.mobile.core.ui.profilecard.PROFILE_COLOURS_NONE
import com.novelrealm.mobile.core.ui.profilecard.ProfileTheme
import com.novelrealm.mobile.feature.profile.customize.CustomizeAction
import com.novelrealm.mobile.feature.profile.customize.CustomizeNavigation
import com.novelrealm.mobile.feature.profile.customize.CustomizeSections
import com.novelrealm.mobile.feature.profile.customize.CustomizeUiState
import com.novelrealm.mobile.feature.profile.customize.CustomizeViewModel
import com.novelrealm.mobile.feature.profile.overview.profileOnline

@Composable
fun EditProfileScreen(navigation: EditProfileNavigation, modifier: Modifier = Modifier,
    viewModel: EditProfileViewModel = viewModel(factory = EditProfileViewModel.Factory),
    customizer: CustomizeViewModel = viewModel(factory = CustomizeViewModel.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val customization by customizer.uiState.collectAsStateWithLifecycle()
    ReloadEffect { customizer.onAction(CustomizeAction.Load) }
    MoveWhenResumed(state.savedSuccessfully && customization.saved) { navigation.onBack() }

    val customize = CustomizePart(customization, customizer::onAction, navigation.customize)
    val onAction: (EditProfileAction) -> Unit = { action ->
        when (action) {
            EditProfileAction.Back -> {
                if (!editSave(state, customization).saving) {
                    viewModel.onAction(action)
                    customizer.discard()
                }

                navigation.onBack()
            }
            EditProfileAction.Refresh -> {
                if (state.user == null) viewModel.onAction(action)
                customizer.onAction(CustomizeAction.Load)
            }
            EditProfileAction.Save -> {
                viewModel.onAction(action)
                customizer.onAction(CustomizeAction.Save)
            }
            else -> viewModel.onAction(action)
        }
    }

    val accent = customization.draft.let { if (it == null) PROFILE_COLOURS_NONE else it.accent }

    ProfileTheme(accent, state.shownImage(ImageKind.BANNER)) { _ ->
        EditProfileContent(state, customize, onAction, modifier)
    }
}

/** The part of the screen that customises the public profile, saved with the rest. */
internal data class CustomizePart(val state: CustomizeUiState, val onAction: (CustomizeAction) -> Unit,
    val navigation: CustomizeNavigation)

/** What the save sends and how far it went, across the profile and its customisation. */
private data class EditSave(val dirty: Boolean, val enabled: Boolean, val saving: Boolean)

private fun editSave(state: EditProfileUiState, customize: CustomizeUiState): EditSave {
    val dirty = state.dirty || customize.dirty
    val saving = state.isSaving || customize.saving

    return EditSave(dirty, dirty && state.valid && !saving, saving)
}

@Composable
internal fun EditProfileContent(state: EditProfileUiState, customize: CustomizePart,
    onAction: (EditProfileAction) -> Unit, modifier: Modifier = Modifier) {
    var cropping by rememberSaveable(stateSaver = imageCroppingSaver) { mutableStateOf<ImageCropping?>(null) }
    val pickers = imagePickers { kind, uri -> cropping = ImageCropping(kind, uri.toString()) }
    val choices = ImageChoices(
        pick = { kind -> pickers.getValue(kind).launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) },
        crop = { kind -> state.cropSource(kind)?.let { cropping = ImageCropping(kind, it) } },
        remove = { kind -> onAction(EditProfileAction.DeleteImage(kind)) },
    )

    val save = editSave(state, customize.state)
    var asking by rememberSaveable { mutableStateOf(false) }
    val leave = { if (save.dirty && !save.saving) asking = true else onAction(EditProfileAction.Back) }

    BackHandler(save.dirty && !save.saving) { asking = true }

    val frame = NrFrame.Detail(NrTopBarSpec(stringResource(R.string.profile_edit_title), leave), bottomBar = {
        if (state.user != null) SaveProfileButton(save) { onAction(EditProfileAction.Save) }
    })

    NrScreen(frame, editFeedback(state, customize.state, onAction), modifier) { padding ->
        state.user?.let { user ->
            Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
                ProfileImageHeader(user, state, customize.state.draft?.accent, choices)

                PreferenceGroupHeader(stringResource(R.string.profile_identity_title))
                Column(Modifier.padding(horizontal = NrSpace.lg),
                    verticalArrangement = Arrangement.spacedBy(NrSpace.md)) {
                    ProfileFields(state) { onAction(EditProfileAction.EditDraft(it)) }
                }

                CustomizeSections(customize.state, customize.onAction, customize.navigation,
                    state.shownImage(ImageKind.BANNER))
            }
        }
    }

    cropping?.let { current ->
        ProfileImageCropper(current, { image ->
            onAction(EditProfileAction.UploadImage(current.kind, image))
            cropping = null
        }, { cropping = null })
    }

    if (asking) {
        NrDiscardDialog({
            asking = false
            onAction(EditProfileAction.Back)
        }, { asking = false })
    }
}

private typealias ImagePicker = ManagedActivityResultLauncher<PickVisualMediaRequest, Uri?>

/** One photo picker per picture; what is picked goes to the cropper before it waits for the save. */
@Composable
private fun imagePickers(onPick: (ImageKind, Uri) -> Unit): Map<ImageKind, ImagePicker> =
    ImageKind.entries.associateWith { kind ->
        rememberLauncherForActivityResult(PickVisualMedia()) { uri -> if (uri != null) onPick(kind, uri) }
    }

@Composable
private fun editFeedback(state: EditProfileUiState, customize: CustomizeUiState,
    onAction: (EditProfileAction) -> Unit): NrScreenFeedback {
    val ready = state.user != null
    val retry = NrMessageActionSpec(stringResource(R.string.common_retry), { onAction(EditProfileAction.Refresh) })
    val error = if (ready && customize.loadFailed) customize.error else state.error
    val message = (error ?: customize.error)?.resolve()?.let {
        NrMessage(it, "", retry.takeIf { !ready || customize.loadFailed })
    }

    return when {
        !ready && state.error != null && !profileOnline() -> NrScreenFeedback(NrPhase.Offline(
            NrMessage(stringResource(R.string.common_offline_title), "", retry), hasContent = false))
        ready -> NrScreenFeedback(banner = message)
        message != null -> NrScreenFeedback(NrPhase.Error(message))
        else -> NrScreenFeedback(NrPhase.Loading(NrSkeletonPattern.Row))
    }
}

@Composable
private fun ProfileFields(state: EditProfileUiState, change: (ProfileDraft) -> Unit) {
    val draft = state.draft
    val pseudo = rememberDraftFieldState(draft.pseudo)
    val bio = rememberDraftFieldState(draft.bio)
    val pseudoError = draft.pseudoError?.resolve() ?: state.pseudoError?.resolve()
    NrTextField(NrFieldModel(pseudo.value, stringResource(R.string.profile_pseudo_hint), error = pseudoError,
        enabled = !state.isSaving, imeAction = ImeAction.Next), NrFieldEvents({ value ->
            if (value.text.length <= PSEUDO_INPUT_LIMIT) pseudo.edit(value)?.let { change(draft.copy(pseudo = it)) }
        }))
    NrTextField(NrFieldModel(bio.value, stringResource(R.string.profile_bio_hint), NrFieldKind.Multiline,
        enabled = !state.isSaving, error = state.bioError?.resolve(),
        help = stringResource(R.string.profile_bio_length_help, bio.value.text.length, BIO_MAX_LENGTH)),
        NrFieldEvents({ value ->
            if (value.text.length <= BIO_MAX_LENGTH) bio.edit(value)?.let { change(draft.copy(bio = it)) }
        }))
}

@Composable
private fun SaveProfileButton(save: EditSave, onSave: () -> Unit) {
    val status = when {
        save.saving -> NrButtonStatus.Loading
        save.enabled -> NrButtonStatus.Ready
        else -> NrButtonStatus.Disabled
    }

    NrButton(NrButtonSpec(stringResource(R.string.common_save), state = status), onSave,
        Modifier.fillMaxWidth().padding(horizontal = NrSpace.lg, vertical = NrSpace.sm))
}
