package com.novelrealm.mobile.feature.profile.pager

import androidx.compose.foundation.layout.PaddingValues
import com.novelrealm.mobile.core.data.communitybook.CommunityNovel
import com.novelrealm.mobile.core.network.ApiResult
import kotlinx.coroutines.flow.Flow

data class ProfileTabMember(
    val memberId: Long,
    val pseudo: String,
    val owner: Boolean,
    val preview: Boolean,
    val pinnedPostId: Long? = null,
    val accent: String? = null,
    val memberSinceLabel: String? = null,
)

/** Where a tab leads, and [onChanged], which reads the profile again once a tab changed what its header counts. */
data class ProfileTabNavigation(
    val open: (Any) -> Unit,
    val onNovel: (CommunityNovel) -> Unit,
    val onCustomize: () -> Unit,
    val onChanged: () -> Unit = {},
)

/** Why the tab shown reads its content again. */
enum class ProfileTabRefresh {
    /** The member pulled the page: the first page loads again, under the indicator. */
    Pulled,

    /** The member came back to the profile: what the tab shows is read again with no sign of it, in its place. */
    Returned,
}

/** How the reading a tab makes again goes: [refreshing] while a pull waits for it, [error] once it failed over rows. */
data class ProfileTabReading(val refreshing: Boolean = false, val error: ApiResult.Error? = null)

/** The room a tab leaves under its rows, and what its first line offers when only the member sees the tab. */
data class ProfileTabEdges(val padding: PaddingValues = PaddingValues(), val onShow: (() -> Unit)? = null)

/** What the page gives each of its tabs; [onlyYou] on a tab closed to the members, which says so above its rows. */
data class ProfileTabArgs(
    val member: ProfileTabMember,
    val navigation: ProfileTabNavigation,
    val contentPadding: PaddingValues,
    val scrollToTop: Flow<Unit>,
    val refreshRequests: Flow<ProfileTabRefresh>,
    val onReading: (ProfileTabReading) -> Unit = {},
    val onlyYou: Boolean = false,
) {
    val edges get() = ProfileTabEdges(contentPadding, navigation.onCustomize.takeIf { onlyYou })
}
