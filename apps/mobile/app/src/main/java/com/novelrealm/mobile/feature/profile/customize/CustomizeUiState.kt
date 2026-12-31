package com.novelrealm.mobile.feature.profile.customize

import com.novelrealm.client.model.MemberProfileResponse
import com.novelrealm.client.model.SocialPostResponse
import com.novelrealm.client.model.SocialPreferencesRequest
import com.novelrealm.client.model.SocialPreferencesResponse
import com.novelrealm.mobile.core.designsystem.text.UiText

/**
 * The choices of the screen as the owner left them, sent together on save. A null accent takes the banner's colours,
 * [com.novelrealm.mobile.core.ui.profilecard.PROFILE_COLOURS_NONE] the app's own.
 */
data class CustomizeDraft(
    val accent: String?,
    val showComments: Boolean,
    val showStats: Boolean,
    val shareLibrary: Boolean,
    val sharedIds: Set<Long>,
) {
    companion object {
        fun of(preferences: SocialPreferencesResponse) = CustomizeDraft(preferences.accent?.ifEmpty { null },
            preferences.showComments, preferences.showStats,
            preferences.shareLibrary && preferences.sharedShelfIds.isNotEmpty(), preferences.sharedShelfIds.toSet())
    }
}

/**
 * [preferences] are the server's, [draft] what the owner chose since; [profile] is the owner's own profile, for the
 * covers of the favourite novels; [pinned] the pinned quote. [saved] is set once the draft reached the server.
 */
data class CustomizeUiState(
    val preferences: SocialPreferencesResponse? = null,
    val draft: CustomizeDraft? = null,
    val profile: MemberProfileResponse? = null,
    val pinned: SocialPostResponse? = null,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val error: UiText? = null,
    val loadFailed: Boolean = false,
) {
    val changes: SocialPreferencesRequest? get() = preferences?.let { draft?.patch(it) }

    val dirty: Boolean get() = changes != null
}

sealed interface CustomizeAction {
    data object Load : CustomizeAction

    /** A null accent goes back to the banner's colours. */
    data class SetAccent(val accent: String?) : CustomizeAction

    data class ShowComments(val shown: Boolean) : CustomizeAction

    data class ShowStats(val shown: Boolean) : CustomizeAction

    /** Sharing turned on for the first time goes through the choice of the shelves instead. */
    data class ShareLibrary(val shared: Boolean) : CustomizeAction

    data class ChooseShelves(val ids: List<Long>) : CustomizeAction

    data object Save : CustomizeAction
}

/** Where the customisation screen leads: the favourite novels, the pinned quote, the shared shelves, the preview. */
data class CustomizeNavigation(
    val onShowcase: (Long) -> Unit,
    val onPinned: () -> Unit,
    val onShelves: (Boolean) -> Unit,
    val onPreview: (Long) -> Unit,
)

internal fun CustomizeDraft.apply(action: CustomizeAction): CustomizeDraft = when (action) {
    is CustomizeAction.SetAccent -> copy(accent = action.accent)
    is CustomizeAction.ShowComments -> copy(showComments = action.shown)
    is CustomizeAction.ShowStats -> copy(showStats = action.shown)
    is CustomizeAction.ShareLibrary -> copy(shareLibrary = action.shared && sharedIds.isNotEmpty())
    is CustomizeAction.ChooseShelves -> copy(sharedIds = action.ids.toSet(), shareLibrary = action.ids.isNotEmpty())
    CustomizeAction.Load, CustomizeAction.Save -> this
}

/** Only what differs from [base], or null when nothing does. An empty name clears the accent: the banner's colours. */
internal fun CustomizeDraft.patch(base: SocialPreferencesResponse): SocialPreferencesRequest? {
    val origin = CustomizeDraft.of(base)

    if (this == origin) return null

    return SocialPreferencesRequest(accent = accent.orEmpty().takeIf { accent != origin.accent },
        showComments = showComments.takeIf { it != origin.showComments },
        showStats = showStats.takeIf { it != origin.showStats },
        shareLibrary = shareLibrary.takeIf { it != origin.shareLibrary },
        sharedShelfIds = sharedIds.takeIf { it != origin.sharedIds }?.sorted())
}

internal fun CustomizeDraft.rebase(old: CustomizeDraft, new: CustomizeDraft): CustomizeDraft {
    val ids = (new.sharedIds - (old.sharedIds - sharedIds)) + (sharedIds - old.sharedIds)
    val sharing = if (shareLibrary == old.shareLibrary) new.shareLibrary else shareLibrary

    return CustomizeDraft(
        accent = if (accent == old.accent) new.accent else accent,
        showComments = if (showComments == old.showComments) new.showComments else showComments,
        showStats = if (showStats == old.showStats) new.showStats else showStats,
        shareLibrary = sharing && ids.isNotEmpty(),
        sharedIds = ids,
    )
}
