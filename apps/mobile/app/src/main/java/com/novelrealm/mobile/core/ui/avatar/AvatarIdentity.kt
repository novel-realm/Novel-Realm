package com.novelrealm.mobile.core.ui.avatar

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.SocialActorResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.text.resolve

@Immutable
data class AvatarIdentity(
    val userId: Long?,
    val pseudo: String?,
    val avatarUrl: String?,
    val deleted: Boolean = false,
) {
    companion object {
        val Deleted = AvatarIdentity(null, null, null, deleted = true)

        fun of(id: Long?, pseudo: String?, avatarUrl: String?, deleted: Boolean): AvatarIdentity =
            if (deleted) Deleted else AvatarIdentity(id, pseudo, avatarUrl)
    }
}

val SocialActorResponse.identity: AvatarIdentity
    get() = AvatarIdentity.of(id, pseudo, avatarUrl, deleted)

val AvatarIdentity.name: UiText?
    get() = if (deleted) UiText.Resource(R.string.common_deleted_account_label)
        else pseudo?.takeIf(String::isNotBlank)?.let(UiText::Raw)

@Composable
@ReadOnlyComposable
fun AvatarIdentity.displayName(): String = name?.resolve().orEmpty()

/** What a screen reader says of the member's face where it opens their profile. */
@Composable
@ReadOnlyComposable
fun AvatarIdentity.profileLabel(): String = when {
    deleted -> displayName()
    pseudo == null -> stringResource(R.string.ui_comment_profile_description)
    else -> stringResource(R.string.ui_comment_member_profile_description, pseudo)
}

@Composable
@ReadOnlyComposable
fun Modifier.profileLink(identity: AvatarIdentity, open: () -> Unit): Modifier =
    if (identity.userId == null || identity.deleted) this
    else clickable(onClickLabel = stringResource(R.string.common_view_profile), onClick = open)
