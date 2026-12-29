package com.novelrealm.mobile.feature.socialfeed.likes

import androidx.compose.runtime.Immutable
import com.novelrealm.client.model.LikerResponse
import com.novelrealm.client.model.PageResponseLikerResponse
import com.novelrealm.mobile.core.network.ApiResult
import com.novelrealm.mobile.core.ui.error.toUiText
import com.novelrealm.mobile.core.ui.paging.NextPage

private const val FIRST_PAGE = "0"

/**
 * [total] is the count of the heart until the server answers. [members] is null until the first page arrives. [gone]
 * once the post or the comment is, which closes the list.
 */
@Immutable
internal data class LikesUiState(
    val total: Long,
    val members: List<LikerResponse>? = null,
    val next: NextPage = NextPage(FIRST_PAGE),
    val gone: Boolean = false,
) {
    val failed: Boolean get() = members == null && next.error != null
}

internal sealed interface LikesAction {
    data object More : LikesAction
    data object Retry : LikesAction
    data object Poll : LikesAction
}

/** A heart put or taken back between two pages shifts them: a member read twice keeps their first row. */
internal fun LikesUiState.after(read: ApiResult<PageResponseLikerResponse>): LikesUiState = when (read) {
    is ApiResult.Error -> copy(next = next.failed(read.toUiText()))
    is ApiResult.Success -> {
        val page = read.data
        val following = (page.page + 1).takeIf { it < page.totalPages }

        copy(total = page.totalElements, members = (members.orEmpty() + page.content).distinctBy { it.userId },
            next = next.advanced(following?.toString()))
    }
}
