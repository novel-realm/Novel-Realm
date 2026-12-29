package com.novelrealm.mobile.feature.socialfeed.likes

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.novelrealm.client.model.LikerResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.sheetmotion.rememberSheetExit
import com.novelrealm.mobile.core.designsystem.theme.NovelRealmTheme
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import com.novelrealm.mobile.core.ui.comment.reaction.ReactorRow
import com.novelrealm.mobile.core.ui.comment.reaction.ReactorsContent
import com.novelrealm.mobile.core.ui.comment.reaction.reactorListHeight
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.core.ui.paging.NextPage
import com.novelrealm.mobile.core.ui.paging.NextPageFooter

@Composable
internal fun LikesSheet(state: LikesUiState, actions: LikesSheetActions) {
    val title = stringResource(R.string.feed_likes_title, state.total)

    NrSheet(NrSheetSpec(title, allowPartial = false), actions.exit) { LikesContent(state, actions) }
}

@Immutable
internal data class LikesSheetActions(val onOpenMember: (Long) -> Unit, val exit: NrSheetExit,
    val send: (LikesAction) -> Unit)

@Composable
private fun LikesContent(state: LikesUiState, actions: LikesSheetActions) {
    val failure = stringResource(R.string.feed_likes_load_error_message).takeIf { state.failed }
    val room = if (state.members == null) reactorListHeight(state.total) else Dp.Unspecified

    Column(Modifier.fillMaxWidth().heightIn(min = room), Arrangement.Center) {
        ReactorsContent(state.members, failure, { actions.send(LikesAction.Retry) }) { members ->
            LikerList(members, state.next, actions)
        }
    }
}

@Composable
private fun LikerList(members: List<LikerResponse>, next: NextPage, actions: LikesSheetActions) {
    val list = rememberLazyListState()

    if (next.canStart()) LoadMoreEffect(list, next.cursor) { actions.send(LikesAction.More) }

    LazyColumn(Modifier.fillMaxWidth().heightIn(max = reactorListHeight()), list) {
        items(members, key = { it.userId }) { liker ->
            val member = AvatarIdentity.of(liker.userId, liker.pseudo, liker.avatarUrl, liker.authorDeleted)

            ReactorRow(member, liker.mine, actions.onOpenMember)
        }

        if (next.showFooter) item(key = "next-page") {
            NextPageFooter(next, { actions.send(LikesAction.Retry) })
        }
    }
}

@Preview(name = "Light", widthDp = 411)
@Preview(name = "Dark", widthDp = 411, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "fr")
@Preview(name = "Large text", widthDp = 320, fontScale = 2f)
@Composable
private fun LikesPreview() {
    NovelRealmTheme {
        val members = listOf("Mira", "Kaito", "Nox", "DaoOfTea").mapIndexed { index, pseudo ->
            LikerResponse(avatarUrl = null, mine = index == 0, pseudo = pseudo, userId = index + 1L)
        }

        Column(Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
            LikesContent(LikesUiState(members.size.toLong(), members, NextPage()),
                LikesSheetActions({}, rememberSheetExit {}, {}))
        }
    }
}
