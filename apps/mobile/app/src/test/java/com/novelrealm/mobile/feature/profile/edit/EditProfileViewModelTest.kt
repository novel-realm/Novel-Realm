package com.novelrealm.mobile.feature.profile.edit

import com.novelrealm.client.model.UpdateProfileRequest
import com.novelrealm.mobile.core.data.account.FakeProfileApi
import com.novelrealm.mobile.core.data.account.ImageKind
import com.novelrealm.mobile.core.data.account.user
import com.novelrealm.mobile.core.data.account.userRepository
import com.novelrealm.mobile.core.data.composer.LocalDraftStore
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.R
import com.novelrealm.mobile.testing.MainDispatcherRule
import java.io.IOException
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val IMAGE_SIZE = 64
private const val UPLOADED_BANNER = "/uploads/banner.png"
private const val PICKED = "content://media/picked/1"
private val ACCOUNT = user(id = 1, pseudo = "Lia", email = "lia@example.org").copy(
    bio = "Lectrice du soir",
    avatarUrl = "/uploads/avatar.png",
)

class EditProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @get:Rule
    val folder = TemporaryFolder()

    private var lastProfileUpdate: UpdateProfileRequest? = null
    private val uploadedImages = mutableListOf<ImageKind>()
    private val deletedImages = mutableListOf<ImageKind>()

    private val profileApi = FakeProfileApi().apply {
        onMe = { ACCOUNT }
        onUpdateMe = { body ->
            lastProfileUpdate = body
            ACCOUNT.copy(pseudo = body.pseudo ?: ACCOUNT.pseudo, bio = body.bio ?: ACCOUNT.bio)
        }

        onUploadImage = { image, _ ->
            uploadedImages += image
            ACCOUNT.copy(bannerUrl = UPLOADED_BANNER)
        }

        onDeleteImage = { image ->
            deletedImages += image
            ACCOUNT.copy(avatarUrl = null)
        }
    }

    private fun TestScope.createViewModel(): EditProfileViewModel =
        EditProfileViewModel(userRepository(profileApi = profileApi))

    /** The account loads as the ViewModel starts. */
    private fun TestScope.loadedViewModel(): EditProfileViewModel = createViewModel()

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun leavingAfterAFailedAccountLoadDoesNotDiscardTheUnseenBio() = runTest {
        val repository = userRepository(profileApi = profileApi)
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { ACCOUNT.id }
        val before = EditProfileViewModel(repository, drafts.open())
        runCurrent()
        before.onAction(EditProfileAction.EditDraft(ProfileDraft(ACCOUNT.pseudo, "Still here")))

        profileApi.onMe = { throw IOException() }

        val offline = EditProfileViewModel(repository, drafts.open())
        runCurrent()
        offline.onAction(EditProfileAction.Back)
        profileApi.onMe = { ACCOUNT }

        val after = EditProfileViewModel(repository, drafts.open())
        runCurrent()
        assertEquals("Still here", after.uiState.value.draft.bio)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun reopeningTheProfileRestoresOnlyUnsavedFieldsUntilTheOwnerDiscardsThem() = runTest {
        val repository = userRepository(profileApi = profileApi)
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { ACCOUNT.id }
        val before = EditProfileViewModel(repository, drafts.open())
        runCurrent()
        before.onAction(EditProfileAction.EditDraft(ProfileDraft(ACCOUNT.pseudo, "Unfinished bio")))
        runCurrent()

        profileApi.onMe = { ACCOUNT.copy(pseudo = "New name") }

        val after = EditProfileViewModel(repository, drafts.open())
        runCurrent()
        assertEquals(ProfileDraft("New name", "Unfinished bio"), after.uiState.value.draft)
        after.onAction(EditProfileAction.Back)

        val discarded = EditProfileViewModel(repository, drafts.open())
        runCurrent()
        assertEquals(ACCOUNT.bio, discarded.uiState.value.draft.bio)
    }

    @Test
    @OptIn(ExperimentalCoroutinesApi::class)
    fun restoringAPartiallySavedProfileRetiresOnlyFieldsTheServerAlreadyHas() = runTest {
        val repository = userRepository(profileApi = profileApi)
        val drafts = LocalDraftStore(backgroundScope, { folder.root }) { ACCOUNT.id }

        fun reopen() = EditProfileViewModel(repository, drafts.open()).also { runCurrent() }.uiState.value

        val editor = EditProfileViewModel(repository, drafts.open())
        runCurrent()
        editor.onAction(EditProfileAction.EditDraft(ProfileDraft("  Liane ", "Pending bio")))

        profileApi.onMe = { ACCOUNT.copy(pseudo = "Liane") }
        assertEquals(ProfileDraft("Liane", "Pending bio"), reopen().draft)

        profileApi.onMe = { ACCOUNT.copy(pseudo = "New name") }
        assertEquals(ProfileDraft("New name", "Pending bio"), reopen().draft)

        profileApi.onMe = { ACCOUNT.copy(bio = "Pending bio") }
        assertFalse(reopen().dirty)

        profileApi.onMe = { ACCOUNT }
        assertEquals(ACCOUNT.bio, reopen().draft.bio)
    }

    @Test
    fun refreshSeedsTheDraftWithTheAccount() = runTest {
        val viewModel = loadedViewModel()

        assertEquals(ACCOUNT, viewModel.uiState.value.user)
        assertEquals(ProfileDraft(pseudo = "Lia", bio = "Lectrice du soir"), viewModel.uiState.value.draft)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun refreshingTheSameAccountKeepsTheDraftBeingTyped() = runTest {
        val viewModel = loadedViewModel()

        viewModel.onAction(EditProfileAction.EditDraft(ProfileDraft(pseudo = "Liane", bio = "")))
        viewModel.onAction(EditProfileAction.Refresh)

        assertEquals(ProfileDraft(pseudo = "Liane", bio = ""), viewModel.uiState.value.draft)
    }

    @Test
    fun onlyAValidChangedDraftCanBeSavedAndTypingPastTheLimitIsIgnored() = runTest {
        val viewModel = loadedViewModel()
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.onAction(EditProfileAction.EditDraft(ProfileDraft(pseudo = "Li", bio = "Lectrice du soir")))
        assertEquals(UiText.Resource(R.string.profile_pseudo_min_length_error, listOf(3)),
            viewModel.uiState.value.draft.pseudoError)
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.onAction(EditProfileAction.EditDraft(ProfileDraft(pseudo = "L".repeat(PSEUDO_INPUT_LIMIT + 1))))
        assertEquals("Li", viewModel.uiState.value.draft.pseudo)

        viewModel.onAction(EditProfileAction.EditDraft(ProfileDraft(pseudo = "Liane", bio = "Lectrice du soir")))
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun savingOnlyTheBioLeavesAnotherDevicesNameIntact() = runTest {
        val viewModel = loadedViewModel()
        viewModel.onAction(EditProfileAction.EditDraft(ProfileDraft(ACCOUNT.pseudo, "New bio")))
        profileApi.onMe = { ACCOUNT.copy(pseudo = "Remote") }
        viewModel.onAction(EditProfileAction.Refresh)
        assertEquals(ProfileDraft("Remote", "New bio"), viewModel.uiState.value.draft)

        profileApi.onUpdateMe = { body ->
            lastProfileUpdate = body
            ACCOUNT.copy(pseudo = "Latest", bio = body.bio)
        }

        viewModel.onAction(EditProfileAction.Save)

        assertEquals(UpdateProfileRequest(pseudo = null, bio = "New bio"), lastProfileUpdate)
        assertEquals(ProfileDraft("Latest", "New bio"), viewModel.uiState.value.draft)
        assertFalse(viewModel.uiState.value.dirty)
    }

    @Test
    fun changingOnlyTheNameLeavesTheBioUntouched() = runTest {
        val viewModel = loadedViewModel()
        viewModel.onAction(EditProfileAction.EditDraft(ProfileDraft("New name", ACCOUNT.bio.orEmpty())))
        viewModel.onAction(EditProfileAction.Save)

        assertEquals(UpdateProfileRequest(pseudo = "New name", bio = null), lastProfileUpdate)
        assertEquals(ACCOUNT.bio, viewModel.uiState.value.draft.bio)
    }

    @Test
    fun savingSendsTheTrimmedPseudoAndTheBioAsTyped() = runTest {
        val viewModel = loadedViewModel()

        viewModel.onAction(EditProfileAction.EditDraft(ProfileDraft(pseudo = "  Liane ", bio = "")))
        viewModel.onAction(EditProfileAction.Save)

        assertEquals(UpdateProfileRequest(pseudo = "Liane", bio = ""), lastProfileUpdate)
        assertTrue(viewModel.uiState.value.savedSuccessfully)
        assertFalse(viewModel.uiState.value.isSaving)
    }

    @Test
    fun aPickedImageWaitsForTheSaveAndThenShowsTheAccountTheServerReturns() = runTest {
        val viewModel = loadedViewModel()

        viewModel.onAction(upload(ImageKind.BANNER, ByteArray(IMAGE_SIZE), mimeType = "image/png"))

        assertEquals(emptyList<ImageKind>(), uploadedImages)
        assertEquals(PICKED, viewModel.uiState.value.shownImage(ImageKind.BANNER))
        assertTrue(viewModel.uiState.value.canSave)

        viewModel.onAction(EditProfileAction.Save)

        assertEquals(listOf(ImageKind.BANNER), uploadedImages)
        assertEquals(UPLOADED_BANNER, viewModel.uiState.value.user?.bannerUrl)
        assertEquals(emptyMap<ImageKind, PendingImage>(), viewModel.uiState.value.pending)
        assertTrue(viewModel.uiState.value.savedSuccessfully)
    }

    @Test
    fun anImageOverItsLimitIsRefusedWithItsLimitWithoutCallingTheServer() = runTest {
        val viewModel = loadedViewModel()

        viewModel.onAction(upload(ImageKind.AVATAR, ByteArray(oversized(ImageKind.AVATAR)), "image/png"))
        assertEquals(UiText.Resource(R.string.profile_image_too_large_error,
            listOf(UiText.Resource(R.string.profile_avatar_label), 2)), viewModel.uiState.value.error)

        viewModel.onAction(upload(ImageKind.BANNER, ByteArray(oversized(ImageKind.BANNER)), "image/png"))
        assertEquals(UiText.Resource(R.string.profile_image_too_large_error,
            listOf(UiText.Resource(R.string.profile_banner_label), 4)), viewModel.uiState.value.error)
        assertEquals(emptyMap<ImageKind, PendingImage>(), viewModel.uiState.value.pending)
        assertFalse(viewModel.uiState.value.canSave)
    }

    @Test
    fun anUnreadableImageIsRefusedWithoutCallingTheServer() = runTest {
        val viewModel = loadedViewModel()

        viewModel.onAction(upload(ImageKind.AVATAR, ByteArray(0), mimeType = null))

        assertEquals(UiText.Resource(R.string.profile_image_unreadable_error), viewModel.uiState.value.error)
        assertEquals(emptyMap<ImageKind, PendingImage>(), viewModel.uiState.value.pending)
    }

    @Test
    fun aRemovedImageDisappearsAtOnceAndLeavesTheServerOnSave() = runTest {
        val viewModel = loadedViewModel()

        viewModel.onAction(EditProfileAction.DeleteImage(ImageKind.AVATAR))

        assertNull(viewModel.uiState.value.shownImage(ImageKind.AVATAR))
        assertEquals(emptyList<ImageKind>(), deletedImages)

        viewModel.onAction(EditProfileAction.Save)

        assertEquals(listOf(ImageKind.AVATAR), deletedImages)
        assertNull(viewModel.uiState.value.user?.avatarUrl)
    }

    @Test
    fun removingAPictureTheAccountDoesNotHaveOnlyDropsThePickedOne() = runTest {
        val viewModel = loadedViewModel()

        viewModel.onAction(upload(ImageKind.BANNER, ByteArray(IMAGE_SIZE), mimeType = "image/png"))
        viewModel.onAction(EditProfileAction.DeleteImage(ImageKind.BANNER))

        assertEquals(emptyMap<ImageKind, PendingImage>(), viewModel.uiState.value.pending)
        assertFalse(viewModel.uiState.value.dirty)
    }

    private fun upload(kind: ImageKind, bytes: ByteArray, mimeType: String?) =
        EditProfileAction.UploadImage(kind, PickedImage(bytes, mimeType, PICKED))

    private fun oversized(kind: ImageKind): Int = (kind.maxBytes + 1).toInt()
}
