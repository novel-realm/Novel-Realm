package com.novelrealm.mobile.core.ui.comment.reaction

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.novelrealm.client.model.ReactorResponse
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.sheet.NrSheet
import com.novelrealm.mobile.core.designsystem.sheet.NrSheetSpec
import com.novelrealm.mobile.core.designsystem.sheetmotion.NrSheetExit
import com.novelrealm.mobile.core.designsystem.tabs.CountedTab
import com.novelrealm.mobile.core.designsystem.tabs.ScrollableTabRow
import com.novelrealm.mobile.core.designsystem.text.NrText
import com.novelrealm.mobile.core.designsystem.text.NrTextOptions
import com.novelrealm.mobile.core.designsystem.text.NrTextRole
import com.novelrealm.mobile.core.designsystem.text.NrEmojiType
import com.novelrealm.mobile.core.ui.avatar.AvatarIdentity
import kotlinx.coroutines.launch

/** Who reacted to a message, as the sheet shows it: [reactors] is null while it loads. */
@Immutable
data class ReactorsDetails(val reactors: List<ReactorResponse>? = null, val failed: Boolean = false)

/** [canOpen] says whose profile the reader may open, everyone's by default. */
@Immutable
data class ReactorsSheetActions(val onOpenUser: (Long) -> Unit, val onRetry: () -> Unit, val exit: NrSheetExit,
    val canOpen: (Long) -> Boolean = { true })

/** One tab of the sheet: every reaction when [emoji] is null, else those of that emoji. */
internal data class ReactorTab(val emoji: String?, val count: Int)

/**
 * « Toutes », then one tab per emoji, the most put first. [reactors] come newest first: emoji put as often follow
 * their first use, the order of the summary on the message.
 */
internal fun reactorTabs(reactors: List<ReactorResponse>): List<ReactorTab> {
    val oldestFirst = reactors.asReversed()
    val perEmoji = oldestFirst.groupingBy { it.emoji }.eachCount().entries
        .sortedByDescending { it.value }
        .map { ReactorTab(it.key, it.value) }

    return listOf(ReactorTab(null, reactors.size)) + perEmoji
}

/**
 * The list of who reacted to a message, as Facebook, WhatsApp and Discord open it from the summary: « Toutes », then
 * one tab per emoji with its count; each row is the reader, with the emoji in « Toutes », and the reader's own says
 * « Vous ». A row opens the profile.
 */
@Composable
fun ReactorsSheet(details: ReactorsDetails, actions: ReactorsSheetActions, modifier: Modifier = Modifier) {
    NrSheet(NrSheetSpec(stringResource(R.string.ui_reactions_title)), actions.exit, modifier) {
        val failure = stringResource(R.string.ui_reactions_load_error_message).takeIf { details.failed }

        ReactorsContent(details.reactors, failure, actions.onRetry) { ReactorTabs(it, actions) }
    }
}

@Composable
private fun ColumnScope.ReactorTabs(reactors: List<ReactorResponse>, actions: ReactorsSheetActions) {
    val tabs = remember(reactors) { reactorTabs(reactors) }
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()

    ScrollableTabRow(
        tabs = tabs.map { CountedTab(it.emoji ?: stringResource(R.string.ui_reactions_all_label), it.count) },
        selectedIndex = pager.currentPage,
        onSelect = { page -> scope.launch { pager.animateScrollToPage(page) } },
    )

    // Every tab shows in the same height, so the sheet does not resize when a tab holds fewer reactions.
    val sameHeight = Modifier.fillMaxWidth().height(reactorListHeight())

    HorizontalPager(pager, sameHeight, key = { tabs[it].emoji.orEmpty() }) { page ->
        ReactorList(reactors, tabs[page], actions)
    }
}

@Composable
private fun ReactorList(reactors: List<ReactorResponse>, tab: ReactorTab, actions: ReactorsSheetActions) {
    val shown = remember(reactors, tab) { reactors.filter { tab.emoji == null || it.emoji == tab.emoji } }

    LazyColumn(Modifier.fillMaxSize()) {
        items(shown, key = { "${it.userId}-${it.emoji}" }) { reactor ->
            val member = AvatarIdentity.of(reactor.userId, reactor.pseudo, reactor.avatarUrl, reactor.authorDeleted)
            val emoji = @Composable {
                NrText(NrTextRole.Inherit, reactor.emoji, options = NrTextOptions(style = NrEmojiType.reactor))
            }

            ReactorRow(member, reactor.mine, actions.onOpenUser.takeIf { actions.canOpen(reactor.userId) },
                trailing = emoji.takeIf { tab.emoji == null })
        }
    }
}
