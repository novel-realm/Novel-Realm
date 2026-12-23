package com.novelrealm.mobile.feature.messages.thread

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.novelrealm.mobile.R
import com.novelrealm.mobile.core.designsystem.jumptolatest.NrJumpToLatest
import com.novelrealm.mobile.core.designsystem.motion.NrMotion
import com.novelrealm.mobile.core.designsystem.spacing.NrSpace
import com.novelrealm.mobile.core.designsystem.text.UiText
import com.novelrealm.mobile.core.designsystem.theme.materialAppearance
import com.novelrealm.mobile.core.ui.date.LocalDay
import com.novelrealm.mobile.core.ui.date.rememberLocalDay
import com.novelrealm.mobile.core.ui.paging.LoadMoreEffect
import com.novelrealm.mobile.feature.messages.bubble.BubbleEvents
import com.novelrealm.mobile.feature.messages.bubble.BubbleItem
import com.novelrealm.mobile.feature.messages.bubble.MessageBubble
import com.novelrealm.mobile.feature.messages.conversation.ConversationAction
import com.novelrealm.mobile.feature.messages.conversation.ConversationUiState
import kotlinx.coroutines.launch

/** The items and what the screen around them lends: the start card at the top of the history. */
internal data class TimelineSlots(val start: @Composable () -> Unit)

/** The conversation, newest at the bottom right above the field, older pages loading as the reader scrolls up. */
@Composable
internal fun MessageTimeline(state: ConversationUiState, events: BubbleEvents, slots: TimelineSlots,
    modifier: Modifier = Modifier) {
    val chat = state.chat
    val list = rememberLazyListState()
    val day = rememberLocalDay()
    val items = remember(state.visibleMessages, state.pending, state.author, state.typing, state.before, chat) {
        timelineItems(state.timelineInput(), day.zone)
    }

    var flashing by remember { mutableStateOf<Long?>(null) }
    val fresh = freshCount(list, state)
    val context = remember(state, events, day, flashing) { TimelineRowContext(state, events, day, flashing) }

    FollowLatest(list, items.firstOrNull { it is TimelineItem.Message }?.key, state)
    VisibleReceipts(list, state, events.send)
    JumpToReply(list, items, state.jumpTo) { id ->
        flashing = id
        events.send(ConversationAction.Jumped)
    }

    LoadMoreEffect(list) { if (state.before != null && !state.loadingOlder && !state.olderFailed) {
        events.send(ConversationAction.Older)
    } }

    Box(modifier.fillMaxWidth()) {
        // Reversed, the list still packs a short history at the top, under its start card, as Instagram does.
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(vertical = NrSpace.sm), reverseLayout = true,
            verticalArrangement = Arrangement.Top) {
            items(items, key = { it.key }) { item ->
                TimelineRow(item, context, slots, Modifier.animateItem())
            }
        }

        LatestButton(list, fresh, Modifier.align(Alignment.BottomCenter).padding(bottom = NrSpace.sm))
    }
}

/** What every row of the timeline reads beside its item. */
internal data class TimelineRowContext(val state: ConversationUiState, val events: BubbleEvents, val day: LocalDay,
    val flashing: Long?)

@Composable
private fun TimelineRow(item: TimelineItem, context: TimelineRowContext, slots: TimelineSlots,
    modifier: Modifier = Modifier) {
    val state = context.state
    val chat = state.chat ?: return

    when (item) {
        is TimelineItem.Message -> MessageBubble(BubbleItem(item.message, item.mine, item.position, chat.member,
            state.canWrite, context.day, item.send, state.revealedTime == item.message.id,
            context.flashing == item.message.id, revealed = item.message.id in state.revealed,
            canUnsend = state.canUnsend, canHide = !state.incoming, canRetry = !state.readOnly,
            canRework = state.canWrite && state.draft.blank, canReact = state.canReact), context.events,
            modifier.padding(top = if (item.newCluster) NrSpace.md else NrSpace.hair))
        is TimelineItem.Divider -> TimeDivider(item.at, context.day, modifier)
        is TimelineItem.Status -> {
            val status = if (state.readOnly && item.send == SendStatus.Failed)
                item.copy(text = UiText.Resource(R.string.messages_status_unsent), clientId = null) else item
            StatusLine(status, { id -> context.events.send(ConversationAction.Retry(id)) }, modifier)
        }
        TimelineItem.Typing -> TypingBubble(chat.member.pseudo, modifier)
        TimelineItem.Older -> OlderLoader(state, { context.events.send(ConversationAction.Older) }, modifier)
        TimelineItem.Start -> Box(modifier) { slots.start() }
    }
}

private fun ConversationUiState.timelineInput(): TimelineInput {
    val chat = chat
    val confirmed = messages.mapNotNull { it.clientId }.toSet()
    val sending = pending.filterNot { it.clientId in confirmed }
    val bubbles = sending.map { it.bubble(chat?.id ?: 0, author?.id ?: 0) }
    val sends = sending.associate { entry ->
        entry.key to when {
            entry.failed -> SendStatus.Failed
            entry.waiting -> SendStatus.Waiting
            else -> SendStatus.Sending
        }
    }

    return TimelineInput(visibleMessages + bubbles, chat?.member?.id ?: 0, sends, typing, before != null)
}

/**
 * The other member's messages that arrived while the list was away from the newest end. The list is read through
 * [derivedStateOf], so a message scrolling past the top does not recompose the timeline and its bubbles.
 */
@Composable
private fun freshCount(list: LazyListState, state: ConversationUiState): Int {
    val chat = state.chat ?: return 0
    val latest = state.messages.lastOrNull()?.id ?: 0
    var reached by rememberSaveable(chat.id) { mutableLongStateOf(latest) }
    val atEnd by remember(list) { derivedStateOf { list.firstVisibleItemIndex <= 1 } }

    SideEffect(atEnd, latest) { if (atEnd) reached = latest }

    return state.messages.count { it.id > reached && it.senderId == chat.member.id }
}

@Composable
private fun LatestButton(list: LazyListState, fresh: Int, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val motion = materialAppearance().motion
    val away by remember(list) { derivedStateOf { list.firstVisibleItemIndex > 1 } }

    NrJumpToLatest(fresh, away, {
        scope.launch { if (motion == NrMotion.Full) list.animateScrollToItem(0) else list.scrollToItem(0) }
    }, modifier)
}

/** At the newest end the list follows what arrives; scrolled up it stays, and your own sends bring it back. */
@Composable
private fun FollowLatest(list: LazyListState, newest: String?, state: ConversationUiState) {
    val peerId = state.chat?.member?.id
    val newestMine = state.visibleMessages.lastOrNull()?.senderId != peerId || state.pending.isNotEmpty()
    var previous by rememberSaveable { mutableStateOf(newest) }
    var following by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(list) {
        snapshotFlow { (list.firstVisibleItemIndex <= 1) to list.isScrollInProgress }.collect { (atEnd, scrolling) ->
            if (atEnd || scrolling) following = atEnd
        }
    }

    LaunchedEffect(newest, state.typing) {
        val arrived = newest != previous && (following || newestMine)

        if (arrived || state.typing && following) list.scrollToItem(0)
        previous = newest
    }
}

@Composable
private fun JumpToReply(list: LazyListState, items: List<TimelineItem>, target: Long?, reached: (Long) -> Unit) {
    val done by rememberUpdatedState(reached)

    LaunchedEffect(target) {
        val id = target ?: return@LaunchedEffect
        val index = items.indexOfFirst { it is TimelineItem.Message && it.message.id == id }

        if (index >= 0) list.animateScrollToItem(index)
        done(id)
    }
}

@Composable
private fun VisibleReceipts(list: LazyListState, state: ConversationUiState, send: (ConversationAction) -> Unit) {
    var resumed by remember { mutableStateOf(false) }
    val dispatch by rememberUpdatedState(send)
    LifecycleResumeEffect(Unit) {
        resumed = true
        onPauseOrDispose { resumed = false }
    }

    LaunchedEffect(list, state.messages, resumed, state.chat?.status) {
        if (!resumed) return@LaunchedEffect

        val incoming = state.messages.filter { it.senderId == state.chat?.member?.id }.associateBy { it.rowKey() }
        snapshotFlow { list.layoutInfo.visibleItemsInfo.map { it.key } }.collect { keys ->
            keys.mapNotNull { incoming[it]?.id }.maxOrNull()?.let { dispatch(ConversationAction.Read(it)) }
        }
    }
}
